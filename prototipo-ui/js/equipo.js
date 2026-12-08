/* SIGDAE · login: voltea la tarjeta para mostrar el equipo del proyecto y ajusta su altura a la cara visible.
   La cara oculta queda inerte y fuera del orden de tabulación; Esc vuelve al ingreso. */
(function () {
  'use strict';
  const volteo = document.getElementById('volteo'), frente = document.getElementById('cara-login'),
    dorso = document.getElementById('cara-equipo'), abrir = document.getElementById('b-equipo'),
    volver = document.getElementById('b-volver'), titulo = document.getElementById('t-equipo');
  if (!volteo || !abrir || !dorso) return;
  const interior = volteo.querySelector('.volteo-in');
  const quieto = window.matchMedia('(prefers-reduced-motion: reduce)');
  let fin = null;
  const columna = volteo.closest('.lg-col'), pagina = volteo.closest('.lg');

  // La columna se centra en vertical: mientras la cara «Equipo» (más alta) está abierta se fija su borde superior,
  // para que la tarjeta crezca hacia abajo y el botón no cambie de lugar
  function anclar(si) {
    columna.style.marginTop = columna.style.alignSelf = '';
    if (!si) return;
    const arriba = columna.offsetTop - parseFloat(getComputedStyle(pagina).paddingTop);
    columna.style.alignSelf = 'flex-start';
    columna.style.marginTop = Math.max(0, arriba) + 'px';
  }
  window.addEventListener('resize', () => { if (volteo.classList.contains('girada')) anclar(false); });

  function activar(cara, si) {
    cara.inert = !si;
    if (si) cara.removeAttribute('aria-hidden'); else cara.setAttribute('aria-hidden', 'true');
  }
  // altura que pide una cara por su contenido, sin importar la que tenga en este momento
  function natural(cara) {
    cara.style.height = 'auto';
    const alto = cara.offsetHeight;
    cara.style.height = '';
    return alto;
  }
  function girar(aEquipo) {
    clearTimeout(fin);
    if (aEquipo && !columna.style.alignSelf) anclar(true);
    const desde = interior.offsetHeight, hasta = natural(aEquipo ? dorso : frente);
    interior.style.height = desde + 'px';
    volteo.classList.add('cambia');
    activar(dorso, aEquipo);
    activar(frente, !aEquipo);
    frente.classList.remove('sacude');   // que la sacudida de un rechazo no se repita al volver
    void interior.offsetHeight;
    volteo.classList.toggle('girada', aEquipo);
    interior.style.height = hasta + 'px';
    fin = setTimeout(() => {
      volteo.classList.remove('cambia');
      interior.style.height = '';
      if (!aEquipo) { anclar(false); abrir.focus(); }
    }, quieto.matches ? 0 : 620);
    if (aEquipo) requestAnimationFrame(() => titulo.focus({ preventScroll: true }));
  }
  abrir.addEventListener('click', () => girar(true));
  volver.addEventListener('click', () => girar(false));
  document.addEventListener('keydown', e => {
    if (e.key === 'Escape' && volteo.classList.contains('girada')) { e.preventDefault(); girar(false); }
  });
})();
