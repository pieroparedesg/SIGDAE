/* SIGDAE · mapa del delito del analista.
   Leaflet local (static/vendor). Los polígonos vienen de la base y el color va del mínimo al máximo del conjunto
   filtrado. Las denuncias nunca llegan todas al navegador: el servidor cuenta por celdas del área visible, sobre una
   cuadrícula fija (la misma al desplazarse), y al cambiar de zoom los grupos se separan o se juntan con animación.
   Sin denunciante, descripción ni dirección. */
(function () {
  'use strict';

  const API = document.body.dataset.api;
  const PASO_PX = 92;                                   // tamaño aproximado de una celda en pantalla
  const ZOOM_DETALLE = 17;                              // desde aquí, pulsar un grupo abre su detalle
  const TODO = { minLat: -14, minLon: -79, maxLat: -10, maxLon: -75 };   // área que cubre todos los sectores
  const POR_PAGINA = 10;
  const $ = s => document.querySelector(s);
  const form = $('#filtros');
  const fmt = n => Number(n).toLocaleString('es-PE');
  const plural = (n, uno, varios) => fmt(n) + ' ' + (n === 1 ? uno : varios);
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const quieto = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  const calor = window.SIGDAE.calor;                    // escala de calor (analista-calor.js)

  /* ---------- modalidades: mismo icono y color que en el resto de la aplicación ---------- */
  const modalidades = [];                               // {id, codigo, texto}
  function plantillaMod(codigo) {
    const t = document.getElementById('t-mod-ico').content;
    return t.querySelector('[data-codigo="' + CSS.escape(codigo || '') + '"]') || t.querySelector('[data-codigo=""]');
  }
  const icoModalidad = codigo => plantillaMod(codigo).innerHTML;
  const colorModalidad = codigo => plantillaMod(codigo).querySelector('.mod-ico').style.getPropertyValue('--mc').trim();
  function colorGrupo() {
    const m = modalidades.find(x => String(x.id) === $('#f-modalidad').value);
    return m ? colorModalidad(m.codigo) : '';
  }

  /* ---------- mapa ---------- */
  const mapa = L.map('mapa', { zoomControl: false, minZoom: 9, maxZoom: 18 });
  if (window.SIGDAE && window.SIGDAE.pantallaCompleta) window.SIGDAE.pantallaCompleta(mapa, $('.mapa-lienzo'));
  L.control.zoom({ position: 'topright', zoomInTitle: 'Acercar', zoomOutTitle: 'Alejar' }).addTo(mapa);
  const mosaicos = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> contributors'
  }).addTo(mapa);
  let errMosaicos = 0;
  mosaicos.on('tileerror', () => { if (++errMosaicos >= 3) $('#aviso-mosaicos').classList.remove('oculto'); });
  mosaicos.on('tileload', () => { if (errMosaicos) { errMosaicos = 0; $('#aviso-mosaicos').classList.add('oculto'); } });

  let capaSectores = null;
  const capaGrupos = L.layerGroup().addTo(mapa);
  const capaPuntos = L.layerGroup().addTo(mapa), lienzoPuntos = L.canvas({ padding: .3 });
  const sectores = new Map();                           // id -> capa del polígono
  let resumen = { sectores: {}, min: 0, max: 0, total: 0 };
  let elegido = null;                                   // sector abierto en el panel

  /* ---------- red ---------- */
  function error(msg) {
    const e = $('#mapa-error');
    e.querySelector('span').textContent = msg || '';
    e.classList.toggle('oculto', !msg);
  }
  let pendientes = 0;
  function cargando(delta) { pendientes = Math.max(0, pendientes + delta); $('#mapa-carga').classList.toggle('oculto', !pendientes); }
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
  function filtros(extra) {
    const p = new URLSearchParams();
    new FormData(form).forEach((v, k) => { if (v) p.set(k, v); });
    Object.entries(extra || {}).forEach(([k, v]) => { if (v === null) p.delete(k); else p.set(k, v); });
    return p;
  }
  function llenar(select, items, valor, texto) {
    items.forEach(i => { const o = document.createElement('option'); o.value = i[valor]; o.textContent = i[texto]; select.appendChild(o); });
  }
  const fechasMal = () => $('#f-desde').value && $('#f-hasta').value && $('#f-desde').value > $('#f-hasta').value;

  function pintarChips() {
    const sel = $('#f-modalidad').value;
    $('#chips').innerHTML = modalidades.map(m =>
      '<button type="button" class="mchip' + (sel ? ' hay-sel' : '') + '" data-v="' + m.id + '" aria-pressed="' + (sel === String(m.id)) + '">' +
      icoModalidad(m.codigo) + esc(m.texto) + '</button>').join('');
  }
  $('#chips').addEventListener('click', e => {
    const b = e.target.closest('.mchip');
    if (!b) return;
    const s = $('#f-modalidad'), v = b.dataset.v;
    s.value = s.value === v ? '' : v;
    cambio();
    const otra = $('#chips [data-v="' + v + '"]');
    if (otra) otra.focus();
  });

  /* ---------- sectores (coroplético) ---------- */
  function estiloSector(id) {
    const v = resumen.sectores[id], conCalor = $('#cp-calor').checked, sel = elegido === id;
    const borde = sel ? { color: '#111827', weight: 4, opacity: 1 } : { color: '#4B5563', weight: .8, opacity: .8 };
    if (v === undefined || !conCalor) return Object.assign(borde, { fillColor: '#9CA3AF', fillOpacity: sel ? .15 : .04 });
    return Object.assign(borde, { fillColor: calor.color(v, resumen.clases), fillOpacity: mapa.getZoom() >= 13 ? .45 : .85 });
  }
  function pintarSectores() {
    sectores.forEach((capa, id) => {
      capa.setStyle(estiloSector(id));
      const v = resumen.sectores[id];
      capa.setTooltipContent('<b>' + esc(capa.feature.properties.nombre) + '</b><br>' + (v === undefined ? 'Fuera del filtro' : plural(v, 'denuncia', 'denuncias')));
    });
    if (elegido && sectores.has(elegido)) sectores.get(elegido).bringToFront();
  }
  async function cargarSectores() {
    const gj = await pedir('/sectores');
    capaSectores = L.geoJSON(gj, {
      style: f => estiloSector(f.properties.id),
      onEachFeature: (f, capa) => {
        sectores.set(f.properties.id, capa);
        capa.bindTooltip('', { sticky: true });
        capa.on('click', () => {
          if (mapa.getZoom() < 13) mapa.fitBounds(capa.getBounds(), { padding: [60, 60], maxZoom: 14 });   // de lejos, los grupos lo taparían
          abrirSector(f.properties.id);
        });
      }
    }).addTo(mapa);
    capaSectores.bringToBack();
    llenar($('#f-sector'), gj.features.map(f => f.properties).sort((a, b) => a.nombre.localeCompare(b.nombre, 'es')), 'id', 'nombre');
    mapa.fitBounds(capaSectores.getBounds(), { padding: [10, 10] });
  }

  /* ---------- leyenda ---------- */
  const leyenda = L.control({ position: 'bottomleft' });
  leyenda.onAdd = () => { const d = L.DomUtil.create('div', 'leyenda'); d.id = 'leyenda'; L.DomEvent.disableClickPropagation(d); return d; };
  leyenda.addTo(mapa);
  function pintarLeyenda() {
    const d = $('#leyenda');
    let h = '';
    if ($('#cp-calor').checked) h += calor.leyenda(resumen.clases, Object.values(resumen.sectores).filter(v => !v).length);
    const c = colorGrupo(), grupos = $('#cp-grupos').checked, puntos = $('#cp-puntos').checked;
    if (grupos) h += '<div class="ley-fila"><i class="ley-celda"' + (c ? ' style="background:' + c + '"' : '') + '>n</i> Grupo de denuncias</div>';
    if (grupos || puntos) h += '<div class="ley-fila"><i class="ley-punto"' + (c ? ' style="background:' + c + '"' : '') + '></i> ' + (puntos ? 'Ubicación con denuncias' : 'Una denuncia') + '</div>';
    d.innerHTML = h;
    d.hidden = !h;
  }

  /* ---------- panel lateral: resumen global, sector o grupo ---------- */
  let turnoLado = 0;
  /** El mismo color de cada estado que en el resto de la aplicación (viene de la plantilla). */
  function colorEstado(codigo) {
    const e = document.querySelector('#t-estados').content.querySelector('[data-c="' + codigo + '"]');
    return e ? e.dataset.color : '#005643';
  }
  function barras(filas, campo, seleccionado, conIcono) {
    const tope = Math.max(1, ...filas.map(x => x.total));
    return '<ul class="barras">' + filas.map(f => {
      const valor = campo === 'id' ? f.id : f.codigo, sel = String(seleccionado) === String(valor);
      return '<li><button type="button" class="barra' + (sel ? ' sel' : '') + '" data-f="' + (campo === 'id' ? 'modalidad' : 'estado') + '" data-v="' + esc(valor) + '" aria-pressed="' + sel + '">' +
        '<span class="barra-txt">' + (conIcono ? icoModalidad(f.codigo) + ' ' : '') + esc(f.texto) + '</span><span class="barra-n">' + fmt(f.total) + '</span>' +
        '<span class="barra-fondo"><i style="width:' + Math.round(f.total * 100 / tope) + '%' + ';background:' + (conIcono ? colorModalidad(f.codigo) : colorEstado(f.codigo)) + '"></i></span></button></li>';
    }).join('') + '</ul>';
  }
  function antiguedad(fecha) {                          // «dd/MM/yyyy HH:mm» en hora de Lima
    const m = /(\d\d)\/(\d\d)\/(\d{4}) (\d\d):(\d\d)/.exec(fecha);
    if (!m) return fecha;
    const min = (Date.now() - Date.parse(m[3] + '-' + m[2] + '-' + m[1] + 'T' + m[4] + ':' + m[5] + ':00-05:00')) / 60000;
    if (min < 60) return 'hace ' + Math.max(1, Math.round(min)) + ' min';
    if (min < 1440) return 'hace ' + Math.floor(min / 60) + ' h';
    const d = Math.floor(min / 1440);
    return 'hace ' + (d === 1 ? '1 día' : fmt(d) + ' días');
  }
  const muestra = lista => lista.length ? '<ul class="muestra">' + lista.map(x =>
    '<li>' + icoModalidad(x.modalidadCodigo) + '<div><b>Exp. ' + x.id + '-' + x.anio + '</b> · ' + esc(x.modalidad) +
    '<small><span class="est" style="--c:' + esc(x.color) + '">' + esc(x.estado) + '</span> · ' + antiguedad(x.fecha) + '</small></div></li>').join('') + '</ul>'
    : '<p class="ay">No hay denuncias con estos filtros.</p>';
  function titulo(texto, conVolver) {
    $('#lado-titulo').textContent = texto;
    $('#lado-volver').classList.toggle('oculto', !conVolver);
  }
  const cifra = n => '<p class="resumen-total"><b>' + fmt(n) + '</b> <span>' + (n === 1 ? 'denuncia' : 'denuncias') + '</span></p>';
  const verLado = () => { if (window.matchMedia('(max-width: 1000px)').matches) $('.ana-lado').scrollIntoView({ block: 'nearest' }); };

  function pintarResumen() {
    turnoLado++;
    titulo('Resumen', false);
    const r = resumen, n = Object.values(r.sectores).filter(v => v > 0).length;
    $('#lado-cuerpo').innerHTML = cifra(r.total) +
      '<p class="ay">' + (r.total ? 'Registradas entre el ' + r.primera.slice(0, 10) + ' y el ' + r.ultima.slice(0, 10) + ' (hora de Lima), en ' + plural(n, 'sector', 'sectores') + '.' : 'Ninguna denuncia cumple los filtros.') + '</p>' +
      '<h3>Por modalidad</h3>' + barras(r.porModalidad, 'id', $('#f-modalidad').value, true) +
      '<h3>Por estado</h3>' + barras(r.porEstado, 'codigo', $('#f-estado').value, false) +
      '<p class="ay">Cada desglose ignora su propio filtro, para mostrar cuántas denuncias habría al cambiarlo. Pulse una fila para filtrar o un sector del mapa para ver su ficha.</p>';
  }

  /** Serie mensual en pequeño, con el máximo y el valor de cada mes al pasar el cursor. */
  function chispa(puntos) {
    if (puntos.length < 2) return '<p class="ay">Sin meses suficientes en este periodo.</p>';
    const W = 320, H = 70, max = Math.max(1, ...puntos.map(p => p.total)), x = i => 6 + i * (W - 12) / (puntos.length - 1), y = v => H - 8 - v * (H - 18) / max;
    return '<svg class="chispa" viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="Denuncias por mes: ' + puntos.map(p => p.mes + ' ' + p.total).join(', ') + '">' +
      '<line x1="6" y1="' + y(0) + '" x2="' + (W - 6) + '" y2="' + y(0) + '"/>' +
      // la línea une solo meses completos; los incompletos quedan como puntos huecos sueltos
      puntos.map((p, i) => i && p.completo && puntos[i - 1].completo ? '<polyline points="' + x(i - 1) + ',' + y(puntos[i - 1].total) + ' ' + x(i) + ',' + y(p.total) + '"/>' : '').join('') +
      puntos.map((p, i) => '<circle class="' + (p.completo ? '' : 'parcial') + '" cx="' + x(i) + '" cy="' + y(p.total) + '" r="3"><title>' + p.mes + ': ' + p.total + (p.completo ? '' : ' (mes incompleto)') + '</title></circle>').join('') + '</svg>' +
      '<p class="chispa-eje"><span>' + esc(puntos[0].mes) + '</span><span>máximo ' + fmt(max) + ' al mes</span><span>' + esc(puntos[puntos.length - 1].mes) + '</span></p>' +
      (puntos.some(p => !p.completo) ? '<p class="ay">Punto hueco: mes incompleto (borde del periodo o sin carga de datos).</p>' : '');
  }

  async function abrirSector(id) {
    elegido = id;
    const turno = ++turnoLado, nombre = sectores.get(id).feature.properties.nombre;
    pintarSectores();
    titulo(nombre, true);
    $('#lado-cuerpo').innerHTML = '<p class="ay">Cargando el sector…</p>';
    verLado();
    try {
      const [propio, todos, det, serie] = await Promise.all([
        pedir('/resumen', filtros({ sector: id })),
        pedir('/resumen', filtros({ sector: null })),
        pedir('/celda', filtros(Object.assign({ sector: id }, TODO))),
        pedir('/serie', filtros({ sector: id }))
      ]);
      if (turno !== turnoLado) return;
      const valores = Object.values(todos.sectores), total = propio.total;
      const puesto = 1 + valores.filter(v => v > total).length, empatan = valores.filter(v => v === total).length - 1;
      $('#lado-cuerpo').innerHTML = cifra(total) +
        (total ? '<p class="puesto">Puesto <b>' + puesto + '</b> de ' + fmt(valores.length) + ' sectores' + (empatan > 0 ? ' · empata con ' + fmt(empatan) : '') + '</p>' : '') +
        ($('#f-sector').value === String(id) ? '' : '<button type="button" class="btn btn-s btn-ch" data-filtrar="' + id + '">Filtrar el mapa por este sector</button>') +
        '<h3>Tendencia mensual</h3>' + chispa(serie.puntos) +
        '<h3>Por modalidad</h3>' + barras(propio.porModalidad, 'id', $('#f-modalidad').value, true) +
        '<h3>Denuncias recientes</h3>' + muestra(det.denuncias.slice(0, 6));
    } catch (e) { if (turno === turnoLado) { pintarResumen(); error(e.message); } }
  }

  async function abrirGrupo(c) {
    elegido = null;
    pintarSectores();
    const turno = ++turnoLado;
    titulo(c.total === 1 ? 'Denuncia' : 'Grupo de denuncias', true);
    $('#lado-cuerpo').innerHTML = '<p class="ay">Cargando el detalle…</p>';
    verLado();
    try {
      const d = await pedir('/celda', filtros({ minLat: c.limites[0], minLon: c.limites[1], maxLat: c.limites[2], maxLon: c.limites[3] }));
      if (turno !== turnoLado) return;
      $('#lado-cuerpo').innerHTML = cifra(d.total) +
        '<ul class="det-mods">' + d.porModalidad.map(m => '<li><span>' + esc(m.texto) + '</span><b>' + fmt(m.total) + '</b></li>').join('') + '</ul>' +
        '<h3>Más recientes</h3>' + muestra(d.denuncias.slice(0, 10)) +
        (d.total > 10 ? '<p class="ay">Se muestran 10 de ' + fmt(d.total) + '.</p>' : '');
    } catch (e) { if (turno === turnoLado) { pintarResumen(); error(e.message); } }
  }

  $('#lado-volver').addEventListener('click', () => { elegido = null; pintarSectores(); pintarResumen(); });
  $('#lado-cuerpo').addEventListener('click', e => {
    const b = e.target.closest('.barra');
    if (b) { const s = $('#f-' + b.dataset.f); s.value = s.value === b.dataset.v ? '' : b.dataset.v; cambio(); return; }
    const f = e.target.closest('[data-filtrar]');
    if (f) { $('#f-sector').value = f.dataset.filtrar; enfocarSector(); cambio(); }
  });

  /* ---------- grupos del área visible ---------- */
  let ctlCeldas = null, secuencia = 0, marcas = [];     // {c, m}
  let zoomDibujado = null;

  /** Cuadrícula fija en grados para el zoom actual: al desplazarse el mapa, las celdas no cambian. */
  function cuadricula() {
    const paso = PASO_PX * 360 / (256 * Math.pow(2, mapa.getZoom()));
    const b = mapa.getBounds();
    const x0 = Math.floor(b.getWest() / paso) - 1;
    const columnas = Math.max(4, Math.min(60, Math.ceil(b.getEast() / paso) + 1 - x0));
    const y0 = Math.floor(b.getSouth() / paso) - 1, y1 = Math.ceil(b.getNorth() / paso) + 1;
    return { minLon: (x0 * paso).toFixed(7), maxLon: ((x0 + columnas) * paso).toFixed(7), minLat: (y0 * paso).toFixed(7), maxLat: (y1 * paso).toFixed(7), columnas };
  }

  function icono(c) {
    const col = colorGrupo();
    if (c.total === 1) return L.divIcon({ className: 'punto', iconSize: [16, 16], html: '<i' + (col ? ' style="background:' + col + '"' : '') + '></i>' });
    const t = Math.round(30 + Math.min(26, Math.log10(c.total) * 9));
    return L.divIcon({ className: 'celda' + (col ? ' tinte' : ''), iconSize: [t, t], html: '<span' + (col ? ' style="background:' + col + '"' : '') + '>' + fmt(c.total) + '</span>' });
  }
  function crearMarca(c, en) {
    const texto = c.total === 1 ? '1 denuncia' : fmt(c.total) + ' denuncias';
    const acerca = c.total > 1 && mapa.getZoom() < ZOOM_DETALLE;
    const m = L.marker(en || [c.lat, c.lon], { icon: icono(c), keyboard: true, title: texto + (acerca ? ' · pulse para acercar' : ''), alt: texto, riseOnHover: true });
    const pulsar = () => {
      if (c.total > 1 && mapa.getZoom() < ZOOM_DETALLE) mapa.setView([c.lat, c.lon], Math.min(mapa.getMaxZoom(), mapa.getZoom() + 2));
      else abrirGrupo(c);
    };
    m.on('click', pulsar);
    m.on('keydown', e => { if (e.originalEvent.key === 'Enter') pulsar(); });
    return m;
  }
  const contiene = (c, x) => x.lat >= c.limites[0] && x.lat < c.limites[2] && x.lon >= c.limites[1] && x.lon < c.limites[3];
  function cercana(celda, lista) {
    let mejor = null, d = Infinity;
    for (const x of lista) {
      if (contiene(x, celda)) return x;
      const dx = (x.lat - celda.lat) ** 2 + (x.lon - celda.lon) ** 2;
      if (dx < d) { d = dx; mejor = x; }
    }
    return mejor;
  }

  /** Al acercar, cada grupo nace del que lo contenía; al alejar, los anteriores viajan hasta el que los absorbe. */
  function dibujar(celdas) {
    const antes = marcas.map(a => a.c), zoom = mapa.getZoom();
    const animar = !quieto && zoomDibujado !== null && zoom !== zoomDibujado && antes.length && celdas.length;
    const acerca = animar && zoom > zoomDibujado;
    zoomDibujado = zoom;
    capaGrupos.clearLayers();
    marcas = celdas.map(c => {
      const origen = acerca ? cercana(c, antes) : null;
      const m = crearMarca(c, origen ? [origen.lat, origen.lon] : null);
      m.addTo(capaGrupos);
      return { c, m };
    });
    if (!animar) return;
    const el = mapa.getContainer();
    const salientes = acerca ? [] : antes.map(c => ({ m: crearMarca(c), destino: cercana(c, celdas) }));
    salientes.forEach(s => s.m.addTo(capaGrupos));
    if (!acerca) marcas.forEach(x => x.m.setOpacity(0));
    void el.offsetWidth;                                // fija las posiciones de partida antes de la transición
    el.classList.add('anima');
    requestAnimationFrame(() => {
      if (acerca) marcas.forEach(x => x.m.setLatLng([x.c.lat, x.c.lon]));
      else {
        salientes.forEach(s => { s.m.setLatLng([s.destino.lat, s.destino.lon]); s.m.setOpacity(0); });
        marcas.forEach(x => x.m.setOpacity(1));
      }
    });
    setTimeout(() => { el.classList.remove('anima'); salientes.forEach(s => capaGrupos.removeLayer(s.m)); }, 450);
  }

  function pintarConteo() {
    const caja = $('#conteo');
    if (!$('#cp-grupos').checked || !resumen.total) { caja.classList.add('oculto'); $('#aviso-zoom').classList.add('oculto'); return; }
    const b = mapa.getBounds(), vistas = marcas.filter(x => b.contains([x.c.lat, x.c.lon]));
    const n = vistas.reduce((a, x) => a + x.c.total, 0);
    caja.textContent = plural(n, 'denuncia', 'denuncias') + ' · ' + plural(vistas.length, 'marca', 'marcas') + ' en la vista';
    caja.dataset.n = n;
    caja.classList.remove('oculto');
    $('#aviso-zoom').classList.toggle('oculto', !vistas.some(x => x.c.total > 1) || mapa.getZoom() >= 14);
  }
  function limpiarGrupos() { capaGrupos.clearLayers(); marcas = []; zoomDibujado = null; $('#conteo').classList.add('oculto'); $('#aviso-zoom').classList.add('oculto'); }

  async function cargarCeldas() {
    if (ctlCeldas) ctlCeldas.abort();
    cargarPuntos();
    if (!$('#cp-grupos').checked || fechasMal()) { limpiarGrupos(); return; }
    ctlCeldas = new AbortController();
    const mia = ++secuencia;
    cargando(1);
    try {
      const r = await pedir('/celdas', filtros(cuadricula()), ctlCeldas.signal);
      if (mia !== secuencia) return;
      dibujar(r.celdas);
      pintarConteo();
      error('');
    } catch (e) { if (e.name !== 'AbortError') error(e.message); }
    finally { cargando(-1); }
  }

  /* ---------- puntos: la cuadrícula más fina que admite la consulta (60 columnas), sin números ---------- */
  let ctlPuntos = null;
  async function cargarPuntos() {
    if (ctlPuntos) ctlPuntos.abort();
    if (!$('#cp-puntos').checked || fechasMal()) { capaPuntos.clearLayers(); return; }
    ctlPuntos = new AbortController();
    cargando(1);
    try {
      const r = await pedir('/celdas', filtros(Object.assign(cuadricula(), { columnas: 60 })), ctlPuntos.signal);
      capaPuntos.clearLayers();
      const col = colorGrupo() || '#111827';
      r.celdas.forEach(c => L.circleMarker([c.lat, c.lon], { renderer: lienzoPuntos, radius: 5, weight: 1.5, color: '#fff', fillColor: col, fillOpacity: .95 })
        .bindTooltip(c.total === 1 ? '1 denuncia' : fmt(c.total) + ' denuncias').on('click', () => abrirGrupo(c)).addTo(capaPuntos));
    } catch (e) { if (e.name !== 'AbortError') error(e.message); }
    finally { cargando(-1); }
  }

  /* ---------- tabla de recientes ---------- */
  let recientes = [], pagina = 0;
  function pintarTabla() {
    const paginas = Math.max(1, Math.ceil(recientes.length / POR_PAGINA));
    pagina = Math.min(pagina, paginas - 1);
    $('#rec-filas').innerHTML = recientes.length ? recientes.slice(pagina * POR_PAGINA, (pagina + 1) * POR_PAGINA).map(x =>
      '<tr><td><span class="exp"><small>Exp.</small>' + x.id + '-' + x.anio + '</span></td>' +
      '<td><span class="td-mod">' + icoModalidad(x.modalidadCodigo) + '<span>' + esc(x.modalidad) + '</span></span></td>' +
      '<td>' + esc(x.sector) + '</td><td><span class="est" style="--c:' + esc(x.color) + '">' + esc(x.estado) + '</span></td>' +
      '<td>' + esc(x.fecha) + '<small class="s">' + antiguedad(x.fecha) + '</small></td></tr>').join('')
      : '<tr><td colspan="5" class="sin-dato">No hay denuncias con estos filtros.</td></tr>';
    $('#rec-pag').textContent = 'Página ' + (pagina + 1) + ' de ' + paginas;
    $('#rec-ant').disabled = pagina === 0;
    $('#rec-sig').disabled = pagina >= paginas - 1;
    $('#rec-nota').textContent = (resumen.total > recientes.length ? 'Las ' + recientes.length + ' más recientes de ' + fmt(resumen.total) : plural(recientes.length, 'denuncia', 'denuncias')) + ' · sin datos personales';
  }
  $('#rec-ant').addEventListener('click', () => { pagina--; pintarTabla(); });
  $('#rec-sig').addEventListener('click', () => { pagina++; pintarTabla(); });

  /* ---------- eventos ---------- */
  let temporizador = 0, ctlResumen = null;
  async function refrescar() {
    if (ctlResumen) ctlResumen.abort();
    ctlResumen = new AbortController();
    const senal = ctlResumen.signal;
    if (fechasMal()) { error('La fecha inicial no puede ser posterior a la final.'); return; }
    cargando(1);
    try {
      const [r, det] = await Promise.all([pedir('/resumen', filtros(), senal), pedir('/celda', filtros(TODO), senal)]);
      resumen = r;
      recientes = det.denuncias;
      pagina = 0;
      error('');
      pintarSectores();
      pintarLeyenda();
      pintarTabla();
      $('#mapa-vacio').classList.toggle('oculto', r.total > 0);
      if (elegido && sectores.has(elegido)) abrirSector(elegido); else pintarResumen();
      await cargarCeldas();
    } catch (e) { if (e.name !== 'AbortError') error(e.message); }
    finally { cargando(-1); }
  }
  function cambio() {
    clearTimeout(temporizador);
    if (ctlCeldas) ctlCeldas.abort();
    limpiarGrupos();
    pintarChips();
    temporizador = setTimeout(refrescar, 200);
  }
  function enfocarSector() {
    const id = Number($('#f-sector').value);
    elegido = id || null;
    if (id && sectores.has(id)) mapa.fitBounds(sectores.get(id).getBounds(), { padding: [30, 30], maxZoom: 15 });
  }
  /** El periodo elegido rellena las fechas; «Todo el periodo» las deja vacías. */
  function aplicarPeriodo() {
    const s = $('#f-periodo');
    if (s.value === 'propio') return;
    $('#f-desde').value = s.value === 'anio' ? s.dataset.anio || '' : s.value === '90d' ? s.dataset.d90 || '' : '';
    $('#f-hasta').value = '';
  }
  function quitar() {
    form.reset();
    aplicarPeriodo();                                   // «Último año» por defecto
    $('#cp-calor').checked = true;
    $('#cp-grupos').checked = true;
    $('#cp-puntos').checked = false;
    elegido = null;
    cambio();
    if (capaSectores) mapa.fitBounds(capaSectores.getBounds(), { padding: [10, 10] });
  }
  form.addEventListener('change', e => {
    if (e.target.id === 'f-sector') enfocarSector();
    if (e.target.id === 'f-periodo') aplicarPeriodo();
    if (e.target.id === 'f-desde' || e.target.id === 'f-hasta') $('#f-periodo').value = 'propio';
    cambio();
  });
  $('#f-limpiar').addEventListener('click', quitar);
  $('#vacio-limpiar').addEventListener('click', quitar);
  $('#cp-calor').addEventListener('change', () => { pintarSectores(); pintarLeyenda(); });
  $('#cp-grupos').addEventListener('change', () => { limpiarGrupos(); pintarLeyenda(); cargarCeldas(); });
  $('#cp-puntos').addEventListener('change', () => { pintarLeyenda(); cargarPuntos(); });
  let t2 = 0;
  mapa.on('movestart', () => { if (ctlCeldas) ctlCeldas.abort(); });
  mapa.on('moveend', () => { clearTimeout(t2); t2 = setTimeout(() => { pintarSectores(); cargarCeldas(); }, 220); });

  /* ---------- arranque (admite ?sector=, ?desde=, ?modalidad=… desde el Inicio y los reportes) ---------- */
  (async function iniciar() {
    mapa.setView([-12.03, -77.05], 11);
    cargando(1);
    try {
      const f = await pedir('/filtros');
      modalidades.push(...f.modalidades);
      llenar($('#f-modalidad'), f.modalidades, 'id', 'texto');
      llenar($('#f-estado'), f.estados, 'codigo', 'texto');
      await cargarSectores();
      const url = new URLSearchParams(location.search);
      if (url.has('periodo')) $('#f-periodo').value = url.get('periodo');
      if (url.has('desde') || url.has('hasta')) $('#f-periodo').value = 'propio';
      aplicarPeriodo();
      url.forEach((v, k) => { const c = form.elements.namedItem(k); if (c) c.value = v; });
      pintarChips();
      if ($('#f-sector').value) enfocarSector();
      await refrescar();
    } catch (e) { error(e.message); }
    finally { cargando(-1); }
  })();
})();
