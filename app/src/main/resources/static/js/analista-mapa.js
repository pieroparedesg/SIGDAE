/* SIGDAE · mapa del delito del analista.
   Leaflet local (static/vendor). Los poligonos de los sectores vienen de la base; el color normaliza entre el
   minimo y el maximo del conjunto filtrado. Al acercar, el servidor devuelve celdas del area visible (nunca las
   31 000 denuncias). Solo agregados y datos sin denunciante, descripcion ni direccion. */
(function () {
  'use strict';

  const API = document.body.dataset.api;
  const ZOOM_CELDAS = 12;            // desde este zoom se piden celdas del area visible
  const MAX_CELDAS_VISIBLES = 24;    // columnas maximas de la cuadricula
  const $ = s => document.querySelector(s);
  const form = $('#filtros');
  const fmt = n => Number(n).toLocaleString('es-PE');
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  /* ---------- paleta (la del prototipo: verde institucional, oro y rojo) ---------- */
  const RAMPA = ['#EAF2EC', '#A6CDB8', '#4F9577', '#005643'];
  function mezcla(a, b, t) {
    const pa = [1, 3, 5].map(i => parseInt(a.substr(i, 2), 16)), pb = [1, 3, 5].map(i => parseInt(b.substr(i, 2), 16));
    return '#' + pa.map((v, i) => Math.round(v + (pb[i] - v) * t).toString(16).padStart(2, '0')).join('');
  }
  function color(t) {
    const x = Math.min(1, Math.max(0, t)) * (RAMPA.length - 1), i = Math.min(RAMPA.length - 2, Math.floor(x));
    return mezcla(RAMPA[i], RAMPA[i + 1], x - i);
  }

  /* ---------- mapa ---------- */
  const mapa = L.map('mapa', { zoomControl: true, minZoom: 9, maxZoom: 18, preferCanvas: false });
  if (window.SIGDAE && window.SIGDAE.pantallaCompleta) window.SIGDAE.pantallaCompleta(mapa, document.querySelector('.mapa-lienzo'));
  const mosaicos = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> contributors'
  }).addTo(mapa);
  let errMosaicos = 0;
  mosaicos.on('tileerror', () => { if (++errMosaicos >= 3) $('#aviso-mosaicos').classList.remove('oculto'); });
  mosaicos.on('tileload', () => { if (errMosaicos) { errMosaicos = 0; $('#aviso-mosaicos').classList.add('oculto'); } });

  let capaSectores = null, capaCeldas = L.layerGroup().addTo(mapa), celdaMarcada = null;
  const sectores = new Map();                  // id -> capa del poligono
  let resumen = { sectores: {}, min: 0, max: 0 };

  /* ---------- avisos ---------- */
  function error(msg) {
    const e = $('#mapa-error');
    e.querySelector('span').textContent = msg || '';
    e.classList.toggle('oculto', !msg);
  }
  function cargando(si) { $('#mapa-carga').classList.toggle('oculto', !si); }
  async function pedir(ruta, params, senal) {
    const url = API + ruta + (params && params.toString() ? '?' + params.toString() : '');
    let r;
    try { r = await fetch(url, { headers: { Accept: 'application/json' }, signal: senal, credentials: 'same-origin' }); }
    catch (e) { if (e.name === 'AbortError') throw e; throw new Error('No se pudo comunicar con el servidor. Revise su conexión e intente nuevamente.'); }
    if (r.redirected && /\/login/.test(r.url)) { window.location.href = r.url; throw new Error('Su sesión terminó.'); }
    let cuerpo = null;
    try { cuerpo = await r.json(); } catch (e) { /* sin cuerpo JSON */ }
    if (!r.ok) throw new Error((cuerpo && cuerpo.error) || (r.status === 403 ? 'Su rol no tiene permiso para ver el mapa.' : 'No se pudo completar la consulta.'));
    return cuerpo;
  }

  /* ---------- filtros ---------- */
  function filtros() {
    const p = new URLSearchParams();
    new FormData(form).forEach((v, k) => { if (v) p.set(k, v); });
    return p;
  }
  function llenar(select, items, valor, texto) {
    items.forEach(i => { const o = document.createElement('option'); o.value = i[valor]; o.textContent = i[texto]; select.appendChild(o); });
  }

  /* ---------- sectores (coropletico normalizado) ---------- */
  function estiloSector(id) {
    const v = resumen.sectores[id];
    const base = { weight: 1, color: '#5F746B', opacity: .85 };
    if (v === undefined) return Object.assign(base, { fillColor: '#E4E8E6', fillOpacity: .35, weight: .5, opacity: .5 });
    const t = resumen.max > resumen.min ? (v - resumen.min) / (resumen.max - resumen.min) : 0.5;
    return Object.assign(base, { fillColor: color(t), fillOpacity: mapa.getZoom() >= ZOOM_CELDAS ? .42 : .8 });
  }
  function pintarSectores() {
    sectores.forEach((capa, id) => {
      capa.setStyle(estiloSector(id));
      const v = resumen.sectores[id];
      capa.setTooltipContent('<b>' + esc(capa.feature.properties.nombre) + '</b><br>' + (v === undefined ? 'Fuera del filtro' : fmt(v) + (v === 1 ? ' denuncia' : ' denuncias')));
    });
  }
  async function cargarSectores() {
    const gj = await pedir('/sectores');
    capaSectores = L.geoJSON(gj, {
      style: f => estiloSector(f.properties.id),
      onEachFeature: (f, capa) => {
        sectores.set(f.properties.id, capa);
        capa.bindTooltip('', { sticky: true });
        const o = document.createElement('option'); o.value = f.properties.id; o.textContent = f.properties.nombre;
        $('#f-sector').appendChild(o);
      }
    }).addTo(mapa);
    capaSectores.bringToBack();
    mapa.fitBounds(capaSectores.getBounds(), { padding: [10, 10] });
  }

  /* ---------- leyenda con el rango real ---------- */
  const leyenda = L.control({ position: 'bottomleft' });
  leyenda.onAdd = () => { const d = L.DomUtil.create('div', 'leyenda'); d.id = 'leyenda'; L.DomEvent.disableClickPropagation(d); return d; };
  leyenda.addTo(mapa);
  function pintarLeyenda() {
    const d = $('#leyenda');
    const grad = 'linear-gradient(to right,' + RAMPA.join(',') + ')';
    if (!Object.keys(resumen.sectores).length) { d.innerHTML = '<b>Sin datos</b>'; return; }
    if (resumen.max === resumen.min) {
      d.innerHTML = '<b>Denuncias por sector</b><div class="ley-barra ley-uno" style="background:' + color(.5) + '"></div>' +
        '<div class="ley-nota">Todos los sectores del filtro tienen ' + fmt(resumen.max) + (resumen.max === 1 ? ' denuncia' : ' denuncias') + '.</div>';
    } else {
      d.innerHTML = '<b>Denuncias por sector</b><div class="ley-barra" style="background:' + grad + '"></div>' +
        '<div class="ley-rango"><span>' + fmt(resumen.min) + '</span><span>' + fmt(resumen.max) + '</span></div>' +
        '<div class="ley-nota">Color entre el mínimo y el máximo del conjunto filtrado.</div>';
    }
    d.innerHTML += '<div class="ley-fila"><i class="ley-celda">n</i> Grupo de denuncias</div><div class="ley-fila"><i class="ley-punto"></i> Denuncia individual</div>';
  }

  /* ---------- resumen ---------- */
  // mismo icono y color que en el resto de la aplicación (plantilla #t-mod-ico)
  function icoModalidad(codigo) {
    const t = document.getElementById('t-mod-ico');
    if (!t) return '';
    const c = t.content.querySelector('[data-codigo="' + CSS.escape(codigo || '') + '"]') || t.content.querySelector('[data-codigo=""]');
    return c.innerHTML + ' ';
  }
  function barras(ul, filas, tope, campo, seleccionado) {
    ul.innerHTML = filas.map(f => {
      const w = tope ? Math.round(f.total * 100 / tope) : 0;
      const sel = String(seleccionado) === String(campo === 'id' ? f.id : f.codigo);
      return '<li><button type="button" class="barra' + (sel ? ' sel' : '') + '" data-v="' + esc(campo === 'id' ? f.id : f.codigo) + '" aria-pressed="' + sel + '">' +
        '<span class="barra-txt">' + (ul.id === 'r-modalidad' ? icoModalidad(f.codigo) : '') + esc(f.texto) + '</span><span class="barra-n">' + fmt(f.total) + '</span>' +
        '<span class="barra-fondo"><i style="width:' + w + '%"></i></span></button></li>';
    }).join('');
  }
  async function cargarResumen(senal) {
    const r = await pedir('/resumen', filtros(), senal);
    resumen = r;
    $('#r-total').textContent = fmt(r.total);
    $('#r-periodo').textContent = r.total ? 'Registradas entre el ' + r.primera.slice(0, 10) + ' y el ' + r.ultima.slice(0, 10) + ' (hora de Lima).' : 'Ninguna denuncia cumple los filtros.';
    const n = Object.keys(r.sectores).length;
    $('#r-sectores').textContent = n + (n === 1 ? ' sector' : ' sectores') + ' · por sector: mínimo ' + fmt(r.min) + ', máximo ' + fmt(r.max);
    barras($('#r-modalidad'), r.porModalidad, Math.max(1, ...r.porModalidad.map(x => x.total)), 'id', $('#f-modalidad').value);
    barras($('#r-estado'), r.porEstado, Math.max(1, ...r.porEstado.map(x => x.total)), 'codigo', $('#f-estado').value);
    pintarSectores();
    pintarLeyenda();
  }
  // clic en una fila del desglose = aplicar ese filtro (otro clic lo quita)
  $('#r-modalidad').addEventListener('click', e => { const b = e.target.closest('.barra'); if (!b) return; const s = $('#f-modalidad'); s.value = s.value === b.dataset.v ? '' : b.dataset.v; cambio(); });
  $('#r-estado').addEventListener('click', e => { const b = e.target.closest('.barra'); if (!b) return; const s = $('#f-estado'); s.value = s.value === b.dataset.v ? '' : b.dataset.v; cambio(); });

  /* ---------- celdas del area visible ---------- */
  let ctlCeldas = null, secuencia = 0;
  function limpiarCeldas() { capaCeldas.clearLayers(); if (celdaMarcada) { mapa.removeLayer(celdaMarcada); celdaMarcada = null; } }
  async function cargarCeldas() {
    const zoom = mapa.getZoom();
    $('#aviso-zoom').classList.toggle('oculto', zoom >= ZOOM_CELDAS);
    if (zoom < ZOOM_CELDAS) { if (ctlCeldas) ctlCeldas.abort(); limpiarCeldas(); return; }
    if (ctlCeldas) ctlCeldas.abort();
    ctlCeldas = new AbortController();
    const mia = ++secuencia;
    const b = mapa.getBounds(), ancho = mapa.getSize().x;
    const p = filtros();
    p.set('minLat', b.getSouth()); p.set('minLon', b.getWest()); p.set('maxLat', b.getNorth()); p.set('maxLon', b.getEast());
    p.set('columnas', Math.max(6, Math.min(MAX_CELDAS_VISIBLES, Math.round(ancho / 80))));
    cargando(true);
    try {
      const r = await pedir('/celdas', p, ctlCeldas.signal);
      if (mia !== secuencia) return;
      dibujarCeldas(r.celdas);
      error('');
    } catch (e) { if (e.name !== 'AbortError') error(e.message); }
    finally { if (mia === secuencia) cargando(false); }
  }
  function dibujarCeldas(celdas) {
    limpiarCeldas();
    celdas.forEach(c => {
      let capa;
      if (c.total === 1) {
        capa = L.circleMarker([c.lat, c.lon], { radius: 7, color: '#fff', weight: 2, fillColor: '#C20B19', fillOpacity: 1 });
        capa.bindTooltip('1 denuncia');
      } else {
        const t = Math.round(30 + Math.min(26, Math.log10(c.total) * 10));
        capa = L.marker([c.lat, c.lon], { icon: L.divIcon({ className: 'celda', html: '<span>' + fmt(c.total) + '</span>', iconSize: [t, t] }), keyboard: true, title: fmt(c.total) + ' denuncias' });
      }
      capa.on('click', () => abrirDetalle(c));
      capa.addTo(capaCeldas);
    });
  }

  /* ---------- detalle de una celda o punto ---------- */
  async function abrirDetalle(c) {
    const p = filtros();
    p.set('minLat', c.limites[0]); p.set('minLon', c.limites[1]); p.set('maxLat', c.limites[2]); p.set('maxLon', c.limites[3]);
    if (celdaMarcada) mapa.removeLayer(celdaMarcada);
    celdaMarcada = L.rectangle([[c.limites[0], c.limites[1]], [c.limites[2], c.limites[3]]], { color: '#C5A059', weight: 2, fill: false, dashArray: '4 4', interactive: false }).addTo(mapa);
    const cuerpo = $('#detalle-cuerpo');
    cuerpo.innerHTML = '<p class="ay">Cargando el detalle…</p>';
    if (window.matchMedia('(max-width: 1000px)').matches) $('#panel-detalle').scrollIntoView({ block: 'nearest', behavior: 'smooth' });
    try {
      const d = await pedir('/celda', p);
      const mods = d.porModalidad.map(m => '<li><span>' + esc(m.texto) + '</span><b>' + fmt(m.total) + '</b></li>').join('');
      const filas = d.denuncias.map(x =>
        '<li><div class="det-fila"><span class="exp"><small>Exp.</small>' + x.id + '-' + x.anio + '</span>' +
        '<span class="est" style="--c:' + esc(x.color) + '">' + esc(x.estado) + '</span></div>' +
        '<div class="det-meta">' + esc(x.modalidad) + ' · ' + esc(x.sector) + '</div><div class="det-meta">' + esc(x.fecha) + ' (hora de Lima)</div></li>').join('');
      cuerpo.innerHTML = '<p class="det-titulo"><b>' + fmt(d.total) + '</b> ' + (d.total === 1 ? 'denuncia' : 'denuncias') + ' en ' + (c.total === 1 ? 'este punto' : 'esta celda') + '</p>' +
        '<ul class="det-mods">' + mods + '</ul>' +
        '<h3>Más recientes</h3><ol class="det-lista">' + filas + '</ol>' +
        (d.total > d.denuncias.length ? '<p class="ay">Se muestran las ' + d.denuncias.length + ' más recientes de ' + fmt(d.total) + '. Acerque el mapa para ver menos por celda.</p>' : '') +
        '<p class="ay">No se muestran denunciantes, descripciones ni direcciones.</p>';
    } catch (e) { cuerpo.innerHTML = ''; error(e.message); }
  }

  /* ---------- eventos ---------- */
  let temporizador = 0, ctlResumen = null;
  async function refrescar() {
    if (ctlResumen) ctlResumen.abort();
    ctlResumen = new AbortController();
    cargando(true);
    try { await cargarResumen(ctlResumen.signal); error(''); await cargarCeldas(); }
    catch (e) { if (e.name !== 'AbortError') error(e.message); }
    finally { cargando(false); }
  }
  function cambio() {
    clearTimeout(temporizador);
    $('#detalle-cuerpo').innerHTML = '<p class="ay">Haga clic en una celda o un punto del mapa para ver qué hay dentro.</p>';
    limpiarCeldas();
    temporizador = setTimeout(refrescar, 200);
  }
  form.addEventListener('change', cambio);
  $('#f-limpiar').addEventListener('click', () => { form.reset(); cambio(); });
  let t2 = 0;
  mapa.on('moveend', () => { clearTimeout(t2); t2 = setTimeout(() => { pintarSectores(); cargarCeldas(); }, 250); });

  /* ---------- arranque ---------- */
  (async function iniciar() {
    mapa.setView([-12.03, -77.05], 11);       // vista inicial mientras llegan los poligonos
    cargando(true);
    try {
      const f = await pedir('/filtros');
      llenar($('#f-modalidad'), f.modalidades, 'id', 'texto');
      llenar($('#f-estado'), f.estados, 'codigo', 'texto');
      await cargarSectores();
      await refrescar();
    } catch (e) { error(e.message); }
    finally { cargando(false); }
  })();
})();
