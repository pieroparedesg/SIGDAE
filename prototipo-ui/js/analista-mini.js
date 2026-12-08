/* SIGDAE · mini mapa de calor del inicio del analista, solo lectura, con el periodo elegido.
   Usa las mismas respuestas del mapa del delito (/analista/api/sectores y /resumen). */
(function () {
  'use strict';
  const el = document.getElementById('ana-mini');
  if (!el || !window.L) return;
  const calor = window.SIGDAE.calor;
  const mapa = L.map(el, { zoomControl: false, dragging: false, scrollWheelZoom: false, doubleClickZoom: false,
    boxZoom: false, keyboard: false, touchZoom: false, zoomSnap: .1 });
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a>'
  }).addTo(mapa);
  mapa.setView([-12.05, -77.04], 10);
  const pedir = ruta => fetch(el.dataset.api + ruta, { credentials: 'same-origin', headers: { Accept: 'application/json' } })
    .then(r => { if (!r.ok) throw new Error(); return r.json(); });
  const ley = document.getElementById('ana-mini-ley');
  Promise.all([pedir('/sectores'), pedir('/resumen?desde=' + el.dataset.desde)]).then(([gj, r]) => {
    const capa = L.geoJSON(gj, {
      interactive: false,
      style: f => ({ color: '#4B5563', weight: .5, opacity: .8, fillColor: calor.color(r.sectores[f.properties.id], r.clases), fillOpacity: .9 })
    }).addTo(mapa);
    // el grueso de los sectores es Lima y Callao: se ajusta a ellos y no a los extremos
    mapa.fitBounds(capa.getBounds().pad(-.12));
    // leyenda corta: de menos a más denuncias; el detalle por tramos está en el mapa del delito
    const t = r.clases || [];
    ley.innerHTML = t.length ? '<span>' + t[0].min + '</span>' + t.map(c => '<i style="background:' + calor.color(c.min, t)
      + '" title="' + c.min + (c.max > c.min ? ' a ' + c.max : '') + ' denuncias: ' + c.sectores + ' sectores"></i>').join('')
      + '<span>' + t[t.length - 1].max + ' denuncias</span>' : '';
  }).catch(() => { ley.textContent = 'No se pudo cargar el mapa de calor.'; });
})();
