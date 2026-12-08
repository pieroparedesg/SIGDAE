/* SIGDAE · login: voltea la tarjeta para mostrar el equipo del proyecto y maneja su acordeón.
   La cara oculta queda inerte y fuera del orden de tabulación; Esc vuelve al ingreso. */
(function () {
  'use strict';
  const volteo = document.getElementById('volteo'), frente = document.getElementById('cara-login'),
    dorso = document.getElementById('cara-equipo'), abrir = document.getElementById('b-equipo'),
    volver = document.getElementById('b-volver'), titulo = document.getElementById('t-equipo');
  if (!volteo || !abrir || !dorso) return;

  function activar(cara, si) {
    cara.inert = !si;
    if (si) cara.removeAttribute('aria-hidden'); else cara.setAttribute('aria-hidden', 'true');
  }
  function girar(aEquipo) {
    activar(dorso, aEquipo);
    activar(frente, !aEquipo);
    frente.classList.remove('sacude');   // que la sacudida de un rechazo no se repita al volver
    volteo.classList.toggle('girada', aEquipo);
    // el foco va cuando la cara ya es visible (con movimiento reducido el cambio de visibilidad tarda un cuadro)
    requestAnimationFrame(() => (aEquipo ? titulo : abrir).focus({ preventScroll: true }));
  }
  abrir.addEventListener('click', () => girar(true));
  volver.addEventListener('click', () => girar(false));
  document.addEventListener('keydown', e => {
    if (e.key === 'Escape' && volteo.classList.contains('girada')) { e.preventDefault(); girar(false); }
  });

  // Acordeón: un panel abierto a la vez; flechas, Inicio y Fin recorren los encabezados
  const botones = [...dorso.querySelectorAll('.ac button')];
  const panel = b => document.getElementById(b.getAttribute('aria-controls'));
  botones.forEach((b, i) => {
    b.addEventListener('click', () => {
      const abrirlo = b.getAttribute('aria-expanded') !== 'true';
      botones.forEach(x => { const si = x === b && abrirlo; x.setAttribute('aria-expanded', si); panel(x).hidden = !si; });
      if (abrirlo) panel(b).scrollIntoView({ block: 'nearest' });
    });
    b.addEventListener('keydown', e => {
      const n = botones.length, k = { ArrowDown: (i + 1) % n, ArrowUp: (i + n - 1) % n, Home: 0, End: n - 1 }[e.key];
      if (k !== undefined) { e.preventDefault(); botones[k].focus(); }
    });
  });
})();
