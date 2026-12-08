/* SIGDAE · mini mapa de comisarías del inicio del administrador (solo presentación; los puntos van en data-puntos). */
(function () {
  'use strict';
  const el = document.getElementById('ad-mini');
  if (!el || !window.L) return;
  let puntos = [];
  try { puntos = JSON.parse(el.dataset.puntos || '[]'); } catch (e) { puntos = []; }
  if (!puntos.length) return;
  const mapa = L.map(el, { zoomControl: false, dragging: false, scrollWheelZoom: false, doubleClickZoom: false,
    boxZoom: false, keyboard: false, touchZoom: false, zoomSnap: .25 });
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19, attribution: '&copy; OpenStreetMap contributors'
  }).addTo(mapa);
  mapa.attributionControl.setPrefix(false);
  puntos.forEach(p => L.circleMarker([p.lat, p.lon], { radius: 4, color: '#fff', weight: 1, fillColor: p.c, fillOpacity: 1 })
    .bindTooltip(String(p.n).replace(/[<>&"]/g, '')).addTo(mapa));
  mapa.fitBounds(puntos.map(p => [p.lat, p.lon]), { padding: [10, 10] });
})();
