/* SIGDAE · mini-mapa de la pantalla de inicio (solo presentación).
   Los puntos (un sector de la comisaría con su total de denuncias) los entrega el servidor en data-puntos. */
(function () {
  'use strict';
  const el = document.getElementById('mini-mapa');
  if (!el || !window.L) return;
  let pts = [];
  try { pts = JSON.parse(el.dataset.puntos || '[]'); } catch (e) { pts = []; }
  const mapa = L.map(el, { zoomControl: false, scrollWheelZoom: false, minZoom: 9, maxZoom: 17 });
  L.control.zoom({ position: 'bottomleft', zoomInTitle: 'Acercar', zoomOutTitle: 'Alejar' }).addTo(mapa);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> contributors'
  }).addTo(mapa);
  if (!pts.length) {
    mapa.setView([-12.0464, -77.0428], 12);
    return;
  }
  const limites = [];
  pts.forEach(p => {
    const ll = [p.lat, p.lon];
    limites.push(ll);
    const texto = p.nombre + ': ' + Number(p.total).toLocaleString('en-US') + (p.total === 1 ? ' denuncia' : ' denuncias');
    const marca = L.marker(ll, {
      title: texto, alt: texto, keyboard: true,
      icon: L.divIcon({ className: '', html: '<span class="mini-g">' + Number(p.total).toLocaleString('en-US') + '</span>', iconSize: [42, 42] })
    }).addTo(mapa);
    marca.bindTooltip('<b>' + p.nombre.replace(/[<>&"]/g, '') + '</b><br>' + Number(p.total).toLocaleString('en-US') + ' denuncias', { direction: 'top', offset: [0, -18] });
  });
  if (limites.length === 1) mapa.setView(limites[0], 14);
  else mapa.fitBounds(limites, { padding: [36, 36], maxZoom: 15 });
})();
