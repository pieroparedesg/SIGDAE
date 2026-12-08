/* SIGDAE · mini-mapa del inicio del analista: intensidad por sector de los últimos 90 días, solo lectura.
   Usa las mismas respuestas del mapa del delito (/analista/api/sectores y /resumen). */
(function () {
  'use strict';
  const el = document.getElementById('ana-mini');
  if (!el || !window.L) return;
  const RAMPA = ['#EAF2EC', '#A6CDB8', '#4F9577', '#005643'];
  const color = t => RAMPA[Math.min(RAMPA.length - 1, Math.floor(t * RAMPA.length))];
  const mapa = L.map(el, { zoomControl: false, dragging: false, scrollWheelZoom: false, doubleClickZoom: false,
    boxZoom: false, keyboard: false, touchZoom: false, zoomSnap: .1 });
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a>'
  }).addTo(mapa);
  mapa.setView([-12.05, -77.04], 10);
  const pedir = ruta => fetch(el.dataset.api + ruta, { credentials: 'same-origin', headers: { Accept: 'application/json' } })
    .then(r => { if (!r.ok) throw new Error(); return r.json(); });
  Promise.all([pedir('/sectores'), pedir('/resumen?desde=' + el.dataset.desde)]).then(([gj, r]) => {
    const capa = L.geoJSON(gj, {
      interactive: false,
      style: f => ({ color: '#5F746B', weight: .5, opacity: .7, fillColor: color(r.max ? (r.sectores[f.properties.id] || 0) / r.max : 0), fillOpacity: .85 })
    }).addTo(mapa);
    // el grueso de los sectores es Lima y Callao: se ajusta a ellos y no a los extremos
    mapa.fitBounds(capa.getBounds().pad(-.12));
    document.getElementById('ana-mini-ley').innerHTML = '<span>0</span><i style="background:linear-gradient(to right,' + RAMPA.join(',') + ')"></i><span>' + r.max + ' por sector</span>';
  }).catch(() => { document.getElementById('ana-mini-ley').textContent = 'No se pudo cargar el mapa de intensidad.'; });
})();
