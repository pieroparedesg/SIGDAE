/* Copia de demostración: responde las consultas del mapa del analista con los puntos ficticios guardados. */
(function (raiz) {
  'use strict';
  var MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'set', 'oct', 'nov', 'dic'];

  raiz.ESTATICO_MAPA = function (base, ruta, q) {
    // base: { mods:[{id,codigo,texto}], ests:[{id,codigo,texto,color}], sectores:{id:nombre}, hoy, finCarga,
    //         p:[[id, lat, lon, 'aaaa-mm-dd', 'hh:mm', iEstado, iModalidad, sector]] ordenados de más reciente a más antigua }
    var n = function (k) { return q[k] === undefined || q[k] === '' ? null : q[k]; };
    var iMod = n('modalidad') === null ? null : base.mods.findIndex(function (m) { return String(m.id) === n('modalidad'); });
    var iEst = n('estado') === null ? null : base.ests.findIndex(function (e) { return e.codigo === n('estado'); });
    var desde = n('desde'), hasta = n('hasta'), sector = n('sector') === null ? null : +n('sector');
    var pasa = function (p, sin) {
      return (sin === 'modalidad' || iMod === null || p[6] === iMod) && (sin === 'estado' || iEst === null || p[5] === iEst) &&
        (desde === null || p[3] >= desde) && (hasta === null || p[3] <= hasta) && (sin === 'sector' || sector === null || p[7] === sector);
    };
    var fecha = function (p) { return p[3].slice(8) + '/' + p[3].slice(5, 7) + '/' + p[3].slice(0, 4) + ' ' + p[4]; };
    var conteo = function (lista, indice, valores) {
      var t = valores.map(function () { return 0; });
      lista.forEach(function (p) { t[p[indice]]++; });
      return valores.map(function (v, i) { return { id: v.id, codigo: v.codigo, texto: v.texto, total: t[i] }; });
    };
    var todos = base.p;

    if (ruta === '/resumen') {
      var f = todos.filter(function (p) { return pasa(p); });
      var porSector = {};
      (sector === null ? Object.keys(base.sectores) : [String(sector)]).forEach(function (s) { porSector[s] = 0; });
      f.forEach(function (p) { porSector[p[7]]++; });
      var v = Object.keys(porSector).map(function (s) { return porSector[s]; });
      return {
        total: f.length, primera: f.length ? fecha(f[f.length - 1]) : null, ultima: f.length ? fecha(f[0]) : null,
        sectores: porSector, min: Math.min.apply(null, v), max: Math.max.apply(null, v),
        porModalidad: conteo(todos.filter(function (p) { return pasa(p, 'modalidad'); }), 6, base.mods),
        porEstado: conteo(todos.filter(function (p) { return pasa(p, 'estado'); }), 5, base.ests),
        clases: clases(v, 6)
      };
    }
    if (ruta === '/celdas') {
      var a = +q.minLat, b = +q.minLon, c = +q.maxLat, d = +q.maxLon, paso = (d - b) / +(q.columnas || 14), g = new Map(), total = 0;
      todos.forEach(function (p) {
        if (p[1] < a || p[1] > c || p[2] < b || p[2] > d || !pasa(p)) return;
        var col = Math.trunc((p[2] - b) / paso), fil = Math.trunc((p[1] - a) / paso), k = col + ',' + fil;
        var x = g.get(k);
        if (!x) g.set(k, x = { col: col, fil: fil, lat: 0, lon: 0, total: 0, id: p[0] });
        x.lat += p[1]; x.lon += p[2]; x.total++; x.id = Math.min(x.id, p[0]);
      });
      var celdas = Array.from(g.values()).sort(function (x, y) { return y.total - x.total || x.col - y.col || x.fil - y.fil; }).slice(0, 2500)
        .map(function (x) {
          total += x.total;
          return { lat: x.lat / x.total, lon: x.lon / x.total, total: x.total, id: x.total === 1 ? x.id : null,
                   limites: [a + x.fil * paso, b + x.col * paso, a + (x.fil + 1) * paso, b + (x.col + 1) * paso] };
        });
      return { celdas: celdas, total: total };
    }
    if (ruta === '/celda') {
      var area = todos.filter(function (p) { return p[1] >= +q.minLat && p[1] <= +q.maxLat && p[2] >= +q.minLon && p[2] <= +q.maxLon && pasa(p); });
      return {
        total: area.length,
        porModalidad: conteo(area, 6, base.mods).filter(function (m) { return m.total > 0; }).sort(function (x, y) { return y.total - x.total || x.id - y.id; }),
        denuncias: area.slice(0, 50).map(function (p) {
          var e = base.ests[p[5]], m = base.mods[p[6]];
          return { id: p[0], anio: +p[3].slice(0, 4), fecha: fecha(p), estadoCodigo: e.codigo, estado: e.texto, color: e.color,
                   modalidadCodigo: m.codigo, modalidad: m.texto, sector: base.sectores[p[7]] };
        })
      };
    }
    if (ruta === '/serie') {
      var primera = todos.length ? todos[todos.length - 1][3] : null;
      var h = hasta || base.hoy, ini = desde || primera;
      var mes = function (s) { return +s.slice(0, 4) * 12 + +s.slice(5, 7) - 1; };
      var iso = function (m, dia) { return Math.floor(m / 12) + '-' + String(m % 12 + 1).padStart(2, '0') + '-' + String(dia).padStart(2, '0'); };
      var fin = function (m) { return iso(m, new Date(Date.UTC(Math.floor(m / 12), m % 12 + 1, 0)).getUTCDate()); };
      var minimo = iso(mes(h) - 23, 1);
      if (ini < minimo) ini = minimo;
      var corte = base.finCarga ? new Date(Date.parse(base.finCarga) + 86400000).toISOString().slice(0, 10) : null;
      var puntos = [];
      for (var m = mes(ini); m <= mes(h); m++) {
        var a1 = iso(m, 1), a2 = fin(m), de = a1 < ini ? ini : a1, hh = a2 > h ? h : a2;
        puntos.push({
          mes: MESES[m % 12] + ' ' + String(Math.floor(m / 12)).slice(2),
          total: todos.filter(function (p) { return p[7] === sector && p[3] >= de && p[3] <= hh && (iEst === null || p[5] === iEst) && (iMod === null || p[6] === iMod); }).length,
          completo: a1 >= ini && a2 < h && (!corte || a2 <= corte)
        });
      }
      return { puntos: puntos };
    }
    return null;
  };

  function clases(valores, k) {
    var v = valores.filter(function (x) { return x > 0; }).sort(function (a, b) { return a - b; });
    if (!v.length) return [];
    var cuantil = function (o, p) { var h = (o.length - 1) * p, i = Math.floor(h); return i + 1 < o.length ? o[i] + (h - i) * (o[i + 1] - o[i]) : o[i]; };
    var unicos = function (l) { return l.filter(function (x, i) { return l.indexOf(x) === i; }); };
    var cortes = function (o) { var t = []; for (var i = 1; i <= k; i++) t.push(Math.floor(cuantil(o, i / k))); return unicos(t); };
    var dist = unicos(v), topes;
    if (dist.length <= k) topes = dist;
    else { topes = cortes(v); if (topes.length < 5) topes = cortes(dist); }
    var r = [], i = 0;
    topes.forEach(function (tope) {
      var d = i;
      while (i < v.length && v[i] <= tope) i++;
      if (i > d) r.push({ min: v[d], max: v[i - 1], sectores: i - d });
    });
    return r;
  }
})(typeof window !== 'undefined' ? window : globalThis);
