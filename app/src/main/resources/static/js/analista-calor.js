/* SIGDAE · escala de calor del analista (mapa y mini mapa). Secuencial amarillo → granate (YlOrRd, legible con
   daltonismo porque también cambia la luminosidad). Las clases (cuantiles) las calcula el servidor: Estadistica.clases. */
(function () {
  'use strict';
  const PALETA = ['#FFF7A8', '#FED976', '#FEB24C', '#FD8D3C', '#FC4E2A', '#D7191C', '#800026'];
  const SIN = '#C9CDD2';
  const fmt = n => Number(n).toLocaleString('es-PE');
  /** Reparte la paleta entre las k clases: la primera siempre clara y la última siempre granate. */
  const tonos = k => k === 1 ? [PALETA[3]] : Array.from({ length: k }, (_, i) => PALETA[Math.round(i * (PALETA.length - 1) / (k - 1))]);

  function color(v, clases) {
    if (!v || !clases || !clases.length) return SIN;
    const t = tonos(clases.length);
    const i = clases.findIndex(c => v <= c.max);
    return t[i < 0 ? t.length - 1 : i];
  }

  /** Leyenda con el rango real de cada clase y cuántos sectores caen en ella. */
  function leyenda(clases, sinDenuncias) {
    const t = tonos((clases || []).length || 1);
    const fila = (c, texto, n) => '<tr><td><i style="background:' + c + '"></i></td><td>' + texto + '</td><td>' + fmt(n) + '</td></tr>';
    return '<table class="ley-calor"><caption>Denuncias por sector</caption><thead><tr><th></th><th>Rango</th><th>Sectores</th></tr></thead><tbody>' +
      (clases || []).map((c, i) => fila(t[i], c.min === c.max ? fmt(c.min) : fmt(c.min) + ' – ' + fmt(c.max), c.sectores)).join('') +
      (sinDenuncias || !(clases || []).length ? fila(SIN, 'Sin denuncias', sinDenuncias) : '') + '</tbody></table>';
  }

  window.SIGDAE = Object.assign(window.SIGDAE || {}, { calor: { color, leyenda } });
})();
