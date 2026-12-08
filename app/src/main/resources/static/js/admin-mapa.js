/* SIGDAE · mapa de comisarías del administrador. Leaflet local; los puntos y contornos vienen de pkg_ui_geography
   (script 48) y la ficha de las lecturas que ya existían. Las comisarías cercanas se agrupan según el zoom y los
   grupos se separan o se juntan con animación. Cada división tiene color y número. Solo comisarías: ningún dato de
   denunciantes. */
(function () {
  'use strict';
  const el = document.getElementById('ad-mapa');
  if (!el || !window.L) return;
  const $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
  const API = document.body.dataset.api;
  const caja = $('#ad-mapa-caja'), ficha = $('#ad-ficha'), vacia = ficha.innerHTML;
  const esc = t => String(t == null ? '' : t).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const num = n => String(n).replace(/\B(?=(\d{3})+(?!\d))/g, '.');
  const plano = t => t.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
  const plural = (n, uno, varios) => num(n) + ' ' + (n === 1 ? uno : varios);
  const ico = n => '<svg class="i s16" aria-hidden="true"><use href="#i-' + n + '"/></svg>';
  const quieto = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  const divisiones = new Map($$('.ad-ley button').map(b => [Number(b.dataset.division), { color: b.dataset.color, numero: b.dataset.numero }]));
  const de = id => divisiones.get(id) || { color: '#475569', numero: '?' };

  const mapa = L.map(el, { zoomControl: false, minZoom: 9, maxZoom: 17 }).setView([-12.0464, -77.0428], 10);
  window.SIGDAE.pantallaCompleta(mapa, caja);
  L.control.zoom({ position: 'topright', zoomInTitle: 'Acercar', zoomOutTitle: 'Alejar' }).addTo(mapa);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> contributors'
  }).addTo(mapa);

  const capaSectores = L.layerGroup().addTo(mapa), capaMarcas = L.layerGroup().addTo(mapa);
  let todos = [], vistos = [], marcas = [], elegida = null, zoomDibujado = null, turno = 0;

  /* ---------- grupos ---------- */
  function agrupar(puntos, zoom) {
    const grupos = [];
    puntos.forEach(p => {
      const xy = mapa.project([p.lat, p.lon], zoom);
      const g = p.id !== elegida && grupos.find(x => !x.fijo && x.xy.distanceTo(xy) < 44);
      if (g) {
        g.miembros.push(p);
        g.lat += (p.lat - g.lat) / g.miembros.length;
        g.lon += (p.lon - g.lon) / g.miembros.length;
      } else {
        grupos.push({ xy, lat: p.lat, lon: p.lon, miembros: [p], fijo: p.id === elegida });
      }
    });
    return grupos;
  }

  function icono(g) {
    if (g.miembros.length === 1) {
      const p = g.miembros[0], d = de(p.divisionId);
      return L.divIcon({ className: 'ad-marca' + (p.id === elegida ? ' elegida' : ''), iconSize: [28, 28],
        html: '<span class="ad-pin" style="--c:' + d.color + '">' + d.numero + '</span>' });
    }
    const ids = new Set(g.miembros.map(p => p.divisionId));
    const color = ids.size === 1 ? de(g.miembros[0].divisionId).color : '#00241C';
    const t = Math.round(32 + Math.min(18, g.miembros.length));
    return L.divIcon({ className: 'ad-marca', iconSize: [t, t], html: '<span class="ad-cumulo" style="--c:' + color + '">' + g.miembros.length + '</span>' });
  }

  function texto(g) {
    if (g.miembros.length === 1) {
      const p = g.miembros[0];
      return p.nombre + ' · ' + p.division + ' · ' + plural(p.denuncias, 'denuncia', 'denuncias');
    }
    return g.miembros.length + ' comisarías agrupadas · ' + plural(g.miembros.reduce((a, p) => a + p.denuncias, 0), 'denuncia', 'denuncias');
  }

  function crear(g, desde) {
    const m = L.marker(desde || [g.lat, g.lon], { icon: icono(g), keyboard: true, riseOnHover: true,
      zIndexOffset: g.fijo ? 1000 : 0 });
    m.bindTooltip(esc(texto(g)), { direction: 'top', offset: [0, -14] });
    const pulsar = () => {
      if (g.miembros.length === 1) { elegir(g.miembros[0].id, true); return; }
      const b = L.latLngBounds(g.miembros.map(p => [p.lat, p.lon]));
      mapa.flyToBounds(b, { padding: [70, 70], maxZoom: Math.min(17, mapa.getZoom() + 3), duration: quieto ? 0 : .6 });
    };
    m.on('click', pulsar);
    m.on('keydown', e => { if (e.originalEvent.key === 'Enter' || e.originalEvent.key === ' ') { L.DomEvent.preventDefault(e.originalEvent); pulsar(); } });
    m.on('add', () => {
      const n = m.getElement();
      n.setAttribute('aria-label', texto(g) + (g.miembros.length > 1 ? '. Pulse para acercar' : '. Pulse para ver la ficha'));
    });
    return m;
  }

  const cercana = (g, lista) => lista.reduce((a, b) => (!a || Math.hypot(b.lat - g.lat, b.lon - g.lon) < Math.hypot(a.lat - g.lat, a.lon - g.lon)) ? b : a, null);

  /** Al acercar, cada marca nace del grupo que la contenía; al alejar, aparece fundiéndose. */
  function dibujar() {
    const zoom = mapa.getZoom(), antes = marcas.map(x => x.g);
    const grupos = agrupar(vistos, zoom);
    const animar = !quieto && zoomDibujado !== null && zoom !== zoomDibujado && antes.length;
    const acerca = animar && zoom > zoomDibujado;
    capaMarcas.clearLayers();
    marcas = grupos.map(g => {
      const origen = acerca ? cercana(g, antes) : null;
      const m = crear(g, origen ? [origen.lat, origen.lon] : null);
      m.addTo(capaMarcas);
      if (animar && !acerca) m.setOpacity(0);
      return { g, m };
    });
    zoomDibujado = zoom;
    if (!animar) return;
    void el.offsetWidth;
    el.classList.add('anima');
    requestAnimationFrame(() => marcas.forEach(x => { x.m.setLatLng([x.g.lat, x.g.lon]); x.m.setOpacity(1); }));
    setTimeout(() => el.classList.remove('anima'), 450);
  }
  mapa.on('zoomend', dibujar);

  /* ---------- filtros ---------- */
  function filtrar(ajustar) {
    const t = plano($('#q').value), d = Number($('#division').value) || null;
    const exacta = todos.find(p => t && plano(p.nombre) === t);
    vistos = todos.filter(p => (!d || p.divisionId === d) && (!t || plano(p.nombre).includes(t)));
    $('#ad-cnt').textContent = plural(vistos.length, 'comisaría', 'comisarías');
    $$('.ad-ley button').forEach(b => b.setAttribute('aria-pressed', String(Number(b.dataset.division) === d)));
    zoomDibujado = null;
    if (ajustar && vistos.length && !exacta) mapa.fitBounds(L.latLngBounds(vistos.map(p => [p.lat, p.lon])), { padding: [30, 30], maxZoom: 14, animate: false });
    dibujar();
    if (exacta && exacta.id !== elegida) elegir(exacta.id, false);
  }
  let espera = null;
  $('#q').addEventListener('input', () => { clearTimeout(espera); espera = setTimeout(() => filtrar(true), 250); });
  $('#q').addEventListener('keydown', e => {
    if (e.key !== 'Enter') return;
    e.preventDefault();
    clearTimeout(espera);
    filtrar(true);
    if (e.target.value.trim() && vistos.length) elegir(vistos[0].id, true);
  });
  $('#division').addEventListener('change', () => filtrar(true));
  $$('.ad-ley button').forEach(b => b.addEventListener('click', () => {
    $('#division').value = b.getAttribute('aria-pressed') === 'true' ? '' : b.dataset.division;
    filtrar(true);
  }));

  /* ---------- comisaría elegida ---------- */
  async function pedir(ruta) {
    const r = await fetch(API + ruta, { headers: { Accept: 'application/json' }, credentials: 'same-origin' });
    if (r.redirected && /\/login/.test(r.url)) { window.location.href = r.url; }
    const cuerpo = await r.json();
    if (!r.ok) throw new Error(cuerpo.error || 'No se pudo completar la consulta.');
    return cuerpo;
  }

  function cerrar() {
    turno++;
    elegida = null;
    capaSectores.clearLayers();
    ficha.innerHTML = vacia;
    history.replaceState(null, '', location.pathname);
    zoomDibujado = null;
    dibujar();
  }

  function pintarFicha(f, p) {
    const d = de(p.divisionId), max = Math.max(1, ...f.sectores.map(s => s.denuncias)), maxR = Math.max(1, ...f.rangos.map(r => r.total));
    const barra = (nombre, valor, m, color, attrs) => '<li' + (attrs || '') + '><span>' + esc(nombre) + '</span><span class="ad-riel" aria-hidden="true"><i style="width:' + (100 * valor / m) + '%;background:' + color + '"></i></span><b>' + num(valor) + '</b></li>';
    const jefe = f.comandantes.length
      ? f.comandantes.map(c => '<span class="ad-persona"><a href="' + document.body.dataset.oficial + c.id + '">' + esc(c.nombre) + '</a><span class="ad-cip">CIP ' + esc(c.cip) + '</span></span>').join('')
      : '<span class="ad-chip ambar">' + ico('triangle-alert') + 'Sin comandante activo</span>';
    ficha.innerHTML = '<header><span class="ad-div" style="--c:' + d.color + '">' + d.numero + '</span><div><h2>' + esc(f.nombre) + '</h2><p>' + esc(f.division) + '</p></div>'
      + '<button type="button" class="btn btn-s btn-ch" data-cerrar-ficha aria-label="Cerrar la ficha">' + ico('x') + '</button></header>'
      + '<dl><dt>Dirección</dt><dd>' + esc(f.direccion) + '</dd><dt>Teléfono</dt><dd>' + esc(f.telefono) + '</dd><dt>Comandante</dt><dd>' + jefe + '</dd></dl>'
      + '<h3>Sectores y denuncias</h3>' + (f.sectores.length ? '<ul class="ad-mini-barras">' + f.sectores.map(s => barra(s.nombre, s.denuncias, max, d.color, ' data-sector="' + s.id + '"')).join('') + '</ul>' : '<p class="ay">No tiene sectores.</p>')
      + '<h3>Oficiales por rango <small>' + num(f.oficiales) + ' en total, ' + num(f.activos) + ' activos</small></h3><ul class="ad-mini-barras">' + f.rangos.map(r => barra(r.nombre, r.total, maxR, '#2B63A6')).join('') + '</ul>'
      + '<div class="ad-ficha-acc"><a class="btn btn-p btn-ch" href="' + document.body.dataset.editar + f.id + '">' + ico('file-pen') + 'Editar</a>'
      + '<a class="btn btn-s btn-ch" href="' + document.body.dataset.personal + '?comisaria=' + f.id + '">' + ico('users') + 'Ver personal</a></div>';
    ficha.querySelector('[data-cerrar-ficha]').addEventListener('click', () => { cerrar(); el.focus(); });
  }

  async function elegir(id, enfocar) {
    const p = todos.find(x => x.id === id);
    if (!p) return;
    const mio = ++turno;
    elegida = id;
    capaSectores.clearLayers();
    ficha.innerHTML = '<div class="ad-ficha-vacia"><b>Cargando la ficha…</b></div>';
    history.replaceState(null, '', location.pathname + '?comisaria=' + id);
    zoomDibujado = null;
    dibujar();
    try {
      const [f, c] = await Promise.all([pedir('/comisaria/' + id), pedir('/mapa/' + id)]);
      if (mio !== turno) return;
      pintarFicha(f, p);
      const color = de(p.divisionId).color;
      const capas = c.sectores.map(s => L.geoJSON(s.geometria, { style: { color, weight: 2.5, fillColor: color, fillOpacity: .18 } })
        .bindTooltip(esc(s.nombre + ': ' + plural(s.denuncias, 'denuncia', 'denuncias')), { sticky: true })
        .on('mouseover', e => e.target.setStyle({ fillOpacity: .38 }))
        .on('mouseout', e => e.target.setStyle({ fillOpacity: .18 }))
        .addTo(capaSectores));
      if (capas.length) mapa.flyToBounds(L.featureGroup(capas).getBounds(), { padding: [40, 40], maxZoom: 15, duration: quieto ? 0 : .7 });
      else mapa.setView([p.lat, p.lon], 14);
      if (enfocar) ficha.focus({ preventScroll: true });
    } catch (e) {
      if (mio === turno) ficha.innerHTML = '<div class="aviso mal" role="alert">' + ico('circle-alert') + '<span>' + esc(e.message) + '</span></div>';
    }
  }
  document.addEventListener('keydown', e => {
    if (e.key === 'Escape' && !e.defaultPrevented && elegida !== null && ficha.contains(document.activeElement)) { cerrar(); el.focus(); }
  });

  /* ---------- inicio ---------- */
  pedir('/mapa').then(r => {
    todos = r.comisarias.filter(p => p.lat !== null && p.lon !== null);
    const inicial = Number(new URLSearchParams(location.search).get('comisaria')) || null;
    filtrar(true);
    if (inicial) elegir(inicial, false);
  }).catch(e => { $('#ad-cnt').textContent = e.message; });
})();
