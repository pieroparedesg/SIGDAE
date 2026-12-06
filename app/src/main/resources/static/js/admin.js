/* SIGDAE · administrador de datos: confirmacion antes de eliminar y supervisores segun la comisaria elegida. */
(function () {
  'use strict';
  document.querySelectorAll('form[data-confirm]').forEach(f => f.addEventListener('submit', e => {
    if (!window.confirm(f.dataset.confirm)) e.preventDefault();
  }));

  const comisaria = document.getElementById('comisariaId'), sup = document.getElementById('supervisorId');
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
