/* SIGDAE · comportamiento del formulario de inicio de sesion (la validacion real es del servidor). */
(function () {
  'use strict';
  const $ = s => document.querySelector(s);
  const usr = $('#usr'), pwd = $('#pwd'), form = $('#f-login'), btn = $('#b-in');

  try { const u = localStorage.getItem('sigdae_usr'); if (u && !usr.value) { usr.value = u; $('#recordar').checked = true; } } catch (e) { /* sin almacenamiento */ }

  const cuentas = document.querySelectorAll('.cuenta');
  const marcarCuenta = b => cuentas.forEach(x => { x.classList.toggle('on', x === b); x.setAttribute('aria-pressed', x === b); });
  marcarCuenta(null);
  cuentas.forEach(b => b.addEventListener('click', () => {
    marcarCuenta(b);
    usr.value = b.dataset.u;
    pwd.value = b.dataset.c || '';   // los botones solo existen si sigdae.demo.autocompletar=true; rellena sin enviar
    document.querySelectorAll('#f-login .campo').forEach(c => c.classList.remove('mal'));
    (pwd.value ? btn : pwd).focus();
  }));
  usr.addEventListener('input', () => marcarCuenta(null));

  // Aviso de mayúsculas mientras se escribe la contraseña
  const mayus = $('#mayus');
  const verMayus = e => { if (e.getModifierState) mayus.textContent = e.getModifierState('CapsLock') ? 'Bloq Mayús activado' : ''; };
  ['keydown', 'keyup', 'mousedown'].forEach(t => pwd.addEventListener(t, verMayus));
  pwd.addEventListener('blur', () => { mayus.textContent = ''; });

  // Al cargar, el cursor en Usuario; si el servidor rechazó las credenciales, en el campo que toca volver a escribir
  const rechazado = $('#msg-login').classList.contains('mal');
  (rechazado && usr.value ? pwd : usr).focus();

  $('#ver').addEventListener('click', e => {
    const oculto = pwd.type === 'password', b = e.currentTarget;
    pwd.type = oculto ? 'text' : 'password';
    b.lastChild.textContent = oculto ? 'Ocultar' : 'Mostrar';
    b.setAttribute('aria-pressed', oculto);
  });

  $('#olvido').addEventListener('click', () => {
    const m = $('#msg-login');
    m.className = 'aviso info';
    m.innerHTML = '<span>Las contraseñas las restablece la Mesa de ayuda de TI (anexo 4120). Tenga a mano su CIP.</span>';
  });

  function marcar(sel, ok) { const el = $(sel); el.classList.remove('mal'); void el.offsetWidth; if (!ok) el.classList.add('mal'); return ok; }

  const espera = $('#espera'), texto = $('#espera-t'), principal = $('#main');
  const MINIMO = 600;   // la pantalla de espera no parpadea: el envío sale después de este tiempo
  let envio = null;

  function esperar(si) {
    btn.disabled = si;
    principal.inert = si;
    espera.classList.toggle('on', si);
    texto.textContent = si ? 'Verificando credenciales' : '';
    document.dispatchEvent(new CustomEvent('sigdae:espera', { detail: si }));
  }

  form.addEventListener('submit', e => {
    e.preventDefault();
    if (envio !== null) return;
    const a = marcar('#c-usr', usr.value.trim() !== ''), b = marcar('#c-pwd', pwd.value !== '');
    if (!a || !b) { (a ? pwd : usr).focus(); return; }
    try { $('#recordar').checked ? localStorage.setItem('sigdae_usr', usr.value.trim()) : localStorage.removeItem('sigdae_usr'); } catch (x) { /* sin almacenamiento */ }
    esperar(true);
    envio = setTimeout(() => form.submit(), MINIMO);   // mismo POST de siempre, con los mismos campos
  });

  // Regreso con «atrás» desde la memoria del navegador: el formulario vuelve a estar libre
  window.addEventListener('pageshow', e => { if (e.persisted) { clearTimeout(envio); envio = null; esperar(false); } });
})();
