/* SIGDAE · formulario de registrar denuncia: muestra u oculta los datos del denunciante y evita el doble envio. */
(function () {
  'use strict';
  const datos = document.getElementById('datos-denunciante');
  const radios = document.querySelectorAll('input[name="denunciante"]');
  function actualizar() {
    const anonimo = document.querySelector('input[name="denunciante"]:checked').value === 'anonimo';
    datos.hidden = anonimo;
    datos.querySelectorAll('input').forEach(i => { i.disabled = anonimo; });
  }
  radios.forEach(r => r.addEventListener('change', actualizar));
  actualizar();
  document.querySelector('.form-den').addEventListener('submit', () => {
    const b = document.getElementById('b-reg');
    b.disabled = true;
    b.textContent = 'Registrando…';
  });
})();
