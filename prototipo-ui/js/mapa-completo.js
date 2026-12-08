/* SIGDAE · botón de pantalla completa para los mapas Leaflet (solo presentación).
   Es una capa que ocupa toda la ventana, no la Fullscreen API: así el cajón de una denuncia, que se abre al pulsar
   un punto, se sigue viendo encima del mapa. Uso: SIGDAE.pantallaCompleta(mapa, caja) con la caja que se amplía. */
(function () {
  'use strict';
  let abierto = null;

  function pantallaCompleta(mapa, caja) {
    caja = caja || mapa.getContainer();
    const marco = L.DomUtil.create('div', 'leaflet-bar mapa-amp');
    const btn = L.DomUtil.create('button', '', marco);
    btn.type = 'button';
    // el dibujo se crea una vez: si se reemplazara al pulsarlo, Leaflet tomaría ese clic como un clic en el mapa
    btn.innerHTML = '<svg class="i" aria-hidden="true"><use href="#i-maximize"/></svg>';
    L.DomEvent.disableClickPropagation(marco);
    L.DomEvent.disableScrollPropagation(marco);

    function pintar(activo) {
      const texto = activo ? 'Salir de pantalla completa' : 'Ver el mapa en pantalla completa';
      btn.setAttribute('aria-label', texto);
      btn.setAttribute('aria-pressed', String(activo));
      btn.title = activo ? texto + ' (Esc)' : texto;
      btn.querySelector('use').setAttribute('href', activo ? '#i-x' : '#i-maximize');
    }

    /** Recalcula el tamaño del mapa sin mover lo que se estaba viendo. */
    function conservando(cambiar) {
      const centro = mapa.getCenter(), zoom = mapa.getZoom();
      cambiar();
      mapa.invalidateSize({ animate: false, pan: false });
      mapa.setView(centro, zoom, { animate: false });
      btn.focus({ preventScroll: true });
    }

    function abrir() {
      const hueco = document.createElement('div');
      hueco.style.height = caja.offsetHeight + 'px';   // la página no salta mientras el mapa está fuera
      const inertes = [];
      const rueda = mapa.scrollWheelZoom.enabled();
      conservando(() => {
        caja.before(hueco);
        document.body.appendChild(caja);
        caja.classList.add('mapa-completo');
        [...document.body.children].forEach(x => {
          if (x !== caja && !x.inert && x.id !== 'toasts') { x.inert = true; inertes.push(x); }
        });
        document.documentElement.classList.add('sin-desplazar');
        mapa.scrollWheelZoom.enable();
        pintar(true);
      });
      abierto = {
        btn,
        cerrar() {
          conservando(() => {
            inertes.forEach(x => { x.inert = false; });
            document.documentElement.classList.remove('sin-desplazar');
            caja.classList.remove('mapa-completo');
            hueco.replaceWith(caja);
            if (!rueda) mapa.scrollWheelZoom.disable();
            pintar(false);
          });
          abierto = null;
        }
      };
    }

    btn.addEventListener('click', () => { if (abierto && abierto.btn === btn) abierto.cerrar(); else abrir(); });
    pintar(false);
    const Control = L.Control.extend({ options: { position: 'topright' }, onAdd: () => marco });
    new Control().addTo(mapa);
  }

  // en captura: si hay un cajón, un diálogo o un menú abierto, Esc cierra primero eso
  window.addEventListener('keydown', e => {
    if (e.key !== 'Escape' || !abierto || document.querySelector('.cajon, .modal-f, .menu:not([hidden])')) return;
    e.preventDefault();
    abierto.cerrar();
  }, true);

  window.SIGDAE = Object.assign(window.SIGDAE || {}, { pantallaCompleta });
})();
