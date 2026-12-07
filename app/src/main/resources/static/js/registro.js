/* SIGDAE · formulario «Registrar denuncia» (solo presentación): denunciante anónimo, contador, resumen y validación
   en el cliente. El servidor y la base repiten todas las comprobaciones. */
(function () {
  'use strict';
  const $ = (s, r = document) => r.querySelector(s);
  const form = $('#f-reg');
  if (!form) return;
  const datos = $('#datos-denunciante');
  const marcar = (sel, ok) => { const el = $(sel); if (!el) return true; el.classList.remove('mal'); void el.offsetWidth; if (!ok) el.classList.add('mal'); return ok; };

  function actualizar() {
    const anonimo = $('input[name="denunciante"]:checked').value === 'anonimo';
    datos.hidden = anonimo;
    datos.querySelectorAll('input').forEach(i => { i.disabled = anonimo; });
    resumen();
  }
  function resumen() {
    const anonimo = $('input[name="denunciante"]:checked').value === 'anonimo';
    $('#s-res').textContent = anonimo ? 'No aplica' : ($('#protegida').checked ? 'Sí' : 'No');
    const c = $('#canal'); $('#s-can').textContent = c.value ? c.options[c.selectedIndex].text : 'Sin indicar';
  }
  document.querySelectorAll('input[name="denunciante"]').forEach(r => r.addEventListener('change', actualizar));
  $('#protegida').addEventListener('change', resumen);
  $('#canal').addEventListener('change', resumen);

  const des = $('#descripcion'), cc = $('#cc');
  function contar() { const n = des.value.length; cc.textContent = n < 10 ? `Mínimo 10 caracteres · ${n} de 500` : `${n} de 500`; }
  des.addEventListener('input', contar);
  contar();
  actualizar();

  form.addEventListener('submit', e => {
    const anonimo = $('input[name="denunciante"]:checked').value === 'anonimo';
    const ahora = $('#ocurrio').max;
    const ok = [
      marcar('#c-mod', $('#modalidadId').value !== ''),
      marcar('#c-fec', $('#ocurrio').value !== '' && (!ahora || $('#ocurrio').value <= ahora)),
      marcar('#c-mon', !$('#monto').value.trim() || (/^\d+([.,]\d{1,2})?$/.test($('#monto').value.trim()) && $('#monedaId').value !== '')),
      marcar('#c-des', des.value.trim().length >= 10),
      marcar('#c-sec', $('#sectorId').value !== ''),
      marcar('#c-pun', !!($('#latitud').value && $('#longitud').value)),
      marcar('#c-dir', $('#direccion').value.trim() !== ''),
      anonimo || marcar('#c-dni', /^\d{8}$/.test($('#dni').value.trim())),
    ].every(Boolean);
    if (!ok) { e.preventDefault(); const p = $('.campo.mal .ctrl, .campo.mal .mapa-leaflet'); if (p && p.focus) p.focus(); else if (p) p.scrollIntoView({ block: 'center' }); return; }
    const b = $('#b-reg'); b.disabled = true; b.textContent = 'Registrando…';
  });
})();
