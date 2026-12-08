/* Copia de demostración: hace en el navegador lo mínimo que la aplicación pediría al servidor. No envía nada. */
(function () {
  'use strict';
  var RUTAS = window.ESTATICO_RUTAS || {}, DATOS = window.ESTATICO_DATOS || {};
  var RAIZ = new URL('../', document.currentScript.src);
  var pedirArchivo = window.fetch ? window.fetch.bind(window) : null;
  var LISTAS = { '/mesa': 1, '/comisario': 1, '/detective': 1 };
  var POR_PAGINA = 25;

  function partes(ref) {
    var u = new URL(ref, 'http://copia');
    var p = Array.from(u.searchParams).filter(function (x) { return x[1] !== ''; }).sort(function (a, b) { return a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0; });
    var q = new URLSearchParams(p).toString();
    return { camino: u.pathname, p: p, q: new URLSearchParams(p), clave: u.pathname + (q ? '?' + q : '') };
  }

  function destino(ref) {
    if (/^\/($|login|logout)/.test(ref)) return 'index.html';
    var ficha = ref.match(/^\/mesa\/denuncia\/(\d+)$/);
    if (ficha) ref = '/mesa?q=' + ficha[1];            // igual que la redirección de la app
    var x = partes(ref), cola = x.clave.slice(x.camino.length);
    if (LISTAS[x.camino] && x.p.every(function (e) { return /^(estado|q|modalidad|pagina)$/.test(e[0]); })) {
      var tab = x.camino + (x.q.get('estado') ? '?estado=' + x.q.get('estado') : '');
      if (RUTAS[tab]) return RUTAS[tab] + cola;
    }
    if (RUTAS[x.clave]) return RUTAS[x.clave] + cola;
    if (x.camino === '/analista' && x.q.has('sector')) return RUTAS['/analista'] + cola;
    return null;
  }

  /* ---------- avisos de la demostración ---------- */
  var ICONO_INFO = '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/></svg>';
  function avisar(texto) {
    var a = document.getElementById('demo-toast');
    if (!a) {
      a = document.createElement('div');
      a.id = 'demo-toast';
      a.setAttribute('role', 'status');
      a.innerHTML = ICONO_INFO + '<span></span>';
      document.body.appendChild(a);
    }
    a.lastChild.textContent = texto;
    a.classList.add('visible');
    clearTimeout(a.t);
    a.t = setTimeout(function () { a.classList.remove('visible'); }, 3500);
  }
  var NO_GUARDA = 'Demo: esta acción no guarda datos.';
  var NO_ESTA = 'Demo: esa pantalla no está incluida.';

  function ir(ref) {
    var d = destino(ref);
    if (d) location.href = new URL(d, RAIZ).href;
    else avisar(NO_ESTA);
  }

  var CLAVE_AVISO = 'sigdae_demo_aviso';
  function pildora() {
    try { if (sessionStorage.getItem(CLAVE_AVISO)) return; } catch (e) { /* sin almacenamiento */ }
    var caja = document.createElement('div');
    caja.id = 'demo-aviso';
    caja.innerHTML = '<div id="demo-panel" role="dialog" aria-label="Sobre esta demostración" hidden><p>Esta es una copia de demostración de SIGDAE con datos ficticios. Los formularios no guardan información ni ejecutan las reglas de la base de datos. Proyecto académico UNMSM-FISI, sin vínculo oficial con la Policía Nacional del Perú.</p>' +
      '<button type="button" id="demo-cerrar">Cerrar aviso</button></div>' +
      '<button type="button" id="demo-pildora" aria-expanded="false" aria-controls="demo-panel">' + ICONO_INFO + '<span>Demo con datos ficticios</span></button>';
    document.body.appendChild(caja);
    var boton = caja.querySelector('#demo-pildora'), panel = caja.querySelector('#demo-panel');
    var abrir = function (si) { panel.hidden = !si; boton.setAttribute('aria-expanded', String(si)); };
    boton.addEventListener('click', function (e) { e.stopPropagation(); abrir(panel.hidden); colocar(); });
    caja.addEventListener('click', function (e) { e.stopPropagation(); });
    caja.querySelector('#demo-cerrar').addEventListener('click', function () {
      try { sessionStorage.setItem(CLAVE_AVISO, '1'); } catch (e) { /* sin almacenamiento */ }
      clearInterval(reloj);
      caja.remove();
    });
    document.addEventListener('keydown', function (e) { if (e.key === 'Escape') abrir(false); });

    /* La píldora sube lo necesario para no tapar botones, enlaces, controles del mapa ni el pie. */
    var OBSTACULOS = 'a[href], button, input, select, textarea, summary, label, .leaflet-control, .pie, .pie-t, .pie-osm';
    function colocar() {
      if (!caja.isConnected || !panel.hidden) return;
      var alto = window.innerHeight, ancho = document.documentElement.clientWidth;
      var lista = Array.from(document.querySelectorAll(OBSTACULOS)).filter(function (el) { return !caja.contains(el); })
        .map(function (el) { return el.getBoundingClientRect(); })
        .filter(function (r) { return r.width && r.height && r.bottom > 0 && r.top < alto; });
      caja.classList.remove('oculta');
      for (var chica = 0; chica < 2; chica++) {
        caja.classList.toggle('chica', chica === 1);
        var w = boton.offsetWidth, h = boton.offsetHeight;
        for (var base = 12; base < alto * 0.4; base += 12) {
          for (var lado = 12; lado <= 252; lado += 40) {
            var der = ancho - lado, abajo = alto - base;
            var choca = lista.some(function (r) { return r.right > der - w - 4 && r.left < der + 4 && r.bottom > abajo - h - 4 && r.top < abajo + 4; });
            if (!choca) { caja.style.bottom = base + 'px'; caja.style.right = lado + 'px'; return; }
          }
        }
      }
      caja.classList.add('oculta');                         // no hay hueco: vuelve al desplazarse
    }
    var reloj = setInterval(colocar, 600);
    window.addEventListener('scroll', colocar, { passive: true });
    window.addEventListener('resize', colocar);
    colocar();
  }

  /* ---------- peticiones que hacen los guiones de la app ---------- */
  function respuesta(cuerpo, tipo, estado) {
    return Promise.resolve(new Response(cuerpo, { status: estado || 200, headers: { 'Content-Type': tipo } }));
  }
  window.fetch = function (entrada, op) {
    var ref = typeof entrada === 'string' ? entrada : entrada.url || String(entrada);
    if (op && op.method && op.method.toUpperCase() !== 'GET') { avisar(NO_GUARDA); return Promise.resolve(new Response(null, { status: 204 })); }
    var u = new URL(ref, location.href);
    var camino = u.protocol === 'file:' ? ref : u.pathname + u.search;
    var m = camino.match(/\/analista\/api(\/(?:resumen|celdas|celda|serie))(\?.*)?$/);
    if (m && window.ESTATICO_PUNTOS) {
      var q = {};
      new URLSearchParams(m[2] || '').forEach(function (v, k) { q[k] = v; });
      return respuesta(JSON.stringify(window.ESTATICO_MAPA(window.ESTATICO_PUNTOS, m[1], q)), 'application/json');
    }
    var x = partes(camino);
    if (DATOS[x.clave] !== undefined) return respuesta(DATOS[x.clave], x.camino.indexOf('/api/') >= 0 ? 'application/json' : 'text/html; charset=utf-8');
    var d = x.camino.indexOf('/api/') < 0 && destino(x.clave);
    if (d && pedirArchivo) return pedirArchivo(new URL(d, RAIZ).href);
    if (x.camino.indexOf('/api/') >= 0) return respuesta(JSON.stringify({ error: NO_ESTA }), 'application/json', 404);
    avisar(NO_ESTA);
    return respuesta('', 'text/html', 404);
  };
  if (navigator.sendBeacon) navigator.sendBeacon = function () { return false; };

  /* ---------- formularios: la validación de la app corre igual; lo que iría al servidor no sale ---------- */
  var CUENTAS = { mesa01: 'mesa', comisario01: 'comisario', detective01: 'detective', analista01: 'analista', admin01: 'admin' };
  var CLAVE_ERROR = 'sigdae_demo_rechazo';
  var pulsado = null;

  function manejar(f) {
    if (f.id === 'f-login') {
      var usr = f.querySelector('#usr').value.trim().toLowerCase();
      if (CUENTAS[usr]) { location.href = new URL(CUENTAS[usr] + '/inicio.html', RAIZ).href; return; }
      try { sessionStorage.setItem(CLAVE_ERROR, f.querySelector('#usr').value.trim()); } catch (e) { /* sin almacenamiento */ }
      location.reload();
      return;
    }
    if (f.hasAttribute('data-salir')) { location.href = new URL('index.html', RAIZ).href; return; }
    var ruta = f.getAttribute('data-get');
    if (ruta !== null) {
      var q = new URLSearchParams();
      new FormData(f).forEach(function (v, k) { if (v !== '') q.append(k, v); });
      ir((ruta || String(window.ESTATICO_RUTA).split('?')[0]) + (q.toString() ? '?' + q : ''));
      return;
    }
    avisar(NO_GUARDA);
    if (pulsado && pulsado.form === f) {                     // la app deja el botón en «Enviando…»
      var p = pulsado;
      setTimeout(function () { p.boton.disabled = false; p.boton.innerHTML = p.html; }, 0);
    }
  }
  window.addEventListener('click', function (e) {
    var b = e.target.closest && e.target.closest('button, input[type=submit]');
    if (b && b.form) pulsado = { form: b.form, boton: b, html: b.innerHTML };
    else if (b && b.closest('.modal-f form, [role=dialog]')) {
      var f = b.closest('.modal-f, [role=dialog]').querySelector('form');
      if (b.hasAttribute('data-si')) pulsado = { form: f, boton: b, html: b.innerHTML };
    }
  }, true);
  document.addEventListener('submit', function (e) {
    if (e.defaultPrevented) return;
    e.preventDefault();
    manejar(e.target);
  });
  HTMLFormElement.prototype.submit = function () { manejar(this); };

  /* ---------- enlaces que arman los guiones (empiezan con «/») y los que no se guardaron ---------- */
  window.addEventListener('click', function (e) {
    var a = e.target.closest && e.target.closest('a');
    if (!a) return;
    if (a.hasAttribute('data-sin-copia')) { e.preventDefault(); e.stopImmediatePropagation(); avisar(NO_ESTA); return; }
    var ref = a.getAttribute('href') || a.getAttribute('xlink:href') || '';
    if (ref.charAt(0) === '/' && ref.charAt(1) !== '/') { e.preventDefault(); ir(ref); }
  }, true);

  /* ---------- bandejas: filtrar, buscar y paginar las filas guardadas ---------- */
  function plano(s) { return String(s).normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().replace(/\s+/g, ' ').trim(); }
  function miles(n) { return n.toLocaleString('en-US'); }
  function bandeja() {
    var filas = window.ESTATICO_FILAS, aqui = new URLSearchParams(location.search);
    var camino = String(window.ESTATICO_RUTA || '').split('?')[0];
    var form = document.getElementById('f-bandeja');
    if (!filas || !form || !LISTAS[camino]) return;
    var q = aqui.get('q') || '', mod = aqui.get('modalidad') || '', pag = +aqui.get('pagina') || 1;
    if (!q && !mod && pag === 1) return;
    var tab = new URLSearchParams(String(window.ESTATICO_RUTA).split('?')[1] || '').get('estado') || '';
    var det = camino === '/detective', caja = form.closest('section');
    var sel = form.querySelector('select[name=modalidad]'), entrada = form.querySelector('input[name=q]');
    entrada.value = q;
    sel.value = mod;
    var texto = mod && sel.selectedOptions[0] ? plano(sel.selectedOptions[0].textContent) : '';
    var molde = document.createElement('tbody');
    var lista = (filas[tab] || []).filter(function (h) {
      molde.innerHTML = h;
      var t = plano(molde.textContent);
      return (!texto || t.indexOf(texto) >= 0) && (!q || t.indexOf(plano(q)) >= 0);
    });
    var total = lista.length, paginas = Math.max(1, Math.ceil(total / POR_PAGINA));
    pag = Math.min(Math.max(1, pag), paginas);
    var ver = lista.slice((pag - 1) * POR_PAGINA, pag * POR_PAGINA);
    var nombre = det ? 'caso' : 'denuncia';
    var cnt = form.querySelector('.cnt');
    if (cnt) cnt.textContent = miles(total) + ' ' + nombre + (total === 1 ? '' : 's');
    var cuerpo = caja.querySelector('tbody'), tabla = cuerpo && cuerpo.closest('.tw'), vacio = caja.querySelector('.vacio');
    if (cuerpo && total) cuerpo.innerHTML = ver.join('');
    if (!total) {
      var v = document.createElement('div');
      v.className = 'vacio';
      var T = { '/mesa': ['estado_sin_resultados', 'No hay denuncias con estos filtros', 'Cambie la etapa o busque por el número completo de la denuncia.', 'index.html', 'Ver todas'],
                '/comisario': ['estado_todo_al_dia', 'No hay denuncias con estos filtros', 'Cambie de pestaña o busque por el número completo de la denuncia.', 'index_estado-ALL.html?estado=ALL', 'Ver todas'],
                '/detective': ['estado_sin_resultados', 'No hay casos con estos filtros', 'Cambie la vista o la búsqueda.', 'index.html', 'Ver casos activos'] }[camino];
      v.innerHTML = '<img src="../ilustraciones/' + T[0] + '.svg" alt="" width="120" height="100"><b>' + T[1] + '</b><p>' + T[2] + '</p><a class="btn btn-s" href="' + T[3] + '">' + T[4] + '</a>' +
        (camino === '/mesa' ? '<div><span class="sello"><img src="../img/emblema.png" alt="" width="16" height="20">SIGDAE · Policía Nacional del Perú</span></div>' : '');
      if (tabla) tabla.replaceWith(v);
      else if (vacio) vacio.replaceWith(v);
    }
    var pie = caja.querySelector('.pie-t');
    var enlace = function (n, t) {
      var p = new URLSearchParams();
      if (tab) p.set('estado', tab);
      if (q) p.set('q', q);
      if (mod) p.set('modalidad', mod);
      p.set('pagina', n);
      return '<a class="btn btn-s btn-ch" href="' + location.pathname.split('/').pop() + '?' + p + '">' + t + '</a>';
    };
    pie.innerHTML = '<span>' + (total ? 'Mostrando ' + ((pag - 1) * POR_PAGINA + 1) + '–' + ((pag - 1) * POR_PAGINA + ver.length) + ' de ' + miles(total) + ' ' + nombre + 's' : 'Sin resultados') + '</span>' +
      (paginas > 1 ? '<span class="pag-nav"><span>Página <span>' + pag + '</span> de <span>' + paginas + '</span></span>' + (pag > 1 ? enlace(pag - 1, 'Anterior') : '') + (pag < paginas ? enlace(pag + 1, 'Siguiente') : '') + '</span>'
        : '<span>Pulse <b>/</b> para buscar · clic en el número para ver el detalle</span>');
  }

  /* ---------- arranque ---------- */
  function rechazo() {
    var m = document.getElementById('msg-login');
    if (!m) return;
    var usr = null;
    try { usr = sessionStorage.getItem(CLAVE_ERROR); sessionStorage.removeItem(CLAVE_ERROR); } catch (e) { /* sin almacenamiento */ }
    if (usr === null) return;
    m.className = 'aviso mal';
    m.innerHTML = '<svg class="i s16" aria-hidden="true"><use href="#i-circle-alert"/></svg><span>Usuario o contraseña incorrectos. Verifique los datos e intente nuevamente.</span>';
    document.getElementById('usr').value = usr;
  }
  rechazo();                                                  // en la portada este guion va antes de login.js
  function listo() { bandeja(); pildora(); }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', listo);
  else listo();
})();
