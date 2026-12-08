/* SIGDAE · cajón lateral y modales (solo presentación). El contenido llega ya armado del servidor (fragmentos
   {mesa|comisario}/denuncia/{id}/cajon, /corregir (mesa), /decidir (comisario) y /accion/{tipo} (detective)); este archivo no contiene datos. Los formularios envían por POST con CSRF. */
(function () {
  'use strict';
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const body = document.body;
  const base = body.dataset.base || '/mesa';
  const svg = (n, cls = '') => `<svg class="i ${cls}" aria-hidden="true" focusable="false"><use href="#i-${n}"/></svg>`;
  let origen = null;

  function cerrarCapas() { $$('.fondo,.cajon,.modal-f').forEach(e => e.remove()); body.classList.remove('capa-abierta'); }
  function cerrarCapa() {
    if ($('.modal-f')) { $('.modal-f').remove(); if ($('.cajon')) $('.cajon').focus(); else origen && origen.focus && origen.focus(); return; }
    if ($('.cajon')) { cerrarCapas(); origen && origen.focus && origen.focus(); }
  }

  /* ---------- modal ---------- */
  function modal(html, el) {
    if (!$('.cajon')) origen = el || document.activeElement;
    const previo = $('.modal-f'); if (previo) previo.remove();
    body.insertAdjacentHTML('beforeend', `<div class="modal-f"><div class="modal" role="dialog" aria-modal="true" aria-labelledby="mt">${html.replace('<h2', '<h2 id="mt"')}</div></div>`);
    const m = $('.modal-f');
    m.addEventListener('click', e => { if (e.target.classList.contains('modal-f') || e.target.closest('[data-cerrar]')) cerrarCapa(); });
    $$('.modal form', m).forEach(f => f.addEventListener('submit', e => {
      const t = $('textarea', f), campo = t && t.closest('.campo');
      if (t && t.value.trim().length < Math.max(5, t.minLength || 0)) { e.preventDefault(); campo.classList.remove('mal'); void campo.offsetWidth; campo.classList.add('mal'); t.focus(); return; }
      const b = $('button[type=submit]', f); b.disabled = true; b.textContent = 'Enviando…';
    }));
    setTimeout(() => { const x = $('.modal input:not([type=hidden]):not(.sr),textarea,select', m) || $('.modal [data-cerrar]', m); x && x.focus(); }, 30);
  }
  async function abrirFormulario(id, cual, el) {
    try {
      const r = await fetch(`${base}/denuncia/${id}/${cual}`, { credentials: 'same-origin', headers: { Accept: 'text/html' } });
      modal(await r.text(), el);
    } catch (e) { window.SIGDAE && window.SIGDAE.toast('No se pudo abrir el formulario', 'Compruebe su conexión e intente de nuevo.', true); }
  }
  const abrirCorregir = (id, el) => abrirFormulario(id, 'corregir', el);
  const abrirDecidir = (id, el) => abrirFormulario(id, 'decidir', el);
  const ACCION = { avance: 'Registrar avance', archivo: 'Solicitar archivo', derivacion: 'Solicitar derivación' };
  /** Acción del detective: después de enviar se vuelve a la pantalla desde la que se abrió (body[data-volver]). */
  async function abrirAccion(id, tipo, el) {
    await abrirFormulario(id, 'accion/' + tipo, el);
    const v = $('.modal-f input[name=volver]'); if (v) v.value = body.dataset.volver || '';
  }

  /* ---------- cajón de detalle ---------- */
  async function abrirCajon(id, el) {
    cerrarCapas();
    origen = el || document.activeElement;
    body.classList.add('capa-abierta');
    body.insertAdjacentHTML('beforeend', `<div class="fondo"></div><aside class="cajon" role="dialog" aria-modal="true" aria-labelledby="cjt" tabindex="-1">
      <div class="cj-h"><div style="display:flex;gap:12px;align-items:center"><img src="${body.dataset.emblema || ''}" alt="" width="34" height="42"><div><small>Expediente</small><h2 id="cjt">N.° ${id}</h2></div></div><button type="button" class="x" aria-label="Cerrar">${svg('x')}</button></div>
      <div class="cj-b" id="cjb"><div style="display:flex;flex-direction:column;gap:12px" aria-label="Cargando" role="status"><div class="sk" style="width:40%"></div><div class="sk" style="width:80%;height:20px"></div><div class="sk" style="width:100%;height:140px"></div><div class="sk" style="width:65%"></div><div class="sk" style="width:75%"></div></div></div></aside>`);
    $('.fondo').addEventListener('click', cerrarCapa);
    const x = $('.cajon .x'); x.addEventListener('click', cerrarCapa); x.focus();
    try {
      const r = await fetch(`${base}/denuncia/${id}/cajon`, { credentials: 'same-origin', headers: { Accept: 'text/html' } });
      const html = await r.text();
      const cb = $('#cjb'); if (!cb) return;
      cb.innerHTML = html;
      const meta = $('[data-cajon]', cb);
      if (meta) {
        $('#cjt').textContent = 'N.° ' + meta.dataset.expediente;
        if (meta.dataset.corregible === 'true') {
          $('.cajon').insertAdjacentHTML('beforeend', `<div class="cj-f"><button type="button" class="btn btn-p" id="cj-a">Corregir</button></div>`);
          $('#cj-a').addEventListener('click', e => abrirCorregir(id, e.currentTarget));
        }
        if (meta.dataset.decision) {
          $('.cajon').insertAdjacentHTML('beforeend', `<div class="cj-f"><button type="button" class="btn btn-p" id="cj-d"></button></div>`);
          $('#cj-d').textContent = meta.dataset.decision;
          $('#cj-d').addEventListener('click', e => abrirDecidir(id, e.currentTarget));
        }
        const acciones = (meta.dataset.acciones || '').split(',').filter(a => ACCION[a]);
        if (acciones.length) {
          // la propia del estado va resaltada: derivación si ya se puede pedir; si no, registrar avance
          const principal = acciones.includes('derivacion') ? 'derivacion' : 'avance';
          $('.cajon').insertAdjacentHTML('beforeend', `<div class="cj-f">${acciones.map(a => `<button type="button" class="btn ${a === principal ? 'btn-p' : 'btn-s'}" data-accion="${a}" data-id="${id}">${ACCION[a]}</button>`).join('')}</div>`);
        }
        iniciarMapa();
      }
    } catch (e) {
      const cb = $('#cjb'); if (cb) cb.innerHTML = '<div class="aviso mal" role="alert"><span>No se pudo cargar el expediente. Intente nuevamente.</span></div>';
    }
  }

  function iniciarMapa() {
    const el = $('#cj-mapa'); if (!el || !window.L) return;
    let d; try { d = JSON.parse(el.dataset.mapa); } catch (e) { return; }
    const mapa = L.map(el, { zoomControl: true, scrollWheelZoom: false, attributionControl: false, zoomAnimation: false, fadeAnimation: false });
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19 }).addTo(mapa);
    let capa = null;
    if (d.sector) { try { capa = L.geoJSON(JSON.parse(d.sector), { style: { color: '#005643', weight: 2, fillColor: '#C5A059', fillOpacity: .18 } }).addTo(mapa); } catch (e) { /* sin polígono */ } }
    if (d.hayPunto) {
      const pin = L.divIcon({ className: '', iconSize: [28, 36], iconAnchor: [14, 36], html: '<svg viewBox="0 0 28 36" width="28" height="36" aria-hidden="true"><path d="M14 35S2 23 2 13a12 12 0 0 1 24 0c0 10-12 22-12 22z" fill="#005643" stroke="#fff" stroke-width="2"/><circle cx="14" cy="13" r="4.5" fill="#C5A059"/></svg>' });
      L.marker([d.lat, d.lon], { icon: pin, interactive: false }).addTo(mapa);
    }
    const ajustar = () => {
      mapa.invalidateSize(false);
      const b = capa ? capa.getBounds() : null;
      if (b && d.hayPunto) b.extend([d.lat, d.lon]);
      if (b) mapa.fitBounds(b, { padding: [14, 14], animate: false }); else mapa.setView([d.lat, d.lon], 15, { animate: false });
    };
    ajustar();
    setTimeout(ajustar, 350);
    setTimeout(ajustar, 800);
  }

  /* ---------- eventos ---------- */
  document.addEventListener('click', e => {
    const v = e.target.closest('button[data-ver], a[data-ver]'); if (v && v.dataset.ver && !v.closest('body > .cajon')) { e.preventDefault(); abrirCajon(+v.dataset.ver, v); return; }
    const a = e.target.closest('button[data-accion]'); if (a) { e.preventDefault(); abrirAccion(+a.dataset.id, a.dataset.accion, a); return; }
    const c = e.target.closest('[data-corregir]'); if (c) { e.preventDefault(); abrirCorregir(+c.dataset.corregir, c); return; }
    const d = e.target.closest('[data-decidir]'); if (d) { e.preventDefault(); abrirDecidir(+d.dataset.decidir, d); }
  });
  document.addEventListener('keydown', e => {
    if (e.key === 'Escape' && !$('.menu:not([hidden])') && ($('.modal-f') || $('.cajon'))) { e.preventDefault(); cerrarCapa(); return; }
    if (e.key === 'Tab') {
      const capa = $('.modal-f .modal') || $('.cajon'); if (!capa) return;
      const f = $$('button,input,select,textarea,a[href],[tabindex]:not([tabindex="-1"])', capa).filter(x => !x.disabled && x.offsetParent && x.type !== 'hidden');
      if (!f.length) return;
      if (e.shiftKey && (document.activeElement === f[0] || document.activeElement === capa)) { e.preventDefault(); f[f.length - 1].focus(); }
      else if (!e.shiftKey && document.activeElement === f[f.length - 1]) { e.preventDefault(); f[0].focus(); }
    }
  });
  window.SIGDAE = Object.assign(window.SIGDAE || {}, { abrirCajon, abrirCorregir, abrirDecidir });
})();
