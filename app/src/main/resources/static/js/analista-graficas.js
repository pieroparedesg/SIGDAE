/* SIGDAE · gráficas del analista en SVG propio. Cada <div class="an-graf" data-graf="tipo" data-g="json"> se dibuja
   al ancho real de su caja (el texto queda en píxeles). Los cálculos llegan hechos del servidor (Estadistica, Analisis). */
(function () {
  'use strict';
  // el periodo se aplica al elegirlo
  document.querySelectorAll('form[data-auto] select').forEach(s => s.addEventListener('change', () => s.form.submit()));

  const NS = 'http://www.w3.org/2000/svg';
  const TINTA = '#1F2937', SUAVE = '#4B5563', REJA = '#D1D5DB', VERDE = '#005643', ROJO = '#B4232A', AZUL = '#1D4E89';
  const MARCAS = ['circulo', 'cuadro', 'triangulo', 'rombo', 'cruz'], TRAZOS = ['', '9 4', '3 3', '12 3 3 3', '6 6'];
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
      else {
        el(s, 'line', { x1: 0, x2: 28, y1: 6, y2: 6, stroke: it.color, 'stroke-width': 2.5, 'stroke-dasharray': it.trazo || '' });
        if (it.marca) marca(s, it.marca, 14, 6, it.color);
      }
      li.appendChild(document.createTextNode(it.texto));
      ul.appendChild(li);
    });
    caja.appendChild(ul);
  }
  /** Los mismos datos en tabla, para lectores de pantalla y para copiar el valor exacto. */
  function tabla(caja, cabecera, filas) {
    const d = document.createElement('details'), s = document.createElement('summary'), t = document.createElement('table'), env = document.createElement('div');
    d.className = 'an-datos';
    s.textContent = 'Ver los datos en tabla';
    env.className = 'tw';
    t.className = 'an-tabla';
    [cabecera].concat(filas).forEach((f, i) => {
      const tr = t.insertRow();
      f.forEach((c, j) => {
        const celda = document.createElement(i === 0 ? 'th' : 'td');
        celda.textContent = c === null ? '—' : typeof c === 'number' ? fmt(c, Number.isInteger(c) ? 0 : 1) : c;
        if (j) celda.className = 'num';
        tr.appendChild(celda);
      });
    });
    env.appendChild(t);
    d.append(s, env);
    caja.appendChild(d);
  }

  /* ---------- tendencia: serie, media móvil, recta, banda de proyección y fin de la carga ---------- */
  function tendencia(caja, d, W) {
    const n = d.tramos.length, nx = Math.max(n, d.recta ? d.hastaRecta + 1 + d.proyeccion.length : n);
    const m = { i: 56, d: 16, s: 22 }; m.w = W - m.i - m.d; m.h = 250;
    const ticks = marcas(Math.max(...d.tramos.map(t => t.total), ...d.proyeccion.map(p => p.alto)));
    const max = ticks[ticks.length - 1], paso = m.w / nx;
    const x = i => m.i + paso * (i + .5), y = v => m.s + m.h - v / max * m.h;
    const svg = lienzo(caja, W, m.s + m.h + 46, d.titulo + '. Denuncias por ' + d.unidad + '.');

    let corte = -1;
    if (d.finCarga) corte = d.tramos.findIndex(t => t.inicio <= d.finCarga && d.finCarga <= t.fin);
    if (corte >= 0) el(svg, 'rect', { x: x(corte), y: m.s, width: m.i + m.w - x(corte), height: m.h, fill: '#6B7280', 'fill-opacity': .09 });
    ejeY(svg, m, ticks, y, 'Denuncias por ' + d.unidad);

    const etiquetas = d.tramos.map(t => t.etiqueta).concat(d.recta ? d.proyeccion.slice(Math.max(0, n - d.hastaRecta - 1)).map(p => p.etiqueta) : []);
    ejeX(svg, m, etiquetas, x, d.unidad === 'mes' ? 'Mes' : 'Semana (lunes de inicio)');

    if (d.recta) {
      const h = d.hastaRecta, alturaRecta = i => d.recta.intercepto + d.recta.pendiente * (i - d.desdeRecta);
      const px = [x(h)].concat(d.proyeccion.map((p, k) => x(h + 1 + k)));
      const inicio = Math.max(0, alturaRecta(h));
      const arriba = [inicio].concat(d.proyeccion.map(p => p.alto)), abajo = [inicio].concat(d.proyeccion.map(p => p.bajo));
      el(svg, 'polygon', { fill: ROJO, 'fill-opacity': .16, stroke: ROJO, 'stroke-width': 1, 'stroke-dasharray': '2 3',
        points: px.map((v, k) => v + ',' + y(arriba[k])).concat(px.map((v, k) => v + ',' + y(abajo[k])).reverse()).join(' ') });
      el(svg, 'line', { x1: x(d.desdeRecta), y1: y(Math.max(0, alturaRecta(d.desdeRecta))), x2: x(h), y2: y(inicio), stroke: ROJO, 'stroke-width': 2, 'stroke-dasharray': '8 4' });
      el(svg, 'polyline', { fill: 'none', stroke: ROJO, 'stroke-width': 2, 'stroke-dasharray': '2 4',
        points: [x(h) + ',' + y(inicio)].concat(d.proyeccion.map((p, k) => x(h + 1 + k) + ',' + y(p.valor))).join(' ') });
    }

    // serie observada: línea continua solo entre tramos completos; los incompletos son puntos huecos
    d.tramos.forEach((t, i) => {
      if (i && t.completo && d.tramos[i - 1].completo) el(svg, 'line', { x1: x(i - 1), y1: y(d.tramos[i - 1].total), x2: x(i), y2: y(t.total), stroke: VERDE, 'stroke-width': 2 });
    });
    const movil = d.mediaMovil.map((v, i) => v === null ? null : x(i) + ',' + y(v)).filter(v => v);
    if (movil.length > 1) el(svg, 'polyline', { fill: 'none', stroke: AZUL, 'stroke-width': 2.5, points: movil.join(' ') });
    d.tramos.forEach((t, i) => el(svg, 'circle', { cx: x(i), cy: y(t.total), r: n > 70 ? 2.5 : 3.5,
      fill: t.completo ? VERDE : '#fff', stroke: VERDE, 'stroke-width': 1.5 }));

    if (corte >= 0) {
      el(svg, 'line', { x1: x(corte), x2: x(corte), y1: m.s - 8, y2: m.s + m.h, stroke: TINTA, 'stroke-width': 1.5, 'stroke-dasharray': '4 3' });
      const derecha = x(corte) < m.i + m.w - 210;
      texto(svg, x(corte) + (derecha ? 6 : -6), m.s - 8, 'Fin de la carga de datos: ' + dia(d.finCarga), { fill: TINTA, 'font-weight': 600, 'text-anchor': derecha ? 'start' : 'end' });
    }

    const guia = el(svg, 'line', { y1: m.s, y2: m.s + m.h, stroke: SUAVE, visibility: 'hidden' });
    const total = d.tramos.reduce((a, t) => a + t.total, 0);
    for (let i = 0; i < nx; i++) {
      const zona = el(svg, 'rect', { x: m.i + paso * i, y: m.s, width: paso, height: m.h, fill: 'transparent' });
      const t = d.tramos[i], k = d.recta ? i - d.hastaRecta - 1 : -1, p = k >= 0 ? d.proyeccion[k] : null;
      const lineas = [(d.unidad === 'mes' ? 'Mes ' : 'Semana del ') + (t ? (d.unidad === 'mes' ? t.etiqueta : dia(t.inicio)) : p ? p.etiqueta : '')];
      if (t) lineas.push(fmt(t.total) + ' denuncias (' + fmt(total ? t.total * 100 / total : 0, 1) + ' % del periodo)' + (t.completo ? '' : ' · datos incompletos'));
      if (d.mediaMovil[i] !== null && d.mediaMovil[i] !== undefined) lineas.push('Media móvil: ' + fmt(d.mediaMovil[i], 1));
      if (p) lineas.push('Proyección: ' + fmt(p.valor) + ' (entre ' + fmt(p.bajo) + ' y ' + fmt(p.alto) + ')');
      zona.addEventListener('pointerenter', () => { guia.setAttribute('x1', x(i)); guia.setAttribute('x2', x(i)); guia.setAttribute('visibility', 'visible'); });
      zona.addEventListener('pointerleave', () => guia.setAttribute('visibility', 'hidden'));
      conGlobo(zona, lineas);
    }

    const items = [{ texto: 'Denuncias (punto hueco: tramo incompleto)', color: VERDE, marca: 'circulo' },
      { texto: 'Media móvil de ' + d.ventana + (d.unidad === 'mes' ? ' meses' : ' semanas'), color: AZUL }];
    if (d.recta) items.push({ texto: 'Regresión lineal', color: ROJO, trazo: '8 4' },
      { texto: 'Proyección: tendencia estadística, no pronóstico oficial', color: ROJO, tipo: 'banda' });
    leyenda(caja, items);
    tabla(caja, [d.unidad === 'mes' ? 'Mes' : 'Semana del', 'Denuncias', 'Media móvil'],
      d.tramos.map((t, i) => [d.unidad === 'mes' ? t.etiqueta : dia(t.inicio), t.total, d.mediaMovil[i]]));
  }

  /* ---------- Pareto: barras ordenadas y porcentaje acumulado ---------- */
  function pareto(caja, d, W) {
    const n = d.valores.length, m = { i: 56, d: 60, s: 24 }; m.w = W - m.i - m.d; m.h = 240;
    const total = d.valores.reduce((a, v) => a + v, 0), ticks = marcas(d.valores[0]), max = ticks[ticks.length - 1];
    const paso = m.w / n, y = v => m.s + m.h - v / max * m.h, yp = p => m.s + m.h - p / 100 * m.h;
    const svg = lienzo(caja, W, m.s + m.h + 34, d.mitad + ' de ' + n + ' sectores concentran el 50 % de las denuncias.');
    ejeY(svg, m, ticks, y, 'Denuncias por sector');
    [0, 25, 50, 75, 100].forEach(p => texto(svg, m.i + m.w + 8, yp(p) + 4, p + ' %'));
    texto(svg, W - 8, m.s + m.h / 2, '% acumulado', { 'text-anchor': 'middle', transform: 'rotate(90 ' + (W - 8) + ' ' + (m.s + m.h / 2) + ')' });
    texto(svg, m.i + m.w / 2, m.s + m.h + 24, n + ' sectores, de más a menos denuncias', { 'text-anchor': 'middle' });
    let suma = 0;
    const linea = [], acumulado = [];
    d.valores.forEach((v, i) => {
      el(svg, 'rect', { x: m.i + paso * i, y: y(v), width: Math.max(1, paso - (paso > 4 ? 1 : 0)), height: m.s + m.h - y(v), fill: i < d.mitad ? VERDE : '#6B7280' });
      suma += v;
      acumulado.push(total ? suma * 100 / total : 0);
      linea.push((m.i + paso * (i + .5)) + ',' + yp(acumulado[i]));
    });
    el(svg, 'line', { x1: m.i, x2: m.i + m.w, y1: yp(50), y2: yp(50), stroke: TINTA, 'stroke-dasharray': '4 3' });
    el(svg, 'polyline', { fill: 'none', stroke: ROJO, 'stroke-width': 2.5, points: linea.join(' ') });
    const xm = m.i + paso * d.mitad;
    el(svg, 'line', { x1: xm, x2: xm, y1: m.s - 6, y2: m.s + m.h, stroke: TINTA, 'stroke-width': 1.5, 'stroke-dasharray': '4 3' });
    texto(svg, xm + 6, m.s - 8, d.mitad + ' sectores concentran el 50 %', { fill: TINTA, 'font-weight': 600 });
    const zona = el(svg, 'rect', { x: m.i, y: m.s, width: m.w, height: m.h, fill: 'transparent' });
    conGlobo(zona, ev => {
      const i = Math.max(0, Math.min(n - 1, Math.floor((ev.clientX - svg.getBoundingClientRect().left - m.i) / paso)));
      return [d.nombres[i] + ' · puesto ' + (i + 1), fmt(d.valores[i]) + ' denuncias (' + fmt(total ? d.valores[i] * 100 / total : 0, 2) + ' %)', 'Acumulado: ' + fmt(acumulado[i], 1) + ' %'];
    });
    leyenda(caja, [{ texto: 'Sectores que suman el 50 %', color: VERDE, tipo: 'caja' }, { texto: 'Resto de sectores', color: '#6B7280', tipo: 'caja' }, { texto: 'Porcentaje acumulado', color: ROJO }]);
  }

  /* ---------- histograma de denuncias por sector, con media y ±2σ ---------- */
  function histograma(caja, d, W) {
    const n = d.barras.length, m = { i: 56, d: 16, s: 30 }; m.w = W - m.i - m.d; m.h = 220;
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
      el(svg, 'line', { x1: px, x2: px, y1: m.s - 6, y2: m.s + m.h, stroke: TINTA, 'stroke-width': i ? 1 : 2, 'stroke-dasharray': i ? '3 3' : '6 3' });
      texto(svg, px, m.s - 10, t, { 'text-anchor': 'middle', fill: TINTA, 'font-weight': 600 });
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
    tabla(caja, ['Estado'].concat(d.series.map(s => s.texto)), d.filas.map(f => [f.estado].concat(f.valores)));
  }

  /* ---------- evolución de cada modalidad: líneas con marcador y trazo propios ---------- */
  function lineas(caja, d, W) {
    const hay = d.etiquetas.map((e, i) => d.series.some(s => s.valores[i] !== null));
    const a = hay.indexOf(true), b = hay.lastIndexOf(true) + 1;
    if (a < 0) { caja.textContent = 'No hay tramos completos en este periodo.'; return; }
    const etiquetas = d.etiquetas.slice(a, b), series = d.series.map(s => ({ texto: s.texto, color: s.color, v: s.valores.slice(a, b) }));
    const n = etiquetas.length, m = { i: 56, d: W > 900 ? 230 : 16, s: 10 }; m.w = W - m.i - m.d; m.h = 260;
    const ticks = marcas(Math.max(...series.flatMap(s => s.v.filter(v => v !== null)))), max = ticks[ticks.length - 1];
    const x = i => m.i + (n === 1 ? m.w / 2 : i * m.w / (n - 1)), y = v => m.s + m.h - v / max * m.h;
    const svg = lienzo(caja, W, m.s + m.h + 46, 'Denuncias de cada modalidad por ' + d.unidad + '.');
    ejeY(svg, m, ticks, y, 'Denuncias por ' + d.unidad);
    ejeX(svg, m, etiquetas, x, d.unidad === 'mes' ? 'Mes' : 'Semana (lunes de inicio)');
    const cada = Math.max(1, Math.ceil(n / 24));
    const finales = [];
    series.forEach((s, k) => {
      let camino = '', pluma = 'M';
      s.v.forEach((v, i) => { if (v === null) { pluma = 'M'; return; } camino += pluma + x(i) + ' ' + y(v); pluma = 'L'; });
      el(svg, 'path', { d: camino, fill: 'none', stroke: s.color, 'stroke-width': 2, 'stroke-dasharray': TRAZOS[k % 5] });
      s.v.forEach((v, i) => { if (v !== null && (i + k) % cada === 0) marca(svg, MARCAS[k % 5], x(i), y(v), s.color); });
      const u = s.v.map(v => v !== null).lastIndexOf(true);
      if (u >= 0) finales.push({ k, color: s.color, y: y(s.v[u]), t: s.texto + ' (' + fmt(s.v[u]) + ')' });
    });
    if (m.d > 100) {                                        // rótulo directo al final, sin que se encimen
      finales.sort((p, q) => p.y - q.y);
      finales.forEach((f, i) => { f.ly = Math.max(f.y, i ? finales[i - 1].ly + 16 : m.s + 6); });
      finales.forEach(f => { marca(svg, MARCAS[f.k % 5], m.i + m.w + 14, f.ly, f.color); texto(svg, m.i + m.w + 24, f.ly + 4, f.t, { fill: TINTA }); });
    }
    const guia = el(svg, 'line', { y1: m.s, y2: m.s + m.h, stroke: SUAVE, visibility: 'hidden' });
    const zona = el(svg, 'rect', { x: m.i, y: m.s, width: m.w, height: m.h, fill: 'transparent' });
    conGlobo(zona, ev => {
      const i = Math.max(0, Math.min(n - 1, Math.round((ev.clientX - svg.getBoundingClientRect().left - m.i) / (m.w / Math.max(1, n - 1)))));
      guia.setAttribute('x1', x(i)); guia.setAttribute('x2', x(i)); guia.setAttribute('visibility', 'visible');
      const suma = series.reduce((t, s) => t + (s.v[i] || 0), 0);
      return [etiquetas[i]].concat(series.map(s => s.texto + ': ' + (s.v[i] === null ? 'sin datos' : fmt(s.v[i]) + ' (' + fmt(suma ? s.v[i] * 100 / suma : 0, 1) + ' %)')));
    });
    zona.addEventListener('pointerleave', () => guia.setAttribute('visibility', 'hidden'));
    leyenda(caja, series.map((s, k) => ({ texto: s.texto, color: s.color, trazo: TRAZOS[k % 5], marca: MARCAS[k % 5] })));
    tabla(caja, [d.unidad === 'mes' ? 'Mes' : 'Semana'].concat(series.map(s => s.texto)), etiquetas.map((e, i) => [e].concat(series.map(s => s.v[i]))));
  }

  const TIPOS = { tendencia, pareto, histograma, apiladas, lineas };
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
