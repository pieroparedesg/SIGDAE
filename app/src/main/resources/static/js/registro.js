/* SIGDAE · formulario «Registrar denuncia» (solo presentación): tres secciones progresivas, resumen en vivo, lista de lo
   que falta y validación en el cliente. El POST no cambia; el servidor y la base repiten todas las comprobaciones. */
(function () {
  'use strict';
  const $ = (s, r = document) => r.querySelector(s);
  const form = $('#f-reg');
  if (!form) return;

  const val = id => $('#' + id).value.trim();
  const texto = id => { const s = $('#' + id); return s.value ? s.options[s.selectedIndex].text : ''; };
  const anonimo = () => $('input[name="denunciante"]:checked').value === 'anonimo';
  const corto = (t, n) => t.length > n ? t.slice(0, n - 1).trimEnd() + '…' : t;
  const fecha = v => v ? v.replace(/^(\d+)-(\d+)-(\d+)T(\d+:\d+).*$/, '$3/$2/$1 $4') : '';

  // mismas reglas que ValidadorDenuncia
  const montoOk = () => {
    const t = val('monto').replace(',', '.');
    return !t || (/^\d+(\.\d{1,2})?$/.test(t) && +t > 0 && +t <= 9999999999.99);
  };
  const puntoOk = () => !!($('#latitud').value && $('#longitud').value) && !form.dataset.motivoPunto;

  /* campo: [sección, nombre en «Falta», id del .campo, id del control, ¿válido?] */
  const CAMPOS = [
    ['hecho', 'modalidad', 'c-mod', 'modalidadId', () => val('modalidadId') !== ''],
    ['hecho', 'fecha y hora', 'c-fec', 'ocurrio', () => { const f = $('#ocurrio'); return f.value !== '' && (!f.max || f.value <= f.max); }],
    ['hecho', 'un monto válido', 'c-mon', 'monto', montoOk],
    ['hecho', 'la moneda', 'c-mon', 'monedaId', () => !val('monto') || val('monedaId') !== ''],
    ['hecho', 'qué ocurrió', 'c-des', 'descripcion', () => val('descripcion').length >= 10],
    ['lugar', 'sector', 'c-sec', 'sectorId', () => val('sectorId') !== ''],
    ['lugar', 'punto en el mapa', 'c-pun', 'mapa-reg', puntoOk],
    ['lugar', 'dirección', 'c-dir', 'direccion', () => val('direccion') !== ''],
    ['persona', 'nombres', 'c-nom', 'nombres', () => anonimo() || val('nombres') !== ''],
    ['persona', 'apellidos', 'c-ape', 'apellidos', () => anonimo() || val('apellidos') !== ''],
    ['persona', 'DNI', 'c-dni', 'dni', () => anonimo() || /^\d{8}$/.test(val('dni'))],
    ['persona', 'teléfono', 'c-tel', 'telefono', () => anonimo() || /^\+?\d{6,14}$/.test(val('telefono').replace(/[\s-]/g, ''))],
  ];

  const RESUMENES = {
    hecho: () => [texto('modalidadId'), fecha(val('ocurrio')), val('monto') && (texto('monedaId') + ' ' + val('monto')).trim(),
      '«' + corto(val('descripcion'), 60) + '»'].filter(Boolean).join(' · '),
    lugar: () => [texto('sectorId'), corto(val('direccion'), 50), 'punto marcado'].join(' · '),
    persona: () => anonimo() ? 'Anónimo · no se registra ningún dato'
      : `${val('nombres')} ${val('apellidos')} · DNI ${val('dni')} · identidad ${$('#protegida').checked ? 'reservada' : 'sin reserva'}`,
  };

  const secciones = [...form.querySelectorAll('.sec')].map(el => ({ el, clave: el.dataset.sec, btn: $('.sec-b', el), cuerpo: $('.sec-c', el) }));
  let activa = null;

  // un error devuelto por el servidor sigue pendiente hasta que se cambie el campo
  form.querySelectorAll('.campo.mal').forEach(c => { c.dataset.servidor = '1'; });
  const valido = c => c[4]() && !$('#' + c[2]).dataset.servidor;
  const faltan = clave => CAMPOS.filter(c => (!clave || c[0] === clave) && !valido(c)).map(c => c[1]);
  const completa = sec => faltan(sec.clave).length === 0;

  function pintar() {
    let antes = '';   // nombre de la primera sección anterior sin terminar
    secciones.forEach(sec => {
      const f = faltan(sec.clave), ok = f.length === 0, abierta = sec === activa;
      const motivo = sec.clave === 'lugar' ? form.dataset.motivoPunto : '';
      const mal = !!motivo || !!sec.el.querySelector('[data-servidor]');
      // una sección no se muestra hasta terminar las anteriores; si ya tenía datos, queda a la vista pero bloqueada
      const bloqueada = antes !== '' && !abierta;
      sec.el.classList.toggle('sin-mostrar', bloqueada && !sec.vista);
      sec.el.classList.toggle('bloqueada', bloqueada);
      sec.btn.disabled = bloqueada;
      sec.el.classList.toggle('lista', ok && !bloqueada);
      sec.el.classList.toggle('alerta', mal);
      $('.sec-est', sec.el).textContent = ok ? 'Completa' : (mal || !abierta ? 'Pendiente' : 'En curso');
      const res = $('.sec-res', sec.el);
      res.textContent = motivo || (abierta ? res.dataset.ayuda : (ok ? RESUMENES[sec.clave]() : (mal ? 'Revise los campos marcados' : 'Falta: ' + f.join(', '))));
      $('.sec-ed', sec.el).textContent = ok ? 'Editar' : 'Abrir';
      if (bloqueada) {
        $('.sec-est', sec.el).textContent = 'En espera';
        res.textContent = 'Complete antes «' + antes + '». Sus datos se conservan.';
      }
      if (!ok && !antes) antes = $('.sec-n', sec.el).textContent;
    });

    const f = faltan();
    const lista = f.length ? 'Falta: ' + f.join(', ') + '.' : 'Todo listo para registrar.';
    const p = $('#falta');
    if (p.textContent !== lista) p.textContent = lista;
    p.classList.toggle('listo', !f.length);
    $('#b-tip').textContent = f.length ? lista : '';
    $('#b-reg').setAttribute('aria-disabled', String(f.length > 0));

    const pone = (id, t) => { $('#' + id).textContent = t; };
    pone('s-mod', texto('modalidadId') || '—');
    pone('s-fec', fecha(val('ocurrio')) || '—');
    pone('s-mon', val('monto') ? (texto('monedaId') + ' ' + val('monto')).trim() : 'Sin indicar');
    pone('s-can', texto('canal') || 'Sin indicar');
    pone('s-sec', texto('sectorId') || '—');
    pone('s-dir', corto(val('direccion'), 60) || '—');
    pone('s-xy', puntoOk() ? (+$('#latitud').value).toFixed(4) + ', ' + (+$('#longitud').value).toFixed(4) : 'Sin marcar');
    pone('s-den', anonimo() ? 'Anónimo' : [val('nombres'), val('apellidos')].filter(Boolean).join(' ') || 'Identificado');
    pone('s-res', anonimo() ? 'No aplica' : ($('#protegida').checked ? 'Sí' : 'No'));
  }

  const primero = sec => [...sec.cuerpo.querySelectorAll('select,input:not([type=hidden]),textarea')].find(e => !e.disabled);

  function abrir(sec, enfocar) {
    activa = sec;
    if (sec) sec.vista = true;
    secciones.forEach(s => {
      const si = s === sec;
      s.el.classList.toggle('abierta', si);
      s.btn.setAttribute('aria-expanded', String(si));
      s.cuerpo.inert = !si;
    });
    pintar();
    if (!sec) return;
    if (sec.clave === 'lugar') form.dispatchEvent(new CustomEvent('sigdae:abre-lugar'));
    if (enfocar) {
      const c = primero(sec);
      if (c) c.focus({ preventScroll: true });
      setTimeout(() => sec.el.scrollIntoView({ block: 'nearest', behavior: 'smooth' }), 320);
    }
  }

  // el foco «en ningún sitio»: un clic en blanco lo deja en <body> o en <main>, que envuelve el formulario
  const enBlanco = f => !f || f.contains(form);

  /** Cierra la sección completa y abre la siguiente pendiente. El foco solo se mueve si no se llevó a otro control. */
  function avanzar(sec) {
    const f = document.activeElement;
    const sig = secciones.find(s => !completa(s)) || null;
    const libre = enBlanco(f) || f.classList.contains('sec-b') || sec.el.contains(f);
    abrir(sig, !!sig && libre);
    if (!sig && libre) $('#b-reg').focus({ preventScroll: true });
  }

  /* La sección avanza cuando está completa y se sale de ella (Tab, Enter o clic fuera): nunca mientras se escribe. */
  let puntero = null;
  function revisarSalida(sec) {
    if (activa !== sec || !completa(sec)) return;
    const f = document.activeElement;
    if (!enBlanco(f) && (sec.el.contains(f) || (sec.el.compareDocumentPosition(f) & Node.DOCUMENT_POSITION_PRECEDING))) return;
    avanzar(sec);
  }
  secciones.forEach(sec => {
    sec.cuerpo.addEventListener('focusout', () => setTimeout(() => { if (!puntero) revisarSalida(sec); }, 0));
    sec.btn.addEventListener('click', () => { if (activa !== sec) abrir(sec, true); });
  });
  // con ratón se espera a que termine el clic, para no mover la página debajo del puntero
  document.addEventListener('pointerdown', e => { puntero = { sec: activa, dentro: !!activa && activa.el.contains(e.target) }; }, true);
  document.addEventListener('pointerup', () => setTimeout(() => {
    const p = puntero; puntero = null;
    if (p && p.sec && !p.dentro) revisarSalida(p.sec);
  }, 0), true);
  document.addEventListener('pointercancel', () => { puntero = null; }, true);

  form.addEventListener('keydown', e => {
    if (e.key !== 'Enter' || e.target.tagName !== 'INPUT') return;
    e.preventDefault();   // Enter en un campo no envía: solo pasa a la siguiente sección
    if (activa && completa(activa)) { e.target.blur(); avanzar(activa); }
  });

  function cambio(e) {
    const campo = e.target.closest('.campo');
    if (campo) {
      delete campo.dataset.servidor;
      if (CAMPOS.filter(c => c[2] === campo.id).every(c => c[4]())) campo.classList.remove('mal');
    }
    tipoDenunciante();
  }
  form.addEventListener('input', cambio);
  form.addEventListener('change', cambio);
  // al salir de un campo con un dato incorrecto se marca en el momento (un campo vacío solo figura en «Falta»)
  form.addEventListener('focusout', e => {
    const c = CAMPOS.find(x => x[3] === e.target.id);
    if (c && e.target.value && !c[4]()) $('#' + c[2]).classList.add('mal');
  });
  form.addEventListener('sigdae:punto', () => {
    if (puntoOk()) { delete $('#c-pun').dataset.servidor; $('#c-pun').classList.remove('mal'); }
    pintar();
  });

  function tipoDenunciante() {
    const a = anonimo(), datos = $('#datos-denunciante');
    datos.classList.toggle('oculto', a);
    datos.querySelectorAll('input').forEach(i => { i.disabled = a; });
    const n = $('#descripcion').value.length;
    $('#cc').textContent = n < 10 ? `Mínimo 10 caracteres · ${n} de 500` : `${n} de 500`;
    pintar();
  }

  form.addEventListener('submit', e => {
    if (faltan().length) { e.preventDefault(); return; }
    const b = $('#b-reg'); b.disabled = true; b.textContent = 'Registrando…';
  });

  // estado inicial; tras un error del servidor se abre la sección que hay que corregir
  form.classList.add('js');
  tipoDenunciante();
  const aviso = form.dataset.aviso || '';
  const porAviso = /punto|sector/i.test(aviso) ? 'lugar' : /medio/i.test(aviso) ? 'hecho' : /DNI|denunciante/i.test(aviso) ? 'persona' : '';
  if (aviso) secciones.forEach(s => { s.vista = true; });   // vuelve del servidor: las tres ya estaban llenas
  abrir(secciones.find(s => !completa(s)) || secciones.find(s => s.clave === porAviso) || null, false);
})();
