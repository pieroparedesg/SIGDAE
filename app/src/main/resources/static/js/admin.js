/* SIGDAE · administrador de datos: búsqueda con «/», filtros al vuelo, paginación de catálogos, confirmación antes de
   cada escritura y supervisores según la comisaría elegida. */
(function () {
  'use strict';
  const $ = (s, r = document) => r.querySelector(s), $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const sinTildes = t => t.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
  const hayModal = () => !!$('.modal-f');

  // «/» enfoca la búsqueda
  const q = $('#q');
  document.addEventListener('keydown', e => {
    if (q && e.key === '/' && !/INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName) && !hayModal()) { e.preventDefault(); q.focus(); }
  });

  // filtros que consulta el servidor
  $$('form[data-vivo]').forEach(f => {
    let t = null;
    const enviar = () => { clearTimeout(t); f.requestSubmit(); };
    if (q && f.contains(q)) {
      q.addEventListener('input', () => { clearTimeout(t); t = setTimeout(() => { sessionStorage.setItem('ad-foco', location.pathname); enviar(); }, 450); });
      if (sessionStorage.getItem('ad-foco') === location.pathname) { sessionStorage.removeItem('ad-foco'); const n = q.value.length; q.focus({ preventScroll: true }); q.setSelectionRange(n, n); }
    }
    $$('select', f).forEach(s => s.addEventListener('change', enviar));
  });

  // catálogos: búsqueda y paginación en la página (el paquete devuelve la lista completa)
  $$('[data-lista]').forEach(caja => {
    const filas = $$('tbody tr', caja), tam = +caja.dataset.lista, pie = $('[data-pie]', caja), vacio = $('[data-vacio]', caja);
    if (!filas.length) return;
    let pagina = 1;
    const pintar = () => {
      const texto = sinTildes(q ? q.value.trim() : '');
      const ver = filas.filter(f => sinTildes(f.dataset.t).includes(texto));
      const paginas = Math.max(1, Math.ceil(ver.length / tam));
      pagina = Math.min(pagina, paginas);
      const desde = (pagina - 1) * tam, aqui = ver.slice(desde, desde + tam);
      filas.forEach(f => { f.hidden = !aqui.includes(f); });
      $('.tw', caja).hidden = !ver.length;
      vacio.hidden = !!ver.length;
      $('[data-cnt]', caja).textContent = ver.length + (ver.length === 1 ? ' registro' : ' registros');
      pie.hidden = paginas === 1;
      $('[data-rango]', caja).textContent = 'Mostrando ' + (desde + 1) + '–' + (desde + aqui.length) + ' de ' + ver.length;
      $('[data-num]', caja).textContent = 'Página ' + pagina + ' de ' + paginas;
      $('[data-ant]', caja).disabled = pagina === 1;
      $('[data-sig]', caja).disabled = pagina === paginas;
    };
    q && q.addEventListener('input', () => { pagina = 1; pintar(); });
    $('[data-ant]', caja).addEventListener('click', () => { pagina--; pintar(); });
    $('[data-sig]', caja).addEventListener('click', () => { pagina++; pintar(); });
    const limpiar = $('[data-limpiar]', caja);
    limpiar && limpiar.addEventListener('click', () => { q.value = ''; pagina = 1; pintar(); q.focus(); });
    pintar();
  });

  // confirmación antes de escribir
  const campos = f => $$('input:not([type=hidden]), select, textarea', f);
  const mostrado = c => c.tagName === 'SELECT' ? (c.value && c.selectedOptions[0] ? c.selectedOptions[0].textContent.trim() : '') : c.value.trim();
  const rotulo = c => { const l = $('label[for="' + c.id + '"]'); return l ? l.textContent.trim() : c.name; };
  const conErrorPrevio = !!$('.aviso.mal, .campo.mal');

  function abrir(form, filas, origen) {
    const baja = form.dataset.confirmar === 'baja';
    const capa = document.createElement('div');
    capa.className = 'modal-f';
    capa.innerHTML = '<div class="modal' + (baja ? ' ad-peligro' : '') + '" role="dialog" aria-modal="true" aria-labelledby="ad-mt" aria-describedby="ad-md">'
      + '<div class="modal-h"><h2 id="ad-mt"></h2><p id="ad-md"></p></div><div class="modal-b"></div>'
      + '<div class="modal-p"><button type="button" class="btn btn-s" data-no>Cancelar</button><button type="button" class="btn ' + (baja ? 'ad-rojo' : 'btn-p') + '" data-si></button></div></div>';
    $('h2', capa).textContent = form.dataset.titulo;
    $('p', capa).textContent = form.dataset.texto || '';
    $('[data-si]', capa).textContent = form.dataset.boton;
    const cuerpo = $('.modal-b', capa);
    if (filas.length) {
      const ul = document.createElement('ul');
      ul.className = 'ad-cambios';
      filas.forEach(([nombre, antes, ahora]) => {
        const li = document.createElement('li'), s = document.createElement('span'), v = document.createElement('div');
        s.textContent = nombre;
        if (antes !== null) { const x = document.createElement('s'); x.textContent = antes || '(vacío)'; v.append(x, '→ '); }
        const b = document.createElement('b'); b.textContent = ahora || '(vacío)'; v.append(b);
        li.append(s, v); ul.append(li);
      });
      cuerpo.append(ul);
    } else { cuerpo.remove(); }
    const cerrar = () => { capa.remove(); document.body.classList.remove('capa-abierta'); document.removeEventListener('keydown', teclas); origen && origen.focus(); };
    const teclas = e => {
      if (e.key === 'Escape') { e.preventDefault(); cerrar(); return; }
      if (e.key !== 'Tab') return;
      const b = $$('button', capa), i = b.indexOf(document.activeElement);
      e.preventDefault();
      b[(i + (e.shiftKey ? -1 : 1) + b.length) % b.length].focus();
    };
    capa.addEventListener('click', e => { if (e.target === capa || e.target.closest('[data-no]')) cerrar(); });
    $('[data-si]', capa).addEventListener('click', e => { e.currentTarget.disabled = true; HTMLFormElement.prototype.submit.call(form); });
    document.addEventListener('keydown', teclas);
    document.body.append(capa);
    document.body.classList.add('capa-abierta');
    // en las bajas el foco empieza en «Cancelar»
    $(baja ? '[data-no]' : '[data-si]', capa).focus();
  }

  $$('form[data-confirmar]').forEach(form => {
    campos(form).forEach(c => { c.dataset.antes = mostrado(c); c.addEventListener('input', () => c.closest('.campo').classList.remove('mal')); });
    form.addEventListener('submit', e => {
      e.preventDefault();
      const faltan = campos(form).filter(c => (c.required && !c.value.trim()) || (c.pattern && c.value && !new RegExp('^(?:' + c.pattern + ')$').test(c.value.trim())));
      if (faltan.length) {
        faltan.forEach(c => { const campo = c.closest('.campo'), er = $('.er', campo); campo.classList.add('mal'); if (er && !er.textContent.trim()) er.textContent = 'Complete este campo.'; });
        faltan[0].focus();
        return;
      }
      const tipo = form.dataset.confirmar;
      let filas = [];
      if (tipo === 'alta') filas = campos(form).filter(c => mostrado(c)).map(c => [rotulo(c), null, mostrado(c)]);
      if (tipo === 'cambio') {
        filas = campos(form).filter(c => mostrado(c) !== c.dataset.antes).map(c => [rotulo(c), c.dataset.antes, mostrado(c)]);
        if (!filas.length && !conErrorPrevio) { window.sigdaeToast ? window.sigdaeToast('No hay cambios para guardar') : avisarSinCambios(form); return; }
        if (!filas.length) filas = campos(form).filter(c => mostrado(c)).map(c => [rotulo(c), null, mostrado(c)]);
      }
      abrir(form, filas, e.submitter);
    });
  });

  function avisarSinCambios(form) {
    let a = $('.ad-sin', form);
    if (!a) {
      a = document.createElement('p');
      a.className = 'ay ad-sin';
      a.setAttribute('role', 'status');
      form.append(a);
    }
    a.textContent = 'No hay cambios para guardar.';
  }

  // tras un rechazo, el foco va al primer campo marcado o al mensaje
  const marcado = $('.campo.mal .ctrl') || $('main .aviso.mal');
  marcado && marcado.focus();

  const comisaria = $('#comisariaId'), sup = $('#supervisorId');
  if (comisaria && sup) {
    comisaria.addEventListener('change', async () => {
      const actual = sup.value;
      sup.innerHTML = '<option value="">Sin supervisor</option>';
      if (!comisaria.value) return;
      try {
        const r = await fetch(document.body.dataset.api + '/supervisores?comisaria=' + encodeURIComponent(comisaria.value), { headers: { Accept: 'application/json' }, credentials: 'same-origin' });
        if (!r.ok) throw new Error();
        (await r.json()).forEach(o => { const op = document.createElement('option'); op.value = o.id; op.textContent = o.texto; if (String(o.id) === actual) op.selected = true; sup.appendChild(op); });
      } catch (e) {
        const op = document.createElement('option'); op.value = ''; op.textContent = 'No se pudo cargar la lista de supervisores'; sup.appendChild(op);
      }
    });
  }
})();
