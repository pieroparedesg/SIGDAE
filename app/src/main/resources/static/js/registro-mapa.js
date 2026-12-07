/* SIGDAE · mapa para marcar el lugar del hecho (Leaflet local). Los polígonos de los sectores de la comisaría vienen del
   servidor en data-sectores (pkg_ui_query.list_station_sectors_geojson). Un clic (o Enter sobre el mapa) coloca el punto
   y rellena latitud y longitud; si cae fuera del sector elegido se avisa al momento. La base vuelve a comprobarlo. */
(function () {
  'use strict';
  const el = document.getElementById('mapa-reg');
  const form = document.getElementById('f-reg');
  if (!el || !form || !window.L) return;
  const $ = s => document.getElementById(s);
  let sectores = [];
  try { sectores = JSON.parse(el.dataset.sectores || '[]'); } catch (e) { sectores = []; }
  sectores.forEach(s => { try { s.geo = JSON.parse(s.geojson); } catch (e) { s.geo = null; } });

  // zoomSnap fraccionario: con zoom entero el encuadre de los sectores quedaba mucho más abierto
  const mapa = L.map(el, { scrollWheelZoom: true, minZoom: 9, maxZoom: 18, zoomSnap: 0.25 });
  // se amplía el campo completo, para que el aviso de punto fuera del sector siga a la vista
  if (window.SIGDAE && window.SIGDAE.pantallaCompleta) window.SIGDAE.pantallaCompleta(mapa, document.getElementById('c-pun'));
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a>' }).addTo(mapa);
  const BASE = { color: '#005643', weight: 1.5, dashArray: '4 4', fillColor: '#005643', fillOpacity: .06 };
  const ACT = { color: '#A9843C', weight: 3, dashArray: null, fillColor: '#C5A059', fillOpacity: .2 };
  const capas = new Map();
  const grupo = L.featureGroup().addTo(mapa);
  sectores.forEach(s => {
    if (!s.geo) return;
    const c = L.geoJSON(s.geo, { style: BASE }).addTo(grupo);
    c.bindTooltip(s.nombre, { sticky: true });
    capas.set(String(s.id), c);
  });

  function encuadrar() {
    const c = capas.get($('sectorId').value) || (grupo.getLayers().length ? grupo : null);
    if (c) mapa.fitBounds(c.getBounds(), { padding: [12, 12], animate: false }); else mapa.setView([-12.0464, -77.0428], 13);
  }
  encuadrar();

  const pin = L.divIcon({ className: '', iconSize: [30, 38], iconAnchor: [15, 38],
    html: '<svg viewBox="0 0 28 36" width="30" height="38" aria-hidden="true"><path d="M14 35S2 23 2 13a12 12 0 0 1 24 0c0 10-12 22-12 22z" fill="#005643" stroke="#fff" stroke-width="2"/><circle cx="14" cy="13" r="4.5" fill="#C5A059"/></svg>' });
  let marca = null;

  // punto dentro de un polígono GeoJSON (anillo exterior; coordenadas [lon, lat])
  function dentro(lat, lon, geo) {
    const polis = geo.type === 'MultiPolygon' ? geo.coordinates : [geo.coordinates];
    return polis.some(p => {
      const r = p[0]; let c = false;
      for (let i = 0, j = r.length - 1; i < r.length; j = i++) {
        const xi = r[i][0], yi = r[i][1], xj = r[j][0], yj = r[j][1];
        if ((yi > lat) !== (yj > lat) && lon < (xj - xi) * (lat - yi) / (yj - yi) + xi) c = !c;
      }
      return c;
    });
  }
  const sectorDe = (lat, lon) => sectores.find(s => s.geo && dentro(lat, lon, s.geo));
  const porId = id => sectores.find(x => String(x.id) === String(id));
  const avisarForm = () => form.dispatchEvent(new CustomEvent('sigdae:punto'));
  const resaltar = id => capas.forEach((c, k) => c.setStyle(k === String(id) ? ACT : BASE));
  const ayuda = t => { $('ay-punto').textContent = t; };
  const AYUDA = $('ay-punto').textContent;

  let propuesta = null;   // punto marcado en otro sector, a la espera de confirmación
  function avisar(t, otro) {
    $('av-punto').hidden = !t;
    $('av-punto-t').textContent = t || '';
    $('b-cambiar').hidden = !otro;
    if (otro) $('b-cambiar').textContent = 'Cambiar a ' + otro.nombre + ' y marcar ahí';
  }

  function limpiarPunto() {
    if (marca) { mapa.removeLayer(marca); marca = null; }
    $('latitud').value = ''; $('longitud').value = '';
  }
  function colocar(lat, lon) {
    if (marca) marca.setLatLng([lat, lon]); else marca = L.marker([lat, lon], { icon: pin, keyboard: false }).addTo(mapa);
    $('latitud').value = lat.toFixed(6); $('longitud').value = lon.toFixed(6);
    delete form.dataset.motivoPunto;
  }
  function aceptar(ll, s) {
    colocar(ll.lat, ll.lng);
    $('sectorId').value = String(s.id);
    $('c-sec').classList.remove('mal'); delete $('c-sec').dataset.servidor;
    resaltar(s.id);
    avisar('');
    ayuda('Punto marcado en ' + s.nombre + '.');
    avisarForm();
  }

  function marcar(ll) {
    const s = sectorDe(ll.lat, ll.lng);
    const elegido = porId($('sectorId').value);
    propuesta = null;
    if (!s) {
      avisar('Ese punto está fuera de los sectores de su comisaría. Márquelo dentro de ' + (elegido ? elegido.nombre : 'un sector') + '.');
    } else if (elegido && s.id !== elegido.id) {
      propuesta = { ll, s };
      avisar('Ese punto está fuera de ' + elegido.nombre + ': cae en ' + s.nombre + '.', s);
    } else {
      aceptar(ll, s);
    }
  }

  mapa.on('click', e => marcar(e.latlng));
  el.addEventListener('keydown', e => {
    if (e.target !== el || (e.key !== 'Enter' && e.key !== ' ')) return;
    e.preventDefault();
    marcar(mapa.getCenter());
  });
  $('b-cambiar').addEventListener('click', () => {
    if (!propuesta) return;
    aceptar(propuesta.ll, propuesta.s);
    mapa.panTo(propuesta.ll);
    el.focus({ preventScroll: true });
  });

  $('sectorId').addEventListener('change', () => {
    const id = $('sectorId').value, s = porId(id);
    resaltar(id);
    avisar('');
    const lat = parseFloat($('latitud').value), lon = parseFloat($('longitud').value);
    if (!isNaN(lat) && s && s.geo && !dentro(lat, lon, s.geo)) {
      limpiarPunto();
      form.dataset.motivoPunto = 'Cambió el sector a ' + s.nombre + ': el punto marcado quedó fuera. Márquelo de nuevo.';
      avisar(form.dataset.motivoPunto);
      ayuda(AYUDA);
    } else if (form.dataset.motivoPunto) {
      form.dataset.motivoPunto = s ? 'El sector es ' + s.nombre + ': marque el punto dentro de él.' : '';
      avisar(form.dataset.motivoPunto);
    }
    encuadrar();
    avisarForm();
  });

  form.addEventListener('sigdae:abre-lugar', () => setTimeout(() => {
    mapa.invalidateSize();
    encuadrar();
  }, 320));

  // estado inicial (por ejemplo, tras un error del servidor)
  const lat0 = parseFloat($('latitud').value), lon0 = parseFloat($('longitud').value);
  if (!isNaN(lat0) && !isNaN(lon0)) {
    colocar(lat0, lon0);
    const s = porId($('sectorId').value);
    if (s && s.geo && !dentro(lat0, lon0, s.geo)) {
      form.dataset.motivoPunto = 'El punto marcado queda fuera de ' + s.nombre + '. Márquelo de nuevo.';
      avisar(form.dataset.motivoPunto);
    }
  }
  if ($('sectorId').value) resaltar($('sectorId').value);
  avisarForm();
})();
