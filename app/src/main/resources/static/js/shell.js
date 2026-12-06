/* SIGDAE · comportamiento de la cabecera compartida (solo presentación).
   Menús de campana y usuario, toasts, aviso de sesión de 15 min. No contiene datos: los avisos,
   contadores y textos los entrega el servidor en el HTML. */
(function () {
  'use strict';
  const $ = (s, r = document) => r.querySelector(s);
  const cab = $('.cab');
  if (!cab) return;

  const SESION_S = parseInt(cab.dataset.sesion, 10) || 900;   // el servidor cierra la sesión a los 15 min sin peticiones
  const AVISO_S = 120;                                       // aviso en los últimos 2 min
  const URL_LOGIN = cab.dataset.login || '/login?sesion=expirada';
  const ICONO = { ok: 'circle-check', mal: 'triangle-alert', reloj: 'clock-alert', x: 'x' };
  const svg = (n, cls = '') => `<svg class="i ${cls}" aria-hidden="true" focusable="false"><use href="#i-${n}"/></svg>`;
  const esc = t => String(t).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  /* ---------- menús (campana y usuario) ---------- */
  const menus = [['#b-notif', '#m-notif'], ['#b-yo', '#m-yo']].map(([b, m]) => ({ b: $(b), m: $(m) })).filter(x => x.b && x.m);
  function cerrarMenus(devolverFoco) {
    menus.forEach(x => {
      if (!x.m.hidden && devolverFoco) x.b.focus();
      x.m.hidden = true; x.b.setAttribute('aria-expanded', 'false');
    });
  }
  menus.forEach(x => x.b.addEventListener('click', e => {
    e.stopPropagation();
    const abierto = !x.m.hidden;
    cerrarMenus(false);
    if (abierto) return;
    x.m.hidden = false; x.b.setAttribute('aria-expanded', 'true');
    const primero = x.m.querySelector('a,button');
    if (primero) primero.focus();
  }));
  document.addEventListener('click', e => { if (!e.target.closest('.menu')) cerrarMenus(false); });
  document.addEventListener('keydown', e => { if (e.key === 'Escape' && menus.some(x => !x.m.hidden)) { e.preventDefault(); cerrarMenus(true); } });

  /* ---------- toasts ---------- */
  const cont = $('#toasts');
  function posToasts() {
    if (!cont) return;
    const av = $('#avisos'), r = av && av.offsetHeight ? av.getBoundingClientRect().bottom : cab.getBoundingClientRect().bottom;
    cont.style.top = Math.max(r, cab.offsetHeight || 64) + 12 + 'px';
  }
  function toast(titulo, detalle, mal) {
    if (!cont) return;
    const el = document.createElement('div');
    el.className = 'toast' + (mal ? ' mal' : '');
    el.setAttribute('role', mal ? 'alert' : 'status');
    el.innerHTML = `${svg(mal ? ICONO.mal : ICONO.ok)}<div><b>${esc(titulo)}</b>${detalle ? `<small>${esc(detalle)}</small>` : ''}</div><button type="button" class="x" aria-label="Cerrar aviso">${svg(ICONO.x, 's16')}</button>${mal ? '' : '<span class="tm"></span>'}`;
    cont.prepend(el); posToasts();
    const fuera = () => { el.classList.add('sale'); setTimeout(() => el.remove(), 200); };
    el.querySelector('.x').addEventListener('click', fuera);
    if (!mal) setTimeout(fuera, 5000);
  }
  window.addEventListener('scroll', posToasts, { passive: true });
  window.addEventListener('resize', posToasts);
  window.SIGDAE = Object.assign(window.SIGDAE || {}, { toast });

  // Los mensajes de éxito que el servidor deja en la página (aviso ok) se muestran como toast.
  document.querySelectorAll('.aviso.ok[role=status]').forEach(a => {
    const t = (a.textContent || '').trim();
    if (t) { toast(t); a.remove(); }
  });
  posToasts();

  /* ---------- franja de avisos (el mismo dato de la campana); se oculta por sesión del navegador ---------- */
  const franja = $('#franja-rol');
  if (franja) {
    const firma = franja.dataset.firma || '';
    let oculta = false;
    try { oculta = sessionStorage.getItem('sigdae_franja') === firma; } catch (e) { /* sin almacenamiento */ }
    if (oculta) { franja.remove(); posToasts(); }
    else $('#franja-x').addEventListener('click', () => {
      try { sessionStorage.setItem('sigdae_franja', firma); } catch (e) { /* sin almacenamiento */ }
      franja.remove(); posToasts();
    });
  }

  /* ---------- sesión: 15 min sin peticiones, aviso en los últimos 2 min ---------- */
  const avisos = $('#franja-ses');
  let ultima = Date.now(), aviso = false, iv = null;
  const restante = () => Math.max(0, SESION_S - Math.floor((Date.now() - ultima) / 1000));
  const texto = s => s > 59 ? Math.ceil(s / 60) + ' min' : s + ' s';
  function renovarLocal() { ultima = Date.now(); if (aviso) { aviso = false; avisos.innerHTML = ''; posToasts(); } }

  // Una petición fetch al mismo origen que el servidor acepta también renueva la sesión del servidor.
  const fetchOriginal = window.fetch ? window.fetch.bind(window) : null;
  if (fetchOriginal) {
    window.fetch = function (...a) {
      return fetchOriginal(...a).then(r => { try { if (r.ok && new URL(r.url, location.href).origin === location.origin && !/\/login/.test(r.url)) renovarLocal(); } catch (e) { /* sin URL */ } return r; });
    };
  }

  function pintarAviso() {
    if (!avisos) return;
    avisos.innerHTML = `<div class="franja mal" role="alert"><div class="franja-in">${svg(ICONO.reloj)}<span>Su sesión se cerrará por inactividad en <b id="ses-min">${texto(restante())}</b>. Guarde los cambios pendientes.</span><span class="acc"><button type="button" id="seguir">Seguir conectado</button></span></div></div>`;
    $('#seguir').addEventListener('click', seguir);
    posToasts();
  }
  function seguir() {
    // Una lectura (GET) de la página actual basta para renovar la sesión; si ya venció, redirige al login.
    fetchOriginal(location.href, { credentials: 'same-origin', cache: 'no-store' }).then(r => {
      if (r.ok && !/\/login/.test(r.url)) { renovarLocal(); toast('Sesión extendida', 'Tiene 15 minutos más.'); }
      else location.href = URL_LOGIN;
    }).catch(() => toast('No se pudo extender la sesión', 'Compruebe su conexión e intente de nuevo.', true));
  }
  function tic() {
    const s = restante();
    if (s <= 0) { clearInterval(iv); location.href = URL_LOGIN; return; }
    if (s <= AVISO_S) {
      if (!aviso) { aviso = true; pintarAviso(); }
      const b = $('#ses-min'); if (b) b.textContent = texto(s);
    }
  }
  iv = setInterval(tic, 1000);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) tic(); });
  // Los formularios largos (registrar denuncia) se envían como petición: la sesión se renueva al enviarlos.
})();
