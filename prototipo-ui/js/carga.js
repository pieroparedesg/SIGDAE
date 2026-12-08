/* SIGDAE · indicador de carga entre páginas (escudo con barra fina).
   - Aparece al navegar por un enlace o al enviar un formulario, solo si la respuesta tarda más de ~160 ms.
   - Una vez visible, no se oculta antes de ~300 ms (no parpadea); si la navegación no descarga una página nueva
     (descarga de archivo, regreso con el botón «atrás») se oculta solo, y a los 12 s en cualquier caso.
   - No altera los envíos: no cancela ni retrasa el evento, no toca los campos (CSRF, sesión y POST siguen igual).
   - Si este script falla o no carga, no aparece nada. Con prefers-reduced-motion no hay movimiento. */
(function () {
  'use strict';
  const RETRASO = 160, MINIMO = 300, MAXIMO = 12000;
  let el = null, desde = 0, tRetraso = null, tMax = null, tMin = null;

  function crear() {
    if (el) return el;
    const icono = document.querySelector('link[rel~="icon"]');
    el = document.createElement('div');
    el.id = 'carga';
    el.setAttribute('role', 'status');
    el.setAttribute('aria-live', 'polite');
    el.innerHTML = '<span class="carga-barra" aria-hidden="true"></span><span class="carga-pill">' +
      (icono ? '<img src="' + icono.href + '" alt="" width="18" height="22">' : '') + '<span>Cargando…</span></span>';
    document.body.appendChild(el);
    return el;
  }
  function mostrar() {
    tRetraso = null;
    crear().classList.add('on');
    desde = Date.now();
    clearTimeout(tMax); tMax = setTimeout(ocultar, MAXIMO);
  }
  function programar() {
    if (tRetraso !== null || (el && el.classList.contains('on'))) return;
    tRetraso = setTimeout(mostrar, RETRASO);
  }
  function ocultar() {
    clearTimeout(tRetraso); tRetraso = null;
    clearTimeout(tMax); tMax = null;
    if (!el || !el.classList.contains('on')) return;
    const falta = Math.max(0, MINIMO - (Date.now() - desde));
    clearTimeout(tMin);
    tMin = setTimeout(() => el.classList.remove('on'), falta);
  }

  const EXCLUIDO = /\/(export|descargar)\b|\.(csv|pdf|xlsx?|zip|png|jpe?g)(\?|$)/i;

  document.addEventListener('click', e => {
    if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    const a = e.target.closest && e.target.closest('a[href]');
    if (!a || (a.target && a.target !== '_self') || a.hasAttribute('download') || a.hasAttribute('data-sin-carga')) return;
    if (!/^https?:$/.test(a.protocol) || a.origin !== location.origin) return;
    if (a.pathname === location.pathname && a.search === location.search && (a.hash || a.getAttribute('href').charAt(0) === '#')) return;
    if (EXCLUIDO.test(a.pathname + a.search)) return;
    programar();
  });

  document.addEventListener('submit', e => {
    const f = e.target;
    if (e.defaultPrevented || !f || f.hasAttribute('data-sin-carga') || (f.target && f.target !== '_self')) return;
    programar();
  });

  // Regreso con «atrás/adelante» desde la memoria del navegador, o página que sigue abierta: se oculta sola.
  window.addEventListener('pageshow', e => { if (e.persisted) ocultar(); });
  window.addEventListener('pagehide', () => { clearTimeout(tRetraso); tRetraso = null; });
})();
