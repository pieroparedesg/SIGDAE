/* SIGDAE · mapa para marcar el lugar del hecho (Leaflet local). Los polígonos de los sectores de la comisaría vienen del
   servidor en data-sectores (pkg_ui_query.list_station_sectors_geojson). Un clic coloca el marcador, rellena latitud y
   longitud, elige el sector y actualiza el resumen. La base vuelve a comprobar que el punto cae en el sector elegido. */
(function () {
  'use strict';
  const el = document.getElementById('mapa-reg');
  if (!el || !window.L) return;
  const $ = s => document.getElementById(s);
  let sectores = [];
  try { sectores = JSON.parse(el.dataset.sectores || '[]'); } catch (e) { sectores = []; }
  sectores.forEach(s => { try { s.geo = JSON.parse(s.geojson); } catch (e) { s.geo = null; } });

  const mapa = L.map(el, { scrollWheelZoom: true, minZoom: 9, maxZoom: 18 });
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a>' }).addTo(mapa);
  const BASE = { color: '#8FA59B', weight: 1.5, dashArray: '4 4', fillColor: '#005643', fillOpacity: .04 };
  const ACT = { color: '#A9843C', weight: 3, dashArray: null, fillColor: '#C5A059', fillOpacity: .2 };
  const capas = new Map();
  const grupo = L.featureGroup().addTo(mapa);
  sectores.forEach(s => {
    if (!s.geo) return;
    const c = L.geoJSON(s.geo, { style: BASE }).addTo(grupo);
    c.bindTooltip(s.nombre, { sticky: true });
    capas.set(String(s.id), c);
  });
  if (grupo.getLayers().length) mapa.fitBounds(grupo.getBounds(), { padding: [20, 20] }); else mapa.setView([-12.0464, -77.0428], 13);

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
  const aviso = (t, mal) => { const a = $('ay-punto'); a.textContent = t; a.style.color = mal ? 'var(--rojo)' : ''; };

  function resaltar(id) {
    capas.forEach((c, k) => c.setStyle(k === String(id) ? ACT : BASE));
    const s = sectores.find(x => String(x.id) === String(id));
    $('s-sec').textContent = s ? s.nombre : '—';
  }
  function limpiarPunto() {
    if (marca) { mapa.removeLayer(marca); marca = null; }
    $('latitud').value = ''; $('longitud').value = ''; $('s-xy').textContent = 'Sin marcar';
  }
  function colocar(lat, lon) {
    if (marca) marca.setLatLng([lat, lon]); else marca = L.marker([lat, lon], { icon: pin, keyboard: false }).addTo(mapa);
    $('latitud').value = lat.toFixed(6); $('longitud').value = lon.toFixed(6);
    $('s-xy').textContent = lat.toFixed(4) + ', ' + lon.toFixed(4);
    $('c-pun').classList.remove('mal');
  }

  mapa.on('click', e => {
    const s = sectorDe(e.latlng.lat, e.latlng.lng);
    if (!s) {
      aviso('Ese punto no cae en ningún sector de su comisaría. Márquelo dentro de un sector.', true);
      if (window.SIGDAE && window.SIGDAE.toast) window.SIGDAE.toast('Fuera de la jurisdicción', 'El punto no cae en ningún sector de su comisaría.', true);
      return;
    }
    colocar(e.latlng.lat, e.latlng.lng);
    $('sectorId').value = String(s.id);
    resaltar(s.id);
    if (mapa.getZoom() < 14) mapa.fitBounds(capas.get(String(s.id)).getBounds(), { padding: [30, 30] });
    aviso('Punto marcado en ' + s.nombre + '.', false);
  });

  $('sectorId').addEventListener('change', () => {
    const id = $('sectorId').value;
    if (!id) { resaltar(''); return; }
    resaltar(id);
    const lat = parseFloat($('latitud').value), lon = parseFloat($('longitud').value);
    const s = sectores.find(x => String(x.id) === id);
    if (!isNaN(lat) && s && s.geo && !dentro(lat, lon, s.geo)) {
      limpiarPunto();
      aviso('Marque el punto dentro de ' + s.nombre + '.', true);
    }
    const c = capas.get(id); if (c) mapa.fitBounds(c.getBounds(), { padding: [20, 20] });
  });

  // estado inicial (por ejemplo, tras un error del servidor)
  const lat0 = parseFloat($('latitud').value), lon0 = parseFloat($('longitud').value);
  if (!isNaN(lat0) && !isNaN(lon0)) colocar(lat0, lon0);
  if ($('sectorId').value) resaltar($('sectorId').value);
  setTimeout(() => mapa.invalidateSize(), 200);
})();
