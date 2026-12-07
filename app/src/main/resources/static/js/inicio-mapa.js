/* SIGDAE · mini-mapa de la pantalla de inicio (solo presentación). Los puntos los entrega el servidor en data-puntos:
   · mesa: las denuncias de la comisaría {id, lat, lon, m (modalidad), e (estado)}, que se agrupan según el zoom;
   · comisario: un marcador por sector {nombre, lat, lon, total}. */
(function () {
  'use strict';
  const el = document.getElementById('mini-mapa');
  if (!el || !window.L) return;
  let pts = [];
  try { pts = JSON.parse(el.dataset.puntos || '[]'); } catch (e) { pts = []; }
  const mapa = L.map(el, { zoomControl: false, scrollWheelZoom: false, minZoom: 9, maxZoom: 18 });
  if (window.SIGDAE && window.SIGDAE.pantallaCompleta) window.SIGDAE.pantallaCompleta(mapa);
  L.control.zoom({ position: 'bottomleft', zoomInTitle: 'Acercar', zoomOutTitle: 'Alejar' }).addTo(mapa);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> contributors'
  }).addTo(mapa);
  // Area de la comisaria: los poligonos de sus sectores (data-sectores); el mapa se ajusta a ella al abrirse.
  let area = null;
  try {
    const grupo = L.featureGroup().addTo(mapa);
    JSON.parse(el.dataset.sectores || '[]').forEach(s => {
      try { L.geoJSON(JSON.parse(s.geojson), { style: { color: '#005643', weight: 1.5, fillColor: '#005643', fillOpacity: .05 }, interactive: false }).addTo(grupo); } catch (e) { /* sector sin poligono */ }
    });
    if (grupo.getLayers().length) area = grupo.getBounds();
  } catch (e) { area = null; }
  if (!pts.length) { if (area) mapa.fitBounds(area, { padding: [24, 24] }); else mapa.setView([-12.0464, -77.0428], 12); return; }
  const num = n => Number(n).toLocaleString('en-US');
  const esc = t => String(t).replace(/[<>&"]/g, '');

  if (pts[0].total !== undefined) {            // modo sectores (comisario)
    const limites = [];
    pts.forEach(p => {
      limites.push([p.lat, p.lon]);
      const texto = p.nombre + ': ' + num(p.total) + (p.total === 1 ? ' denuncia' : ' denuncias');
      L.marker([p.lat, p.lon], { title: texto, alt: texto, keyboard: true,
        icon: L.divIcon({ className: '', html: '<span class="mini-g">' + num(p.total) + '</span>', iconSize: [42, 42] }) })
        .addTo(mapa).bindTooltip('<b>' + esc(p.nombre) + '</b><br>' + num(p.total) + ' denuncias', { direction: 'top', offset: [0, -18] });
    });
    if (area) mapa.fitBounds(area, { padding: [24, 24] });
    else if (limites.length === 1) mapa.setView(limites[0], 14); else mapa.fitBounds(limites, { padding: [36, 36], maxZoom: 15 });
    return;
  }

  /* modo denuncias (mesa): agrupación por celdas de pantalla */
  const COLOR = { BUSINESS_PROTECTION_FEE: '#005643', PHONE_EXTORTION: '#A9843C', BUS_STOP_COLLECTION: '#1D4E89',
                  LOAN_SHARK_COLLECTION: '#C2410C', PROPERTY_DAMAGE_ATTACK: '#B91C1C' };
  const pin = c => L.divIcon({ className: '', iconSize: [26, 34], iconAnchor: [13, 34],
    html: '<svg viewBox="0 0 28 36" width="26" height="34" aria-hidden="true"><path d="M14 35S2 23 2 13a12 12 0 0 1 24 0c0 10-12 22-12 22z" fill="' + c + '" stroke="#fff" stroke-width="2"/><circle cx="14" cy="13" r="4.5" fill="#fff"/></svg>' });
  const capa = L.layerGroup().addTo(mapa);
  function pintar() {
    capa.clearLayers();
    const celdas = new Map();
    pts.forEach(p => {
      const xy = mapa.latLngToContainerPoint([p.lat, p.lon]);
      const k = Math.floor(xy.x / 46) + ':' + Math.floor(xy.y / 46);
      if (!celdas.has(k)) celdas.set(k, []);
      celdas.get(k).push(p);
    });
    celdas.forEach(g => {
      if (g.length === 1) {
        const p = g[0];
        const m = L.marker([p.lat, p.lon], { icon: pin(COLOR[p.m] || '#005643'), title: 'Denuncia ' + p.id, keyboard: true }).addTo(capa);
        m.on('click', () => { if (window.SIGDAE && window.SIGDAE.abrirCajon) window.SIGDAE.abrirCajon(p.id, null); });
      } else {
        const lat = g.reduce((a, p) => a + p.lat, 0) / g.length, lon = g.reduce((a, p) => a + p.lon, 0) / g.length;
        const m = L.marker([lat, lon], { title: g.length + ' denuncias; clic para acercar', keyboard: true,
          icon: L.divIcon({ className: '', html: '<span class="mini-g">' + g.length + '</span>', iconSize: [42, 42] }) }).addTo(capa);
        m.on('click', () => mapa.fitBounds(g.map(p => [p.lat, p.lon]), { padding: [40, 40], maxZoom: 17 }));
      }
    });
  }
  mapa.on('zoomend', pintar);
  mapa.fitBounds(area || pts.map(p => [p.lat, p.lon]), { padding: [24, 24], maxZoom: 15 });
  pintar();
})();
