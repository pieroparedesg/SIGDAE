/* SIGDAE · gráfica de registradas del Inicio (solo presentación). El servidor entrega la serie en data-puntos, en un
   recuadro de 96 x 34; aquí se dibuja al ancho real para que los marcadores no se deformen ni se corten. */
(function () {
  'use strict';
  const ALTO = 90, MARGEN = 8;   // el marcador final mide 6 px con su borde: cabe dentro del margen

  /** Primera y última fecha de la serie, según el día de hoy en Lima (semanas: el lunes de cada una). */
  function fechas(n, semanas) {
    const hoy = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Lima' }).format(new Date());
    const fin = new Date(hoy + 'T00:00:00Z');
    if (semanas) fin.setUTCDate(fin.getUTCDate() - (fin.getUTCDay() + 6) % 7);
    const ini = new Date(fin);
    ini.setUTCDate(ini.getUTCDate() - (n - 1) * (semanas ? 7 : 1));
    const f = d => (semanas ? 'Sem. ' : '') + d.toLocaleDateString('es-PE', { day: 'numeric', month: 'short', timeZone: 'UTC' });
    return [f(ini), f(fin)];
  }

  document.querySelectorAll('.gs').forEach(caja => {
    const svg = caja.querySelector('svg');
    const pts = (svg.dataset.puntos || '').split(' ').map(p => p.split(',').map(Number));
    if (pts.length < 2) return;
    const ejes = caja.querySelectorAll('.gs-eje span');
    fechas(pts.length, svg.dataset.unidad === 'semana').forEach((t, i) => { ejes[i].textContent = t; });
    function dibujar() {
      const w = svg.clientWidth;
      if (!w) return;
      const xy = pts.map(([x, y]) => [MARGEN + x / 96 * (w - 2 * MARGEN), y / 34 * ALTO].map(v => +v.toFixed(1)));
      const linea = xy.map(p => p.join(',')).join(' '), ult = xy[xy.length - 1], base = ALTO - 1;
      svg.setAttribute('viewBox', `0 0 ${w} ${ALTO}`);
      svg.innerHTML = `<line class="gs-base" x1="0" y1="${base}" x2="${w}" y2="${base}"/>`
        + `<polygon class="gs-area" points="${xy[0][0]},${base} ${linea} ${ult[0]},${base}"/>`
        + `<polyline class="gs-linea" points="${linea}"/>`
        + xy.slice(0, -1).map(([x, y]) => `<circle class="gs-p" cx="${x}" cy="${y}" r="2.5"/>`).join('')
        + `<circle class="gs-ult" cx="${ult[0]}" cy="${ult[1]}" r="5"/>`;
    }
    dibujar();
    if (window.ResizeObserver) new ResizeObserver(dibujar).observe(svg);
  });
})();
