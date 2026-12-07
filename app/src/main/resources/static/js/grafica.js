/* SIGDAE · gráfica de registradas del Inicio (solo presentación). El servidor entrega las cantidades en data-valores;
   aquí se dibujan al tamaño real del recuadro, desde cero, con su escala y las fechas bajo el eje. */
(function () {
  'use strict';
  const IZQ = 26, DER = 10, ARRIBA = 18, ABAJO = 4;

  /** Fecha de cada punto, según el día de hoy en Lima (semanas: el lunes de cada una). */
  function fechas(n, semanas) {
    const hoy = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Lima' }).format(new Date());
    const fin = new Date(hoy + 'T00:00:00Z');
    if (semanas) fin.setUTCDate(fin.getUTCDate() - (fin.getUTCDay() + 6) % 7);
    return Array.from({ length: n }, (_, i) => {
      const d = new Date(fin);
      d.setUTCDate(d.getUTCDate() - (n - 1 - i) * (semanas ? 7 : 1));
      return d.toLocaleDateString('es-PE', { day: 'numeric', month: 'short', timeZone: 'UTC' });
    });
  }

  document.querySelectorAll('.gs').forEach(caja => {
    const svg = caja.querySelector('svg');
    const v = (svg.dataset.valores || '').split(',').map(Number);
    if (v.length < 2) return;
    const semanas = svg.dataset.unidad === 'semana';
    const f = fechas(v.length, semanas), pre = semanas ? 'Sem. ' : '';
    const ejes = caja.querySelectorAll('.gs-eje span');
    [0, Math.floor((v.length - 1) / 2), v.length - 1].forEach((k, i) => { ejes[i].textContent = pre + f[k]; });
    svg.setAttribute('aria-label', 'Denuncias registradas por ' + (semanas ? 'semana' : 'día') + ': '
      + v.map((n, i) => f[i] + ', ' + n).join('; '));
    const max = Math.max(...v), tope = Math.max(1, max);

    function dibujar() {
      const w = svg.clientWidth, h = svg.clientHeight;
      if (!w || !h) return;
      const base = h - ABAJO;
      const x = i => +(IZQ + i * (w - IZQ - DER) / (v.length - 1)).toFixed(1);
      const y = n => +(base - n / tope * (base - ARRIBA)).toFixed(1);
      const pts = v.map((n, i) => x(i) + ',' + y(n)).join(' ');
      const guia = n => `<line class="gs-guia" x1="${IZQ - 6}" y1="${y(n)}" x2="${w}" y2="${y(n)}"/><text class="gs-y" x="0" y="${y(n) + 4}">${n}</text>`;
      const u = v.length - 1;
      svg.setAttribute('viewBox', `0 0 ${w} ${h}`);
      svg.innerHTML = (max > 0 ? guia(max) : '') + (max >= 4 ? guia(Math.round(max / 2)) : '')
        + `<line class="gs-base" x1="${IZQ - 6}" y1="${base}" x2="${w}" y2="${base}"/><text class="gs-y" x="0" y="${base + 4}">0</text>`
        + `<polygon class="gs-area" points="${x(0)},${base} ${pts} ${x(u)},${base}"/><polyline class="gs-linea" points="${pts}"/>`
        + v.map((n, i) => `<circle class="${i === u ? 'gs-ult' : 'gs-p'}" cx="${x(i)}" cy="${y(n)}" r="${i === u ? 5 : 3}"><title>${pre}${f[i]}: ${n}</title></circle>`).join('')
        + `<text class="gs-v" text-anchor="end" x="${x(u) + 5}" y="${y(v[u]) - 10}">${v[u]}</text>`;
    }
    dibujar();
    if (window.ResizeObserver) new ResizeObserver(dibujar).observe(svg);
  });
})();
