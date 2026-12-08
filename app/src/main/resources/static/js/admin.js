/* SIGDAE · administrador de datos: búsqueda con «/», filtros al vuelo, paginación de catálogos, confirmación antes de
   cada escritura y supervisores según la comisaría elegida. */
(function () {
  'use strict';
  const $ = (s, r = document) => r.querySelector(s), $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const sinTildes = t => t.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
  const hayModal = () => !!$('.modal-f:not([hidden])');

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

  // personal por comisaría: la lista de la izquierda se busca y se pagina en la página
  $$('[data-maestro]').forEach(caja => {
    const q = $('#qc'), items = $$('li', caja), tam = +caja.dataset.maestro, pie = $('[data-pie]', caja);
    const actual = items.findIndex(li => $('[aria-current]', li));
    let pagina = actual < 0 ? 1 : Math.floor(actual / tam) + 1;
    const pintar = () => {
      const texto = sinTildes(q ? q.value.trim() : '');
      const ver = items.filter(li => sinTildes(li.dataset.t).includes(texto));
      const paginas = Math.max(1, Math.ceil(ver.length / tam));
      pagina = Math.min(pagina, paginas);
      const aqui = new Set(ver.slice((pagina - 1) * tam, pagina * tam));
      items.forEach(li => { li.hidden = !aqui.has(li); });
      $('[data-vacio]', caja).hidden = !!ver.length;
      pie.hidden = paginas === 1;
      $('[data-num]', caja).textContent = 'Página ' + pagina + ' de ' + paginas;
      $('[data-ant]', caja).disabled = pagina === 1;
      $('[data-sig]', caja).disabled = pagina === paginas;
    };
    q && q.addEventListener('input', () => { pagina = 1; pintar(); });
    $('[data-ant]', caja).addEventListener('click', () => { pagina--; pintar(); });
    $('[data-sig]', caja).addEventListener('click', () => { pagina++; pintar(); });
    pintar();
  });

  // personal: buscador global; responde mientras se escribe y, vacío, no muestra ninguna lista
  const busca = $('#f-busca');
  if (busca) {
    const caja = $('#resultados');
    let espera = null, turno = 0;
    const hay = () => !!(busca.elements.q.value.trim() || busca.elements.ver.value);
    const parametros = () => {
      const datos = new URLSearchParams(new FormData(busca));
      [...datos.keys()].forEach(k => { if (!datos.get(k)) datos.delete(k); });
      history.replaceState(null, '', location.pathname + (datos.toString() ? '?' + datos : ''));
      const limpiar = $('#limpiar');
      if (limpiar) limpiar.hidden = ![...datos.keys()].some(k => k !== 'comisaria');
      return datos;
    };
    const leer = async url => {
      const r = await fetch(url, { credentials: 'same-origin' });
      if (r.redirected) { location.reload(); return null; }
      if (!r.ok) throw new Error();
      return r.text();
    };
    const pedir = async () => {
      clearTimeout(espera);
      const mio = ++turno, datos = parametros();
      if (!hay()) { caja.textContent = ''; return; }
      try {
        const html = await leer(caja.dataset.url + '?' + datos);
        if (html !== null && mio === turno) caja.innerHTML = html;
      } catch (e) {
        if (mio === turno) caja.textContent = 'No se pudo buscar. Inténtelo de nuevo.';
      }
    };
    // el estado vive en el selector; las tarjetas solo lo reflejan y lo cambian
    const tarjetas = $$('[data-estado]'), organigrama = $$('[data-rango]');
    const marcar = () => {
      tarjetas.forEach(t => t.setAttribute('aria-pressed', t.dataset.estado === busca.elements.estado.value));
      organigrama.forEach(t => t.setAttribute('aria-pressed', t.dataset.rango === busca.elements.rango.value));
    };
    // un cambio de filtro actualiza la búsqueda y el listado de la comisaría sin recargar (el foco no se pierde)
    const filtrar = async () => {
      clearTimeout(espera);
      marcar();
      const mio = ++turno, datos = parametros();
      try {
        const html = await leer(location.pathname + '?' + datos);
        if (html === null || mio !== turno) return;
        const nueva = new DOMParser().parseFromString(html, 'text/html');
        ['#resultados', '#per-sec'].forEach(id => { const a = $(id), b = nueva.querySelector(id); if (a && b) a.innerHTML = b.innerHTML; });
        const aviso = $('#per-aviso');
        if (aviso) aviso.textContent = $('#per-sec .ad-activo strong')?.textContent || 'Sin filtros';
      } catch (e) {
        if (mio === turno) location.reload();
      }
    };
    // tras un clic de filtro se lleva la vista al listado, salvo que ya se vea
    const mostrarListado = () => {
      const lista = $('#per-sec');
      if (!lista) return;
      const cab = parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--cab-h')) || 0;
      const r = lista.getBoundingClientRect();
      if (r.top >= cab && (r.bottom <= innerHeight || r.top <= innerHeight - 240)) return;
      const quieto = matchMedia('(prefers-reduced-motion: reduce)').matches;
      scrollTo({ top: scrollY + r.top - cab - 12, behavior: quieto ? 'instant' : 'smooth' });
    };
    // pulsar la tarjeta ya elegida quita su filtro
    const alternar = async (campo, valor) => {
      const control = busca.elements[campo];
      control.value = control.value === valor ? '' : valor;
      await filtrar();
      mostrarListado();
    };
    tarjetas.forEach(t => t.addEventListener('click', () => alternar('estado', t.dataset.estado)));
    organigrama.forEach(t => t.addEventListener('click', () => alternar('rango', t.dataset.rango)));
    $('#per-sec')?.addEventListener('click', async e => {
      if (!e.target.closest('[data-ver-todos]')) return;
      ['rango', 'especialidad', 'estado'].forEach(c => { busca.elements[c].value = ''; });
      await filtrar();
      $('#per-t')?.focus({ preventScroll: true });   // el botón desaparece: el foco queda en el listado
    });
    busca.elements.q.addEventListener('input', () => { clearTimeout(espera); espera = setTimeout(pedir, 300); });
    $$('select', busca).forEach(s => s.addEventListener('change', filtrar));
    busca.addEventListener('submit', e => { if (hay()) { e.preventDefault(); pedir(); } });
  }
  const buscado = $('.ad-grupo-esp li.resaltado');
  if (buscado && !$('main .aviso')) buscado.scrollIntoView({ block: 'center' });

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

  // validación junto al campo; el botón principal queda inactivo hasta que todo sea válido
  const problema = c => {
    if (c.disabled) return '';
    const v = c.value.trim();
    if (c.required && !v) return c.tagName === 'SELECT' ? 'Elija una opción.' : 'Complete este campo.';
    if (v && c.dataset.patron && !new RegExp('^(?:' + c.dataset.patron + ')$').test(v)) return c.dataset.msg;
    return '';
  };
  const pintarCampo = c => {
    const campo = c.closest('.campo'), er = $('.er', campo), msg = problema(c);
    campo.classList.toggle('mal', !!msg);
    if (er) er.textContent = msg;
  };
  const validable = form => {
    const boton = $('button[type=submit]', form), falta = $('.ad-falta', form);
    const revisar = () => {
      const mal = campos(form).some(c => problema(c));
      boton.disabled = mal;
      if (falta) falta.textContent = mal ? 'Complete los campos obligatorios para continuar.' : '';
    };
    campos(form).forEach(c => {
      c.addEventListener('blur', () => { if (c.dataset.tocado) pintarCampo(c); });
      ['input', 'change'].forEach(ev => c.addEventListener(ev, () => { c.dataset.tocado = '1'; pintarCampo(c); revisar(); }));
    });
    revisar();
    return revisar;
  };

  $$('form[data-confirmar]').forEach(form => {
    campos(form).forEach(c => { c.dataset.antes = mostrado(c); });
    const revisar = form.dataset.confirmar === 'baja' ? null : validable(form);
    form.addEventListener('revisar', () => revisar && revisar());
    form.addEventListener('submit', e => {
      e.preventDefault();
      const tipo = form.dataset.confirmar;
      if (tipo !== 'baja' && campos(form).some(c => problema(c))) { campos(form).forEach(pintarCampo); return; }
      let filas = [];
      if (tipo === 'alta') filas = campos(form).filter(c => mostrado(c)).map(c => [rotulo(c), null, mostrado(c)]);
      if (tipo === 'cambio') {
        filas = campos(form).filter(c => mostrado(c) !== c.dataset.antes).map(c => [rotulo(c), c.dataset.antes, mostrado(c)]);
        if (!filas.length && !conErrorPrevio) { avisarSinCambios(form); return; }
        if (!filas.length) filas = campos(form).filter(c => mostrado(c)).map(c => [rotulo(c), null, mostrado(c)]);
      }
      abrir(form, filas, e.submitter);
    });
  });

  // modal de alta de los catálogos: tiene sus campos dentro y es en sí la confirmación
  $$('[data-abrir]').forEach(boton => {
    const capa = document.getElementById(boton.dataset.abrir);
    if (!capa) return;
    const form = $('form', capa);
    validable(form);
    const teclas = e => {
      if (e.key === 'Escape') { e.preventDefault(); cerrar(); return; }
      if (e.key !== 'Tab') return;
      const f = $$('input:not([type=hidden]), button:not([disabled])', capa), i = f.indexOf(document.activeElement);
      e.preventDefault();
      f[(i + (e.shiftKey ? -1 : 1) + f.length) % f.length].focus();
    };
    const abrirAlta = () => { capa.hidden = false; document.body.classList.add('capa-abierta'); document.addEventListener('keydown', teclas); campos(form)[0].focus(); };
    const cerrar = () => { capa.hidden = true; document.body.classList.remove('capa-abierta'); document.removeEventListener('keydown', teclas); boton.focus(); };
    boton.addEventListener('click', abrirAlta);
    capa.addEventListener('click', e => { if (e.target === capa || e.target.closest('[data-no]')) cerrar(); });
    form.addEventListener('submit', e => {
      e.preventDefault();
      if (campos(form).some(c => problema(c))) { campos(form).forEach(pintarCampo); return; }
      $('button[type=submit]', form).disabled = true;
      HTMLFormElement.prototype.submit.call(form);
    });
    if (capa.dataset.reabrir) abrirAlta();
  });

  // panel lateral de los formularios: vista previa, supervisores disponibles y lo que cambia al guardar
  const lado = $('.ad-lado'), editado = $('.ad-editar form');
  if (lado && editado) {
    const lista = $('[data-diff]', lado), sup = editado.elements.supervisorId;
    const pintar = () => {
      $$('[data-eco]', lado).forEach(e => {
        const c = editado.elements[e.dataset.eco];
        if (c) e.textContent = (c.value.trim() && mostrado(c)) || e.dataset.vacio || '—';
      });
      const n = $('[data-sup-n]', lado);
      if (n && sup) n.textContent = sup.disabled ? '' : ' Disponibles hoy: ' + (sup.options.length - 1) + '.';
      if (!lista) return;
      const cambiados = {};
      lista.textContent = '';
      campos(editado).forEach(c => {
        if (c.value.trim() === (c.dataset.v || '').trim()) return;
        cambiados[c.name] = c.value;
        const li = document.createElement('li'), s = document.createElement('span'), v = document.createElement('div');
        const antes = document.createElement('s'), ahora = document.createElement('b');
        s.textContent = rotulo(c);
        antes.textContent = c.dataset.t || '(vacío)';
        ahora.textContent = mostrado(c) || (c.name === 'supervisorId' ? 'Sin supervisor' : '(vacío)');
        v.append(antes, ' → ', ahora);
        li.append(s, v);
        lista.append(li);
      });
      $('[data-igual]', lado).hidden = !!lista.children.length;
      $$('[data-cuando]', lado).forEach(e => {
        e.hidden = !e.dataset.cuando.split(',').some(x => { const [nombre, valor] = x.split(':'); return nombre in cambiados && (!valor || cambiados[nombre] === valor); });
      });
    };
    ['input', 'change'].forEach(ev => editado.addEventListener(ev, pintar));
    sup && new MutationObserver(pintar).observe(sup, { childList: true, attributes: true, attributeFilter: ['disabled'] });
    pintar();
  }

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
    const ayuda = $('#sup-ay');
    comisaria.addEventListener('change', async () => {
      const actual = sup.value || sup.dataset.v;
      sup.innerHTML = '<option value="">Sin supervisor</option>';
      sup.disabled = true;
      ayuda.textContent = comisaria.value ? 'Cargando los supervisores…' : 'Elija primero la comisaría: los supervisores dependen de ella.';
      if (!comisaria.value) return;
      try {
        const r = await fetch(document.body.dataset.api + '/supervisores?comisaria=' + encodeURIComponent(comisaria.value), { headers: { Accept: 'application/json' }, credentials: 'same-origin' });
        if (!r.ok) throw new Error();
        (await r.json()).forEach(o => { const op = document.createElement('option'); op.value = o.id; op.textContent = o.texto; if (String(o.id) === actual) op.selected = true; sup.appendChild(op); });
        ayuda.textContent = 'Teniente, capitán o comisario activo de la comisaría elegida.';
      } catch (e) {
        ayuda.textContent = 'No se pudo cargar la lista de supervisores. Vuelva a elegir la comisaría.';
      }
      sup.disabled = false;
    });
  }
})();
