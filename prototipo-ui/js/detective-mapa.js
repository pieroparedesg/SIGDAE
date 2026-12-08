/* SIGDAE · «Mis casos en el mapa» del detective (solo presentación). El servidor entrega en data-casos sus casos
   activos con punto {id, lat, lon, color, modalidad} y en data-sectores los sectores de su comisaría. */
(function () {
  'use strict';
  const el = document.getElementById('mapa-casos');
  if (!el || !window.L) return;
  const leer = t => { try { return JSON.parse(t || '[]'); } catch (e) { return []; } };
  const casos = leer(el.dataset.casos);
  const mapa = L.map(el, { zoomControl: false, scrollWheelZoom: false, minZoom: 9, maxZoom: 18 });
  if (window.SIGDAE && window.SIGDAE.pantallaCompleta) window.SIGDAE.pantallaCompleta(mapa);
  L.control.zoom({ position: 'bottomleft', zoomInTitle: 'Acercar', zoomOutTitle: 'Alejar' }).addTo(mapa);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> contributors'
  }).addTo(mapa);

  const sectores = L.featureGroup().addTo(mapa);
  leer(el.dataset.sectores).forEach(s => {
    try { L.geoJSON(JSON.parse(s.geojson), { style: { color: '#005643', weight: 1.5, fillColor: '#005643', fillOpacity: .05 }, interactive: false }).addTo(sectores); } catch (e) { /* sector sin polígono */ }
  });

  const pin = c => L.divIcon({ className: '', iconSize: [26, 34], iconAnchor: [13, 34], popupAnchor: [0, -30],
    html: '<svg viewBox="0 0 28 36" width="26" height="34" aria-hidden="true"><path d="M14 35S2 23 2 13a12 12 0 0 1 24 0c0 10-12 22-12 22z" fill="' + c + '" stroke="#fff" stroke-width="2"/><circle cx="14" cy="13" r="4.5" fill="#fff"/></svg>' });
  casos.forEach(p => {
    // El cajón se abre solo desde «Abrir caso»: el marcador muestra primero una ficha corta.
    const ficha = document.createElement('div');
    ficha.className = 'mapa-ficha';
    ficha.innerHTML = '<b></b><span></span><button type="button" class="btn btn-s btn-ch">Abrir caso</button>';
    ficha.querySelector('b').textContent = 'Denuncia ' + p.id;
    ficha.querySelector('span').textContent = p.modalidad;
    const boton = ficha.querySelector('button');
    boton.addEventListener('click', () => { mapa.closePopup(); if (window.SIGDAE && window.SIGDAE.abrirCajon) window.SIGDAE.abrirCajon(p.id, null); });
    L.marker([p.lat, p.lon], { icon: pin(p.color), title: 'Denuncia ' + p.id + ' · ' + p.modalidad, keyboard: true }).addTo(mapa).bindPopup(ficha);
  });

  const encuadrar = () => {
    mapa.invalidateSize(false);
    const limites = sectores.getLayers().length ? sectores.getBounds() : null;
    if (limites) { casos.forEach(p => limites.extend([p.lat, p.lon])); mapa.fitBounds(limites, { padding: [18, 18], animate: false }); }
    else if (casos.length) mapa.fitBounds(casos.map(p => [p.lat, p.lon]), { padding: [30, 30], maxZoom: 15, animate: false });
    else mapa.setView([-12.0464, -77.0428], 12, { animate: false });
  };
  encuadrar();
  setTimeout(encuadrar, 300);
})();
