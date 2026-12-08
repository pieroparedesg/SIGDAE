/* SIGDAE · gráfica de registradas del Inicio (solo presentación). El servidor entrega las cantidades en data-valores;
   aquí se dibujan al tamaño real del recuadro, desde cero, con su escala y las fechas bajo el eje. Cada punto muestra
   su valor al pasar el cursor, al tocarlo o con el teclado (Tab y flechas). */
(function () {
  'use strict';
  const IZQ = 26, DER = 10, ARRIBA = 18, ABAJO = 4;

  /** Fecha de cada punto, según el día de hoy en Lima (semanas: el lunes de cada una). */
  function fechas(n, semanas, atras) {
    const hoy = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Lima' }).format(new Date());
    const fin = new Date(hoy + 'T00:00:00Z');
    if (semanas) fin.setUTCDate(fin.getUTCDate() - (fin.getUTCDay() + 6) % 7 - 7 * atras);   // atras: semanas ya cerradas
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
    const f = fechas(v.length, semanas, Number(svg.dataset.atras || 0)), pre = semanas ? 'Sem. ' : '';
    const rotulo = i => pre + f[i] + ' · ' + v[i] + (v[i] === 1 ? ' denuncia' : ' denuncias');
    const ejes = caja.querySelectorAll('.gs-eje span');
    [0, Math.floor((v.length - 1) / 2), v.length - 1].forEach((k, i) => { ejes[i].textContent = pre + f[k]; });
    svg.setAttribute('role', 'group');
    svg.setAttribute('aria-label', 'Denuncias registradas por ' + (semanas ? 'semana' : 'día') + '. Use las flechas para recorrer los puntos.');
    const max = Math.max(...v), tope = Math.max(1, max), u = v.length - 1;

    const tip = document.createElement('div');
    tip.className = 'gs-tip';
    tip.setAttribute('aria-hidden', 'true');   // el mismo texto ya está en la etiqueta del punto
    tip.hidden = true;
    caja.appendChild(tip);
    let activo = -1, enfocable = u, xs = [], ys = [];

    const puntos = () => svg.querySelectorAll('.gs-pt');
    function ocultar() {
      tip.hidden = true;
      activo = -1;
      puntos().forEach(g => g.classList.remove('on'));
    }
    function mostrar(i) {
      activo = i;
      puntos().forEach((g, k) => g.classList.toggle('on', k === i));
      tip.textContent = rotulo(i);
      tip.hidden = false;
      const w = tip.offsetWidth, h = tip.offsetHeight;
      const x = svg.getBoundingClientRect().left - caja.getBoundingClientRect().left + xs[i];
      const y = svg.getBoundingClientRect().top - caja.getBoundingClientRect().top + ys[i];
      tip.style.left = Math.max(0, Math.min(caja.clientWidth - w, x - w / 2)) + 'px';   // no se sale del panel
      tip.style.top = (y - h - 12 >= 0 ? y - h - 12 : y + 14) + 'px';
    }

    function dibujar() {
      const w = svg.clientWidth, h = svg.clientHeight;
      if (!w || !h) return;
      const conFoco = svg.contains(document.activeElement);
      const base = h - ABAJO;
      const x = i => +(IZQ + i * (w - IZQ - DER) / u).toFixed(1);
      const y = n => +(base - n / tope * (base - ARRIBA)).toFixed(1);
      xs = v.map((_, i) => x(i));
      ys = v.map(y);
      const pts = v.map((n, i) => x(i) + ',' + y(n)).join(' ');
      const guia = n => `<line class="gs-guia" x1="${IZQ - 6}" y1="${y(n)}" x2="${w}" y2="${y(n)}"/><text class="gs-y" x="0" y="${y(n) + 4}">${n}</text>`;
      svg.setAttribute('viewBox', `0 0 ${w} ${h}`);
      svg.innerHTML = (max > 0 ? guia(max) : '') + (max >= 4 ? guia(Math.round(max / 2)) : '')
        + `<line class="gs-base" x1="${IZQ - 6}" y1="${base}" x2="${w}" y2="${base}"/><text class="gs-y" x="0" y="${base + 4}">0</text>`
        + `<polygon class="gs-area" points="${x(0)},${base} ${pts} ${x(u)},${base}"/><polyline class="gs-linea" points="${pts}"/>`
        + `<text class="gs-v" text-anchor="end" x="${x(u) + 5}" y="${y(v[u]) - 10}">${v[u]}</text>`
        + v.map((n, i) => `<g class="gs-pt" data-i="${i}" role="img" tabindex="${i === enfocable ? 0 : -1}" aria-label="${rotulo(i)}">`
            + `<circle class="gs-diana" cx="${x(i)}" cy="${y(n)}" r="13"/><circle class="${i === u ? 'gs-ult' : 'gs-p'}" cx="${x(i)}" cy="${y(n)}" r="${i === u ? 5 : 3}"/></g>`).join('');
      if (conFoco) puntos()[enfocable].focus();
      else if (activo >= 0) mostrar(activo);
    }

    /* cursor y toque: vale cualquier lugar de la columna del punto, no solo el círculo */
    const cercano = e => {
      const r = svg.getBoundingClientRect();
      return Math.max(0, Math.min(u, Math.round((e.clientX - r.left - xs[0]) / ((xs[u] - xs[0]) / u))));
    };
    svg.addEventListener('pointermove', e => { if (xs.length) mostrar(cercano(e)); });
    svg.addEventListener('pointerdown', e => { if (xs.length) mostrar(cercano(e)); });
    svg.addEventListener('pointerleave', e => { if (e.pointerType !== 'touch' && !svg.contains(document.activeElement)) ocultar(); });
    document.addEventListener('pointerdown', e => { if (!svg.contains(e.target)) ocultar(); });

    /* teclado (los de foco van en la caja: Chromium vuelve enfocable un <svg> que los escucha) */
    caja.addEventListener('focusin', e => { const g = e.target.closest('.gs-pt'); if (g) { enfocable = +g.dataset.i; mostrar(enfocable); } });
    caja.addEventListener('focusout', e => { if (!svg.contains(e.relatedTarget)) ocultar(); });
    svg.addEventListener('keydown', e => {
      if (e.key === 'Escape') { ocultar(); return; }
      const destino = { ArrowLeft: enfocable - 1, ArrowRight: enfocable + 1, Home: 0, End: u }[e.key];
      if (destino === undefined) return;
      e.preventDefault();
      const todos = puntos();
      todos[enfocable].setAttribute('tabindex', '-1');
      enfocable = Math.max(0, Math.min(u, destino));
      todos[enfocable].setAttribute('tabindex', '0');
      todos[enfocable].focus();
    });

    dibujar();
    if (window.ResizeObserver) new ResizeObserver(dibujar).observe(svg);
  });
})();
