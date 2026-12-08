/* SIGDAE · comportamiento de la cabecera compartida (solo presentación).
   Menús de campana y usuario, toasts y contador de sesión. No contiene datos: los avisos,
   contadores y textos los entrega el servidor en el HTML. */
(function () {
  'use strict';
  const $ = (s, r = document) => r.querySelector(s);
  const cab = $('.cab');
  if (!cab) return;

  const SESION_S = parseInt(cab.dataset.sesion, 10) || 0;     // plazo de inactividad que informa el servidor
  const AVISO_S = 60;                                        // aviso en el último minuto
  const LATIDO_S = 20;                                       // como máximo un latido cada 20 s mientras hay actividad
  const URL_LOGIN = cab.dataset.login || '/login?sesion=expirada';
  const ICONO = { ok: 'circle-check', mal: 'triangle-alert', reloj: 'clock-alert', x: 'x' };
  const svg = (n, cls = '') => `<svg class="i ${cls}" aria-hidden="true" focusable="false"><use href="#i-${n}"/></svg>`;
  const esc = t => String(t).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  /* ---------- menús (campana y usuario) ---------- */
  const menus = [['#b-notif', '#m-notif'], ['#b-yo', '#m-yo']].map(([b, m]) => ({ b: $(b), m: $(m) })).filter(x => x.b && x.m);
  /* Cada panel cuelga de su botón: bordes derechos alineados, 8 px bajo la cabecera y flecha al centro del botón.
     Si no cabe, se corre dentro de la ventana y la flecha sigue apuntando al botón. */
  function colocar(x) {
    if (x.m.hidden) return;
    const r = x.b.getBoundingClientRect(), w = x.m.offsetWidth, vw = document.documentElement.clientWidth;
    const izq = Math.max(8, Math.min(r.right - w, vw - w - 8));
    x.m.style.left = izq + 'px';
    x.m.style.top = cab.getBoundingClientRect().bottom + 8 + 'px';
    x.m.style.setProperty('--flecha', Math.max(16, Math.min(w - 16, r.left + r.width / 2 - izq)) + 'px');
  }
  const recolocar = () => menus.forEach(colocar);
  window.addEventListener('resize', recolocar);
  window.addEventListener('scroll', recolocar, { passive: true });
  function cerrarMenus(devolverFoco) {
    menus.forEach(x => {
      if (x.m.hidden) return;
      x.m.hidden = true; x.b.setAttribute('aria-expanded', 'false');
      if (devolverFoco) x.b.focus({ preventScroll: true });
    });
  }
  menus.forEach(x => {
    x.b.addEventListener('click', e => {
      e.stopPropagation();
      if (!x.m.hidden) { cerrarMenus(true); return; }
      cerrarMenus(false);
      x.m.hidden = false; x.b.setAttribute('aria-expanded', 'true');
      colocar(x);
      (x.m.querySelector('a,button') || x.m).focus({ preventScroll: true });
    });
    // salir del panel con Tab lo cierra, sin quitar el foco de donde quedó
    x.m.addEventListener('focusout', e => { const f = e.relatedTarget; if (f && f !== x.b && !x.m.contains(f)) cerrarMenus(false); });
  });
  document.addEventListener('click', e => {
    if (e.target.closest('.menu')) return;
    const f = document.activeElement;   // un clic en blanco deja el foco en <body> o <main>: vuelve al botón
    cerrarMenus(!f || f === document.body || f.id === 'main' || menus.some(x => x.m.contains(f)));
  });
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

  /* ---------- sesión: contador igual al plazo del servidor ----------
     El servidor reinicia el plazo con cada petición. «ultima» es el momento en que salió la última petición aceptada
     (nunca posterior al del servidor); la actividad del usuario envía un latido, y al llegar a cero se cierra la sesión. */
  if (!SESION_S) return;
  const avisos = $('#franja-ses'), reloj = $('#reloj'), relojT = $('#reloj-t');
  const CLAVE = 'sigdae_sesion';
  let ultima = Date.now() - Math.round(performance.now()), aviso = false, actividad = false, enviando = false, iv = null;
  const guardar = () => { try { localStorage.setItem(CLAVE, String(ultima)); } catch (e) { /* sin almacenamiento */ } };
  const deOtraPestana = () => { try { return +localStorage.getItem(CLAVE) || 0; } catch (e) { return 0; } };
  const restante = () => Math.max(0, Math.ceil(SESION_S - (Date.now() - ultima) / 1000));
  const mmss = s => Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');

  function renovarLocal(desde) {
    if (desde > ultima) { ultima = desde; guardar(); }
    pintar();
  }
  const fetchOriginal = window.fetch.bind(window);
  // Cualquier petición propia que el servidor acepte también reinicia su plazo.
  window.fetch = function (...a) {
    const t0 = Date.now();
    return fetchOriginal(...a).then(r => { try { if (r.ok && new URL(r.url, location.href).origin === location.origin && !/\/login/.test(r.url)) renovarLocal(t0); } catch (e) { /* sin URL */ } return r; });
  };
  const enviar = url => fetchOriginal(url, { method: 'POST', credentials: 'same-origin', cache: 'no-store', body: new URLSearchParams({ _csrf: cab.dataset.csrf || '' }) });

  function latido() {
    if (enviando) return;
    enviando = true; actividad = false;
    const t0 = Date.now();
    enviar(cab.dataset.latido).then(r => { if (r.ok) renovarLocal(t0); else location.href = URL_LOGIN; })
      .catch(() => { /* sin red: el contador sigue bajando, igual que en el servidor */ })
      .finally(() => { enviando = false; });
  }
  function alUsar() {
    actividad = true;
    if (Date.now() - ultima >= LATIDO_S * 1000) latido();
  }
  ['pointerdown', 'keydown', 'wheel', 'touchstart', 'input'].forEach(ev => document.addEventListener(ev, alUsar, { passive: true, capture: true }));

  function pintar() {
    const s = restante(), urge = s <= AVISO_S;
    if (relojT) { relojT.textContent = mmss(s); reloj.classList.toggle('urge', urge); }
    if (urge && !aviso && avisos) {
      aviso = true;
      avisos.innerHTML = `<div class="franja mal" role="alert"><div class="franja-in">${svg(ICONO.reloj)}<span>Su sesión se cerrará por inactividad en <b id="ses-min">${s} s</b>.</span><span class="acc"><button type="button" id="seguir">Seguir conectado</button></span></div></div>`;
      $('#seguir').addEventListener('click', latido);
      posToasts();
    } else if (!urge && aviso) {
      aviso = false; avisos.innerHTML = ''; posToasts();
    }
    const b = $('#ses-min'); if (b) b.textContent = s + ' s';
  }
  function tic() {
    const otra = deOtraPestana();
    if (otra > ultima) ultima = otra;
    if (actividad && Date.now() - ultima >= LATIDO_S * 1000) latido();
    pintar();
    if (restante() <= 0) {
      clearInterval(iv);
      enviar(cab.dataset.cerrar).catch(() => {}).finally(() => { location.href = URL_LOGIN; });
    }
  }
  guardar();
  iv = setInterval(tic, 1000);
  tic();
  document.addEventListener('visibilitychange', () => { if (!document.hidden) tic(); });
})();

/* pie animado: se detiene mientras la pestaña no está visible */
(function () {
  'use strict';
  const pausar = () => document.documentElement.classList.toggle('en-pausa', document.hidden);
  document.addEventListener('visibilitychange', pausar);
  pausar();
})();

/* selector de dos opciones: flechas, Inicio y Fin mueven el foco entre pestañas; Entrar o Espacio abren */
document.querySelectorAll('.selector[role="tablist"]').forEach(s => {
  const tabs = [...s.querySelectorAll('[role="tab"]')];
  s.addEventListener('keydown', e => {
    const i = tabs.indexOf(document.activeElement);
    if (i < 0) return;
    if (e.key === ' ') { e.preventDefault(); tabs[i].click(); return; }
    const j = { ArrowRight: (i + 1) % tabs.length, ArrowLeft: (i - 1 + tabs.length) % tabs.length, Home: 0, End: tabs.length - 1 }[e.key];
    if (j === undefined) return;
    e.preventDefault();
    tabs.forEach((t, k) => { t.tabIndex = k === j ? 0 : -1; });
    tabs[j].focus();
  });
});
