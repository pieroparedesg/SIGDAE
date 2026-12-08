/* SIGDAE · alertas decorativas sobre el mapa del login. Cada 2 a 3.5 s un pulso en un punto en tierra (los puntos
   los calcula herramientas/generar_mapa_login.py), fuera de la tarjeta y del título; nunca más de dos a la vez y
   cada pulso se quita del DOM al terminar. Sin librerías ni Internet. No corre con prefers-reduced-motion, con la
   pestaña oculta ni durante la pantalla de espera. */
(function () {
  'use strict';
  const M = window.LOGIN_MAPA, capa = document.getElementById('alertas'), mapa = document.querySelector('.lg-mapa');
  if (!M || !capa || !mapa) return;
  const DURA = 2600, AIRE = 32, LEJOS = 120;
  const quieto = window.matchMedia('(prefers-reduced-motion: reduce)');
  let reloj = null, ultimo = null, enEspera = false;

  // zonas que no se tocan: la tarjeta, las líneas de texto de la cabecera y la fila de rasgos
  function vedadas() {
    const cajas = [document.querySelector('.tarj').getBoundingClientRect()];
    document.querySelectorAll('.lg-marca p span, .lg-marca h1, .lg-pie span, .lg-rasgos li').forEach(el => {
      const r = document.createRange();
      r.selectNodeContents(el);
      cajas.push(...r.getClientRects());
    });
    return cajas.filter(c => c.width);
  }

  function candidatos() {
    const r = mapa.getBoundingClientRect();
    if (!r.width || !r.height) return [];
    const e = Math.min(r.width / M.ancho, r.height / M.alto);
    const [px, py] = getComputedStyle(mapa).objectPosition.split(' ').map(v => parseFloat(v) / 100);
    const x0 = r.left + (r.width - M.ancho * e) * px, y0 = r.top + (r.height - M.alto * e) * py;
    const cajas = vedadas(), tarjeta = cajas[0];
    const hastaX = window.innerWidth >= 900 ? tarjeta.left - AIRE : window.innerWidth - 8;   // en ancho, solo a la izquierda
    return M.puntos.map(([x, y]) => [x0 + x * e, y0 + y * e]).filter(([x, y]) =>
      x > 8 && x < hastaX && y > 8 && y < window.innerHeight - 8 &&
      !cajas.some(c => x > c.left - AIRE && x < c.right + AIRE && y > c.top - AIRE && y < c.bottom + AIRE));
  }

  function pulso() {
    if (capa.childElementCount >= 2) return;
    let libres = candidatos();
    if (ultimo) libres = libres.filter(([x, y]) => Math.hypot(x - ultimo[0], y - ultimo[1]) > LEJOS);   // otra zona
    if (!libres.length) { ultimo = null; return; }
    ultimo = libres[Math.floor(Math.random() * libres.length)];
    const a = document.createElement('span');
    a.className = 'alerta';
    a.style.left = ultimo[0] + 'px';
    a.style.top = ultimo[1] + 'px';
    a.innerHTML = '<i class="onda"></i><i class="onda"></i><i class="pto"></i>';
    capa.appendChild(a);
    setTimeout(() => a.remove(), DURA);
  }

  function parar() { clearTimeout(reloj); reloj = null; capa.textContent = ''; }
  function seguir(en) {
    if (reloj !== null || document.hidden || quieto.matches || enEspera) return;
    reloj = setTimeout(() => { reloj = null; pulso(); seguir(2000 + Math.random() * 1500); }, en);
  }
  function revisar() { parar(); seguir(700); }

  document.addEventListener('visibilitychange', revisar);
  document.addEventListener('sigdae:espera', e => { enEspera = e.detail; revisar(); });
  quieto.addEventListener('change', revisar);
  window.addEventListener('resize', revisar);
  seguir(700);
})();
