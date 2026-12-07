/* SIGDAE · bandeja de la mesa: búsqueda mientras se escribe, atajo «/» y filtro de modalidad (solo presentación;
   el filtrado lo hace el servidor con pkg_ui_query.search_inbox). */
(function () {
  'use strict';
  const form = document.getElementById('f-bandeja');
  if (!form) return;
  const q = document.getElementById('q'), mod = document.getElementById('f-mod');
  let t = null;
  const enviar = () => form.requestSubmit ? form.requestSubmit() : form.submit();
  q.addEventListener('input', () => { clearTimeout(t); t = setTimeout(enviar, 450); });
  mod.addEventListener('change', enviar);
  if (q.value) { const n = q.value.length; q.focus(); q.setSelectionRange(n, n); }
  document.addEventListener('keydown', e => {
    if (e.key === '/' && !/INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName) && !document.querySelector('.modal-f,.cajon')) {
      e.preventDefault(); q.focus();
    }
  });
})();

/* pestañas de filtro: flechas para moverse entre ellas; Enter o Espacio abren */
(function () {
  'use strict';
  const tabs = [...document.querySelectorAll('.inds [role=tab]')];
  tabs.forEach((a, i) => a.addEventListener('keydown', e => {
    const d = e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0;
    if (d) { e.preventDefault(); tabs[(i + d + tabs.length) % tabs.length].focus(); }
    else if (e.key === ' ') { e.preventDefault(); a.click(); }
  }));
})();
