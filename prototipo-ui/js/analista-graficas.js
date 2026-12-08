/* SIGDAE · gráficas del analista en SVG propio. Cada <div class="an-graf" data-graf="tipo" data-g="json"> se dibuja
   al ancho real de su caja (el texto queda en píxeles). Los cálculos llegan hechos del servidor (Estadistica, Analisis). */
(function () {
  'use strict';
  // el periodo se aplica al elegirlo
  document.querySelectorAll('form[data-auto] select').forEach(s => s.addEventListener('change', () => s.form.submit()));

  const NS = 'http://www.w3.org/2000/svg';
  const TINTA = '#1F2937', SUAVE = '#4B5563', REJA = '#D1D5DB', VERDE = '#005643', ROJO = '#B4232A', AZUL = '#1D4E89';
  const fmt = (n, d) => Number(n).toLocaleString('es-PE', { maximumFractionDigits: d || 0, minimumFractionDigits: d || 0 });
  const dia = iso => iso.split('-').reverse().join('/');

  function el(padre, tipo, attrs, texto) {
    const e = document.createElementNS(NS, tipo);
    for (const k in attrs) e.setAttribute(k, attrs[k]);
    if (texto !== undefined) e.textContent = texto;
    padre.appendChild(e);
    return e;
  }
  const texto = (p, x, y, t, a) => el(p, 'text', Object.assign({ x, y, fill: SUAVE, 'font-size': 12 }, a), t);

  /* ---------- tooltip común ---------- */
  const globo = document.createElement('div');
  globo.className = 'an-globo';
  globo.hidden = true;
  document.body.appendChild(globo);
  function mostrar(ev, lineas) {
    globo.textContent = '';
    lineas.forEach((l, i) => { const d = document.createElement(i ? 'span' : 'b'); d.textContent = l; globo.appendChild(d); });
    globo.hidden = false;
    const w = globo.offsetWidth, x = ev.clientX + 14;
    globo.style.left = (x + w > window.innerWidth - 8 ? ev.clientX - w - 14 : x) + 'px';
    globo.style.top = (ev.clientY + 14) + 'px';
  }
  const ocultar = () => { globo.hidden = true; };
  function conGlobo(nodo, lineas) {
    nodo.addEventListener('pointermove', ev => mostrar(ev, typeof lineas === 'function' ? lineas(ev) : lineas));
    nodo.addEventListener('pointerleave', ocultar);
  }

  /** Escala vertical con marcas «redondas» desde 0. */
  function marcas(max) {
    const bruto = (max || 1) / 5, base = Math.pow(10, Math.floor(Math.log10(bruto)));
    const paso = Math.max(1, [1, 2, 5, 10].map(m => m * base).find(m => m >= bruto));
    const r = [0];
    while (r[r.length - 1] < max) r.push(r[r.length - 1] + paso);
    return r;
  }
  function lienzo(caja, ancho, alto, rotulo) {
    return el(caja, 'svg', { width: ancho, height: alto, viewBox: '0 0 ' + ancho + ' ' + alto, role: 'img', 'aria-label': rotulo });
  }
  function ejeY(svg, m, ticks, y, titulo) {
    ticks.forEach(v => {
      el(svg, 'line', { x1: m.i, x2: m.i + m.w, y1: y(v), y2: y(v), stroke: v ? REJA : SUAVE });
      texto(svg, m.i - 8, y(v) + 4, fmt(v), { 'text-anchor': 'end' });
    });
    texto(svg, 14, m.s + m.h / 2, titulo, { 'text-anchor': 'middle', transform: 'rotate(-90 14 ' + (m.s + m.h / 2) + ')' });
  }
  /** Etiquetas del eje X sin que se pisen. */
  function ejeX(svg, m, etiquetas, x, titulo) {
    const paso = Math.max(1, Math.ceil(etiquetas.length / Math.floor(m.w / 62)));
    etiquetas.forEach((t, i) => { if (i % paso === 0) texto(svg, x(i), m.s + m.h + 18, t, { 'text-anchor': 'middle' }); });
    texto(svg, m.i + m.w / 2, m.s + m.h + 38, titulo, { 'text-anchor': 'middle' });
  }
  function marca(svg, tipo, x, y, color) {
    const a = { fill: color, stroke: '#fff', 'stroke-width': 1 };
    if (tipo === 'circulo') el(svg, 'circle', Object.assign({ cx: x, cy: y, r: 4 }, a));
    else if (tipo === 'cuadro') el(svg, 'rect', Object.assign({ x: x - 4, y: y - 4, width: 8, height: 8 }, a));
    else if (tipo === 'triangulo') el(svg, 'path', Object.assign({ d: 'M' + x + ' ' + (y - 5) + 'l5 9h-10z' }, a));
    else if (tipo === 'rombo') el(svg, 'path', Object.assign({ d: 'M' + x + ' ' + (y - 5.5) + 'l5.5 5.5-5.5 5.5-5.5-5.5z' }, a));
    else el(svg, 'path', { d: 'M' + (x - 4) + ' ' + (y - 4) + 'l8 8m0-8l-8 8', stroke: color, 'stroke-width': 2.5, fill: 'none' });
  }
  function leyenda(caja, items) {
    const ul = document.createElement('ul');
    ul.className = 'an-ley';
    items.forEach(it => {
      const li = document.createElement('li'), s = lienzo(li, 28, 12, '');
      s.setAttribute('aria-hidden', 'true');
      if (it.tipo === 'banda') el(s, 'rect', { x: 1, y: 1, width: 26, height: 10, fill: it.color, 'fill-opacity': .22, stroke: it.color });
      else if (it.tipo === 'caja') el(s, 'rect', { x: 8, y: 0, width: 12, height: 12, fill: it.color });
      else el(s, 'line', { x1: 0, x2: 28, y1: 6, y2: 6, stroke: it.color, 'stroke-width': 2.5, 'stroke-dasharray': it.trazo || '' });
      li.appendChild(document.createTextNode(it.texto));
      ul.appendChild(li);
    });
    caja.appendChild(ul);
  }

  /** Eje ajustado al rango de los datos, con 8 % de margen: no empieza en 0 y se marca con un corte.
      Con `promedio`, abarca como mínimo su ±10 %, para que una variación diminuta no parezca grande. */
  function rango(valores, promedio) {
    const min = Math.min(...valores), max = Math.max(...valores), aire = (max - min) * .08 || 1;
    const lo = Math.max(0, Math.min(min - aire, promedio ? promedio * .9 : Infinity)), hi = Math.max(max + aire, promedio ? promedio * 1.1 : 0);
    const bruto = (hi - lo) / 5, base = Math.pow(10, Math.floor(Math.log10(bruto || 1)));
    const paso = Math.max(1, [1, 2, 5, 10].map(k => k * base).find(k => k >= bruto));
    const ticks = [];
    for (let v = Math.ceil(lo / paso) * paso; v <= hi; v += paso) ticks.push(v);
    return { lo, hi, ticks };
  }
  function ejeAjustado(svg, m, r, y) {
    r.ticks.forEach(v => {
      el(svg, 'line', { x1: m.i, x2: m.i + m.w, y1: y(v), y2: y(v), stroke: REJA });
      texto(svg, m.i - 10, y(v) + 4, fmt(v), { 'text-anchor': 'end' });
    });
    el(svg, 'line', { x1: m.i, x2: m.i + m.w, y1: m.s + m.h, y2: m.s + m.h, stroke: SUAVE });
    if (r.lo > 0) el(svg, 'path', { d: 'M' + (m.i - 6) + ' ' + (m.s + m.h - 3) + 'l12 -5m-12 11l12 -5', stroke: TINTA, 'stroke-width': 1.5, fill: 'none' });
  }

  /* ---------- tendencia: solo los tramos con carga de datos; proyección únicamente si hay alza o baja ---------- */
  function tendencia(caja, d, W) {
    const ini = d.recta ? d.desdeRecta : 0, fin = d.recta ? d.hastaRecta + 1 : d.tramos.length;
    const tramos = d.tramos.slice(ini, fin).filter(t => d.recta || t.total), movil = d.mediaMovil.slice(ini, fin);
    if (!tramos.length) { caja.textContent = 'No hay denuncias en este periodo.'; return; }
    const n = tramos.length, nx = n + d.proyeccion.length;
    const recta = i => d.recta.intercepto + d.recta.pendiente * i;
    const r = rango(tramos.map(t => t.total).concat(movil.filter(v => v !== null), d.recta ? [recta(0), recta(n - 1)] : [],
      d.proyeccion.flatMap(p => [p.bajo, p.alto])), d.promedio);
    const m = { i: 62, d: 16, s: 12 }; m.w = W - m.i - m.d; m.h = 260;
    const paso = m.w / nx, x = i => m.i + paso * (i + .5), y = v => m.s + m.h - (v - r.lo) / (r.hi - r.lo) * m.h;
    const svg = lienzo(caja, W, m.s + m.h + 46, d.titulo + '. Denuncias por ' + d.unidad + '.');
    ejeAjustado(svg, m, r, y);
    texto(svg, 14, m.s + m.h / 2, 'Denuncias por ' + d.unidad + (r.lo > 0 ? ' (el eje no empieza en 0)' : ''),
      { 'text-anchor': 'middle', transform: 'rotate(-90 14 ' + (m.s + m.h / 2) + ')' });
    ejeX(svg, m, tramos.map(t => t.etiqueta).concat(d.proyeccion.map(p => p.etiqueta)), x, d.unidad === 'mes' ? 'Mes' : 'Semana (lunes de inicio)');

    if (d.proyeccion.length) {
      const px = [x(n - 1)].concat(d.proyeccion.map((p, k) => x(n + k))), arranque = recta(n - 1);
      const arriba = [arranque].concat(d.proyeccion.map(p => p.alto)), abajo = [arranque].concat(d.proyeccion.map(p => p.bajo));
      el(svg, 'polygon', { fill: ROJO, 'fill-opacity': .16, stroke: ROJO, 'stroke-dasharray': '2 3',
        points: px.map((v, k) => v + ',' + y(arriba[k])).concat(px.map((v, k) => v + ',' + y(abajo[k])).reverse()).join(' ') });
      el(svg, 'polyline', { fill: 'none', stroke: ROJO, 'stroke-width': 2, 'stroke-dasharray': '2 4',
        points: [x(n - 1) + ',' + y(arranque)].concat(d.proyeccion.map((p, k) => x(n + k) + ',' + y(p.valor))).join(' ') });
    }
    el(svg, 'polyline', { fill: 'none', stroke: VERDE, 'stroke-width': 2, points: tramos.map((t, i) => x(i) + ',' + y(t.total)).join(' ') });
    tramos.forEach((t, i) => el(svg, 'circle', { cx: x(i), cy: y(t.total), r: n > 70 ? 2.5 : 3.5, fill: VERDE }));
    const puntos = movil.map((v, i) => v === null ? null : x(i) + ',' + y(v)).filter(v => v);
    if (puntos.length > 1) el(svg, 'polyline', { fill: 'none', stroke: AZUL, 'stroke-width': 2.5, points: puntos.join(' ') });
    if (d.recta) el(svg, 'line', { x1: x(0), y1: y(recta(0)), x2: x(n - 1), y2: y(recta(n - 1)), stroke: ROJO, 'stroke-width': 2, 'stroke-dasharray': '8 4' });

    const guia = el(svg, 'line', { y1: m.s, y2: m.s + m.h, stroke: SUAVE, visibility: 'hidden' });
    const total = tramos.reduce((a, t) => a + t.total, 0);
    for (let i = 0; i < nx; i++) {
      const zona = el(svg, 'rect', { x: m.i + paso * i, y: m.s, width: paso, height: m.h, fill: 'transparent' });
      const t = tramos[i], p = t ? null : d.proyeccion[i - n];
      const lineas = [(d.unidad === 'mes' ? 'Mes ' : 'Semana del ') + (t ? (d.unidad === 'mes' ? t.etiqueta : dia(t.inicio)) : p.etiqueta)];
      if (t) lineas.push(fmt(t.total) + ' denuncias (' + fmt(total ? t.total * 100 / total : 0, 1) + ' % de lo mostrado)');
      if (t && movil[i] !== null) lineas.push('Media móvil: ' + fmt(movil[i], 1));
      if (p) lineas.push('Proyección: ' + fmt(p.valor) + ' (entre ' + fmt(p.bajo) + ' y ' + fmt(p.alto) + ')');
      zona.addEventListener('pointerenter', () => { guia.setAttribute('x1', x(i)); guia.setAttribute('x2', x(i)); guia.setAttribute('visibility', 'visible'); });
      zona.addEventListener('pointerleave', () => guia.setAttribute('visibility', 'hidden'));
      conGlobo(zona, lineas);
    }
    const items = [{ texto: 'Denuncias', color: VERDE }, { texto: 'Media móvil de ' + d.ventana + (d.unidad === 'mes' ? ' meses' : ' semanas'), color: AZUL }];
    if (d.recta) items.push({ texto: 'Regresión lineal', color: ROJO, trazo: '8 4' });
    if (d.proyeccion.length) items.push({ texto: 'Proyección: tendencia estadística, no pronóstico oficial', color: ROJO, tipo: 'banda' });
    leyenda(caja, items);
  }

  /* ---------- top de sectores: barras desde 0, promedio por sector y variación ---------- */
  function top(caja, d, W) {
    const m = { i: 100, d: 190, s: 24 }, alto = 28, w = W - m.i - m.d, n = d.filas.length;
    const max = Math.max(d.media, ...d.filas.map(f => f.actual)), x = v => m.i + v / (max || 1) * (w - 40);
    const svg = lienzo(caja, W, m.s + n * alto + 4, 'Sectores con más denuncias y promedio por sector.');
    svg.setAttribute('role', 'group');
    d.filas.forEach((f, i) => {
      const y = m.s + i * alto;
      const a = el(svg, 'a', { href: '/analista?sector=' + f.id + '&periodo=' + d.periodo });
      texto(a, m.i - 10, y + 17, f.nombre, { 'text-anchor': 'end', fill: TINTA, 'font-weight': 600, 'text-decoration': 'underline' });
      const barra = el(svg, 'rect', { x: m.i, y: y + 4, width: Math.max(2, x(f.actual) - m.i), height: 18, rx: 2, fill: VERDE });
      texto(svg, x(f.actual) + 8, y + 17, fmt(f.actual), { fill: TINTA, 'font-weight': 700 });
      const dif = f.antes === null ? null : f.actual - f.antes;
      const cambio = dif === null ? 'sin periodo anterior' : (dif > 0 ? '▲ +' : dif < 0 ? '▼ ' : '= ') + fmt(dif)
        + (f.antes ? ' (' + (dif > 0 ? '+' : '') + fmt(dif * 100 / f.antes) + ' %)' : ' (antes 0)');
      texto(svg, W - 8, y + 17, cambio, { 'text-anchor': 'end', fill: dif > 0 ? '#9B1C1C' : dif < 0 ? '#05603A' : SUAVE, 'font-weight': 600 });
      conGlobo(barra, [f.nombre, fmt(f.actual) + ' denuncias en el periodo', fmt((f.actual - d.media) * 100 / d.media, 1) + ' % respecto del promedio',
        f.antes === null ? 'sin periodo anterior' : fmt(f.antes) + ' en el periodo anterior']);
    });
    el(svg, 'line', { x1: x(d.media), x2: x(d.media), y1: m.s - 4, y2: m.s + n * alto, stroke: '#D97706', 'stroke-width': 2.5, 'stroke-dasharray': '5 3' });
    texto(svg, x(d.media), m.s - 10, 'promedio por sector: ' + fmt(d.media, 1), { 'text-anchor': 'middle', fill: TINTA, 'font-weight': 600 });
    texto(svg, W - 8, m.s - 10, 'Contra el periodo anterior', { 'text-anchor': 'end' });
  }

  /* ---------- histograma de denuncias por sector, con media y ±2σ ---------- */
  function histograma(caja, d, W) {
    const n = d.barras.length, m = { i: 56, d: 16, s: 40 }; m.w = W - m.i - m.d; m.h = 220;
    const total = d.barras.reduce((a, b) => a + b.sectores, 0), ticks = marcas(Math.max(...d.barras.map(b => b.sectores))), max = ticks[ticks.length - 1];
    const min = d.barras[0].min, ancho = d.barras[0].max - min + 1, paso = m.w / n;
    const y = v => m.s + m.h - v / max * m.h, x = valor => m.i + (valor - min + .5) / ancho * paso;
    const svg = lienzo(caja, W, m.s + m.h + 46, 'Histograma de denuncias por sector. Promedio ' + fmt(d.media, 1) + '.');
    const trama = el(el(svg, 'defs', {}), 'pattern', { id: 'an-trama', width: 6, height: 6, patternUnits: 'userSpaceOnUse', patternTransform: 'rotate(45)' });
    el(trama, 'rect', { width: 6, height: 6, fill: ROJO });
    el(trama, 'rect', { width: 2, height: 6, fill: '#fff' });
    ejeY(svg, m, ticks, y, 'Sectores');
    const cada = Math.max(1, Math.ceil(n / Math.floor(m.w / 54)));
    d.barras.forEach((b, i) => {
      const fuera = b.max > d.media + 2 * d.desviacion || b.min < d.media - 2 * d.desviacion;
      const r = el(svg, 'rect', { x: m.i + paso * i + 1, y: b.sectores ? Math.min(y(b.sectores), m.s + m.h - 5) : m.s + m.h, width: Math.max(2, paso - 2), height: b.sectores ? Math.max(5, m.s + m.h - y(b.sectores)) : 0, fill: fuera ? 'url(#an-trama)' : VERDE });
      const rango = b.min === b.max ? fmt(b.min) : fmt(b.min) + '–' + fmt(b.max);
      if (i % cada === 0) texto(svg, m.i + paso * (i + .5), m.s + m.h + 18, rango, { 'text-anchor': 'middle' });
      if (b.sectores && paso >= 22) texto(svg, m.i + paso * (i + .5), Math.min(y(b.sectores), m.s + m.h - 5) - 5, fmt(b.sectores), { 'text-anchor': 'middle', fill: TINTA });
      conGlobo(r, [rango + ' denuncias', fmt(b.sectores) + ' sectores (' + fmt(b.sectores * 100 / total, 1) + ' %)']);
    });
    texto(svg, m.i + m.w / 2, m.s + m.h + 38, 'Denuncias por sector', { 'text-anchor': 'middle' });
    [[d.media, 'media ' + fmt(d.media, 1)], [d.media + 2 * d.desviacion, '+2σ'], [d.media - 2 * d.desviacion, '−2σ']].forEach(([v, t], i) => {
      const px = x(v);
      if (px < m.i || px > m.i + m.w) return;
      el(svg, 'line', { x1: px, x2: px, y1: m.s - 20, y2: m.s + m.h, stroke: TINTA, 'stroke-width': i ? 1 : 2, 'stroke-dasharray': i ? '3 3' : '6 3' });
      texto(svg, px, m.s - 26, t, { 'text-anchor': 'middle', fill: TINTA, 'font-weight': 600 });
    });
    leyenda(caja, [{ texto: 'Dentro de lo habitual', color: VERDE, tipo: 'caja' }, { texto: 'Atípico (más de 2σ), con rayas', color: ROJO, tipo: 'caja' }]);
  }

  /* ---------- barras apiladas: estado × modalidad ---------- */
  function apiladas(caja, d, W) {
    const m = { i: 168, d: 56 }, alto = 34, w = W - m.i - m.d;
    const sumas = d.filas.map(f => f.valores.reduce((a, v) => a + v, 0)), max = Math.max(1, ...sumas), todo = sumas.reduce((a, v) => a + v, 0);
    const svg = lienzo(caja, W, d.filas.length * alto + 26, 'Denuncias por estado y modalidad.');
    d.filas.forEach((f, i) => {
      const top = i * alto + 4;
      texto(svg, m.i - 8, top + 17, f.estado, { 'text-anchor': 'end', fill: TINTA });
      let px = m.i;
      f.valores.forEach((v, k) => {
        const a = v / max * w;
        if (!v) return;
        const r = el(svg, 'rect', { x: px, y: top, width: Math.max(1, a - 2), height: 24, fill: d.series[k].color });
        if (a > 42) texto(svg, px + a / 2 - 1, top + 16, fmt(v), { 'text-anchor': 'middle', fill: '#fff', 'pointer-events': 'none' });
        conGlobo(r, [f.estado + ' · ' + d.series[k].texto, fmt(v) + ' denuncias (' + fmt(v * 100 / sumas[i], 1) + ' % del estado, ' + fmt(v * 100 / todo, 1) + ' % del total)']);
        px += a;
      });
      texto(svg, px + 6, top + 17, fmt(sumas[i]), { fill: TINTA, 'font-weight': 600 });
    });
    texto(svg, m.i + w / 2, d.filas.length * alto + 20, 'Denuncias', { 'text-anchor': 'middle' });
    leyenda(caja, d.series.map((s, k) => ({ texto: (k + 1) + '. ' + s.texto, color: s.color, tipo: 'caja' })));
  }

  /* ---------- un mini gráfico por modalidad: mismo tiempo, eje propio y cursor enlazado ---------- */
  function multiples(caja, d) {
    if (!d.etiquetas.length) { caja.textContent = 'No hay tramos con datos en este periodo.'; return; }
    const rejilla = document.createElement('div');
    rejilla.className = 'an-mini';
    caja.appendChild(rejilla);
    const celdas = d.series.map(s => {
      const c = document.createElement('div'), dif = s.antes === null ? null : s.actual - s.antes;
      c.className = 'an-mini-c';
      c.style.borderTopColor = s.color;
      const h = document.createElement('h3'), v = document.createElement('p'), b = document.createElement('b'), q = document.createElement('span'), g = document.createElement('span');
      h.textContent = s.texto;
      h.style.color = s.color;
      b.textContent = fmt(s.actual);
      q.textContent = 'en el periodo';
      g.className = 'dif-s' + (dif > 0 ? ' sube' : dif < 0 ? ' baja' : '');
      g.textContent = dif === null ? 'sin periodo anterior' : (dif > 0 ? '▲ +' : dif < 0 ? '▼ ' : '= ') + fmt(dif) + (s.antes ? ' (' + (dif > 0 ? '+' : '') + fmt(dif * 100 / s.antes) + ' %)' : '');
      v.append(b, q, g);
      c.append(h, v);
      rejilla.appendChild(c);
      return c;
    });
    const n = d.etiquetas.length;
    const cursores = d.series.map((s, k) => {
      const W = celdas[k].clientWidth - 24, m = { i: 40, d: 12, s: 22 }; m.w = W - m.i - m.d; m.h = 110;
      const r = rango(s.valores.concat(s.recta ? [s.recta.intercepto, s.recta.intercepto + s.recta.pendiente * (n - 1)] : []),
        s.valores.reduce((a, v) => a + v, 0) / n);
      const x = i => m.i + (n === 1 ? m.w / 2 : i * m.w / (n - 1)), y = v => m.s + m.h - (v - r.lo) / (r.hi - r.lo) * m.h;
      const svg = lienzo(celdas[k], W, m.s + m.h + 24, s.texto + ': denuncias por ' + d.unidad + '. ' + (s.sentido || ''));
      ejeAjustado(svg, m, r, y);
      texto(svg, m.i, 12, s.sentido ? 'Tendencia: ' + s.sentido.toLowerCase() : '', { fill: TINTA });
      [0, n - 1].forEach((i, j) => texto(svg, x(i), m.s + m.h + 18, d.etiquetas[i], { 'text-anchor': j ? 'end' : 'start' }));
      el(svg, 'polyline', { fill: 'none', stroke: s.color, 'stroke-width': 2, points: s.valores.map((v, i) => x(i) + ',' + y(v)).join(' ') });
      if (s.recta) el(svg, 'line', { x1: x(0), y1: y(s.recta.intercepto), x2: x(n - 1), y2: y(s.recta.intercepto + s.recta.pendiente * (n - 1)), stroke: TINTA, 'stroke-width': 1.5, 'stroke-dasharray': '6 4' });
      const guia = el(svg, 'line', { y1: m.s, y2: m.s + m.h, stroke: SUAVE, visibility: 'hidden' });
      const punto = el(svg, 'circle', { r: 4.5, fill: s.color, stroke: '#fff', 'stroke-width': 2, visibility: 'hidden' });
      const valor = texto(svg, W - m.d, 12, '', { 'text-anchor': 'end', fill: TINTA, 'font-weight': 700 });
      const zona = el(svg, 'rect', { x: m.i, y: m.s, width: m.w, height: m.h, fill: 'transparent' });
      zona.addEventListener('pointermove', ev => {
        const i = Math.max(0, Math.min(n - 1, Math.round((ev.clientX - svg.getBoundingClientRect().left - m.i) / (m.w / Math.max(1, n - 1)))));
        cursores.forEach(f => f(i));
      });
      zona.addEventListener('pointerleave', () => cursores.forEach(f => f(null)));
      return i => {
        const ver = i === null ? 'hidden' : 'visible';
        guia.setAttribute('visibility', ver);
        punto.setAttribute('visibility', ver);
        valor.textContent = i === null ? '' : d.etiquetas[i] + ': ' + fmt(s.valores[i]);
        if (i === null) return;
        guia.setAttribute('x1', x(i)); guia.setAttribute('x2', x(i));
        punto.setAttribute('cx', x(i)); punto.setAttribute('cy', y(s.valores[i]));
      };
    });
    leyenda(caja, [{ texto: 'Denuncias por ' + d.unidad + ' (color de cada modalidad)', color: SUAVE }, { texto: 'Línea de tendencia', color: TINTA, trazo: '6 4' }]);
  }

  const TIPOS = { tendencia, top, histograma, apiladas, multiples };
  function dibujar() {
    ocultar();
    document.querySelectorAll('.an-graf[data-graf]').forEach(c => {
      const w = Math.floor(c.clientWidth);
      if (!w || c.dataset.ancho === String(w)) return;
      c.dataset.ancho = w;
      c.textContent = '';
      TIPOS[c.dataset.graf](c, JSON.parse(c.dataset.g), Math.max(520, w));
    });
  }
  let espera;
  window.addEventListener('resize', () => { clearTimeout(espera); espera = setTimeout(dibujar, 150); });
  dibujar();
})();
