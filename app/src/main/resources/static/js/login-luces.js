/* SIGDAE · luces suaves tipo señal sobre el mapa de fondo del login.
   Puntos que pulsan y se desvanecen, de vez en cuando y en lugares distintos (sin pines). Mapa y puntos son estáticos
   (mapa-lima.svg y login-puntos.js): no se consulta Internet. Con prefers-reduced-motion las luces quedan fijas. */
(function () {
  'use strict';
  const NS = 'http://www.w3.org/2000/svg';
  const svg = document.getElementById('luces');
  const M = window.LOGIN_MAPA;
  if (!svg || !M || !M.puntos || !M.puntos.length) return;
  svg.setAttribute('viewBox', '0 0 ' + M.ancho + ' ' + M.alto);
  const quieto = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;

  // Un punto es utilizable si cae dentro de la ventana y no queda detrás de la tarjeta (se calcula con la transformación real
  // del SVG, que recorta el mapa con «slice»).
  function utilizable(p) {
    const m = svg.getScreenCTM();
    if (!m) return true;
    const x = m.a * p[0] + m.c * p[1] + m.e, y = m.b * p[0] + m.d * p[1] + m.f;
    if (x < 8 || y < 8 || x > innerWidth - 8 || y > innerHeight - 8) return false;
    const t = document.querySelector('.tarj'), r = t && t.getBoundingClientRect();
    return !(r && x > r.left - 24 && x < r.right + 24 && y > r.top - 24 && y < r.bottom + 24);
  }
  function luz(p, fija) {
    const g = document.createElementNS(NS, 'g');
    g.setAttribute('class', fija ? 'luz fija' : 'luz');
    const onda = document.createElementNS(NS, 'circle');
    onda.setAttribute('class', 'onda'); onda.setAttribute('cx', p[0]); onda.setAttribute('cy', p[1]); onda.setAttribute('r', 7);
    const pto = document.createElementNS(NS, 'circle');
    pto.setAttribute('class', 'pto'); pto.setAttribute('cx', p[0]); pto.setAttribute('cy', p[1]); pto.setAttribute('r', 2.6);
    g.appendChild(onda); g.appendChild(pto);
    svg.appendChild(g);
    return g;
  }

  if (quieto) {
    // Luces fijas: nueve puntos repartidos, sin movimiento.
    const ok = M.puntos.filter(utilizable), paso = Math.max(1, Math.floor(ok.length / 9));
    for (let i = 0; i < Math.min(9, ok.length); i++) luz(ok[(i * paso) % ok.length], true);
    return;
  }

  let ultimo = -1, vivas = 0, temporizador = null;
  function nueva() {
    temporizador = null;
    if (!document.hidden && vivas < 4) {
      let i, n = 0; do { i = Math.floor(Math.random() * M.puntos.length); n++; } while ((i === ultimo || !utilizable(M.puntos[i])) && n < 60);
      if (n < 60) { ultimo = i; vivas++;
      const g = luz(M.puntos[i], false);
      g.addEventListener('animationend', e => { if (e.target.classList.contains('pto')) { g.remove(); vivas--; } }); }
    }
    temporizador = setTimeout(nueva, 900 + Math.random() * 2400);
  }
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) { clearTimeout(temporizador); temporizador = null; }
    else if (temporizador === null) temporizador = setTimeout(nueva, 400);
  });
  temporizador = setTimeout(nueva, 500);
})();
