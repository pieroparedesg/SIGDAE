/* SIGDAE · comportamiento del formulario de inicio de sesion (la validacion real es del servidor). */
(function () {
  'use strict';
  const $ = s => document.querySelector(s);
  const usr = $('#usr'), pwd = $('#pwd'), form = $('#f-login'), btn = $('#b-in');
  LoginMapa.iniciar();

  try { const u = localStorage.getItem('sigdae_usr'); if (u && !usr.value) { usr.value = u; $('#recordar').checked = true; } } catch (e) { /* sin almacenamiento */ }

  document.querySelectorAll('.cuenta').forEach(b => b.addEventListener('click', () => {
    document.querySelectorAll('.cuenta').forEach(x => x.classList.remove('on'));
    b.classList.add('on');
    usr.value = b.dataset.u;
    if (b.dataset.c) pwd.value = b.dataset.c;   // solo llega si sigdae.demo.autocompletar=true
    document.querySelectorAll('#f-login .campo').forEach(c => c.classList.remove('mal'));
    pwd.focus();
  }));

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

  form.addEventListener('submit', e => {
    const a = marcar('#c-usr', usr.value.trim() !== ''), b = marcar('#c-pwd', pwd.value !== '');
    if (!a || !b) { e.preventDefault(); (a ? pwd : usr).focus(); return; }
    try { $('#recordar').checked ? localStorage.setItem('sigdae_usr', usr.value.trim()) : localStorage.removeItem('sigdae_usr'); } catch (x) { /* sin almacenamiento */ }
    btn.disabled = true;
    btn.innerHTML = '<span class="giro"></span>Verificando…';
  });
})();
