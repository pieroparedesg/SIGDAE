"""SIGDAE - genera los sectores organicos de las 109 comisarias a partir de limites de OpenStreetMap (sin tocar la BD).

Datos (c) OpenStreetMap contributors, ODbL. Los limites de sectores son ilustrativos y no oficiales.
Entradas (datos/osm/): distritos_overpass.json, provincia_lima_nominatim.json, provincia_callao_nominatim.json,
                       sectores_y_muestra_actual.tsv (sectores y comisarias actuales; muestra de denuncias).
Salidas (datos/osm/generado/): sectores_109.geojson, comisarias_109.json, informe_calidad.txt, denuncias_muestra.json

Reglas (documentadas en CAMBIOS_UI.md, seccion H.8):
  * Comisarias 1 a 4: Cercado de Lima (1 y 2), Brena (3), San Martin de Porres (4). Las otras 105 se reparten entre los
    47 distritos restantes con peso = raiz cuadrada de la superficie (minimo 1 por distrito, mayor resto).
  * Cada distrito se parte entre sus comisarias y cada region en tantos sectores como ids tenga la comisaria.
  * Calidad: relacion largo/ancho del rectangulo minimo <= MAX_RATIO y area >= MIN_KM2 (o la mitad del reparto igual
    si el distrito es muy pequeno). Se prueban varias particiones y se elige la mejor; lo que no cumpla se informa.
  * Simplificacion: <= 40 vertices por sector; la tolerancia sube por distrito hasta cumplirlo.
Uso: python -I herramientas/geografia/generar_geografia.py
"""
import json, os, random, collections, math
import numpy as np
from scipy.cluster.vq import kmeans2
from shapely.geometry import shape, mapping, Point, LineString, MultiPoint
from shapely.ops import linemerge, polygonize, unary_union, voronoi_diagram

RAIZ = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
OSM = os.path.join(RAIZ, 'datos', 'osm')
SAL = os.path.join(OSM, 'generado')
SEMILLA = 20261207
MAX_V = 40
MAX_RATIO = 3.5
MIN_KM2 = 0.25
MARGEN = 0.00005
KX, KY = 108.9, 110.6   # km por grado en lon/lat a la latitud de Lima


def km2(g):
    return g.area * KX * KY


def ratio(g):
    r = g.minimum_rotated_rectangle
    c = list(r.exterior.coords)
    a = math.hypot((c[1][0] - c[0][0]) * KX, (c[1][1] - c[0][1]) * KY)
    b = math.hypot((c[2][0] - c[1][0]) * KX, (c[2][1] - c[1][1]) * KY)
    lo, hi = min(a, b), max(a, b)
    return hi / lo if lo > 1e-9 else 99.0


def poligono_osm(e):
    ways = [LineString([(p['lon'], p['lat']) for p in m['geometry']])
            for m in e['members'] if m['type'] == 'way' and m['role'] == 'outer']
    return unary_union(list(polygonize(linemerge(ways))))


def muestrear(poly, n, rng):
    x0, y0, x1, y1 = poly.bounds
    out = []
    while len(out) < n:
        p = Point(rng.uniform(x0, x1), rng.uniform(y0, y1))
        if poly.contains(p):
            out.append((p.x, p.y))
    return out


def sin_fragmentos(cel):
    for _ in range(10):
        suelto = False
        for i, g in enumerate(cel):
            if g.geom_type != 'Polygon':
                polis = [q for q in getattr(g, 'geoms', []) if q.geom_type == 'Polygon' and q.area > 0]
                if not polis:
                    continue
                polis.sort(key=lambda q: -q.area)
                cel[i] = polis[0]
                for q in polis[1:]:
                    j = max((j for j in range(len(cel)) if j != i),
                            key=lambda j: q.buffer(1e-7).intersection(cel[j]).length)
                    cel[j] = unary_union([cel[j], q])
                suelto = True
        if not suelto:
            break
    return cel


def particion(region, k, rng_np, rng):
    pts = np.array(muestrear(region, max(600, 120 * k), rng))
    cent, _ = kmeans2(pts, k, minit='++', seed=rng_np % (2**32 - 1))
    if k == 1:
        return [region]
    vor = voronoi_diagram(MultiPoint([tuple(c) for c in cent]), envelope=region.buffer(0.2))
    cel = []
    for c in cent:
        pc = Point(c)
        g = next(v for v in vor.geoms if v.contains(pc))
        cel.append(g.intersection(region))
    return sin_fragmentos(cel)


def penaliza(cels, min_km2):
    """(numero de incumplimientos, peor relacion): menor es mejor."""
    mal = 0
    peor = 0.0
    for g in cels:
        if g.geom_type != 'Polygon' or g.is_empty:
            return (99, 99.0)
        r = ratio(g)
        peor = max(peor, r)
        if r > MAX_RATIO or km2(g) < min_km2:
            mal += 1
    return (mal, peor)


def mejor_particion(region, k, sem, intentos=40):
    rng = random.Random(sem)
    min_km = min(MIN_KM2, 0.5 * km2(region) / k)
    mejor = None
    for t in range(intentos):
        cels = particion(region, k, sem * 1000 + t, rng)
        pen = penaliza(cels, min_km)
        if mejor is None or pen < mejor[0]:
            mejor = (pen, cels)
        if pen[0] == 0 and pen[1] < MAX_RATIO * 0.8:
            break
    return mejor


def verts(g):
    return len(g.exterior.coords) - 1


def main():
    os.makedirs(SAL, exist_ok=True)
    # --- tierra
    tierra = unary_union([shape(json.load(open(os.path.join(OSM, f), encoding='utf-8'))[0]['geojson'])
                          for f in ('provincia_lima_nominatim.json', 'provincia_callao_nominatim.json')])
    # --- distritos
    d = json.load(open(os.path.join(OSM, 'distritos_overpass.json'), encoding='utf-8'))
    dist = {}
    for e in d['elements']:
        p = poligono_osm(e)
        if tierra.contains(p.representative_point()):
            dist[e['tags']['name']] = p
    print('distritos de Lima y Callao:', len(dist))
    # --- sectores y comisarias actuales
    sec_est = {}
    for l in open(os.path.join(OSM, 'sectores_y_muestra_actual.tsv'), encoding='utf-8'):
        p = l.rstrip('\n').split('\t')
        if p[0] == 'S' and p[1] != 'id':
            sec_est[int(p[1])] = int(p[3])
    por_est = collections.defaultdict(list)
    for s, e in sorted(sec_est.items()):
        por_est[e].append(s)
    conteo = collections.Counter()
    for l in open(os.path.join(OSM, 'muestra_conteo_sector.tsv'), encoding='utf-8'):
        a, b = l.split()
        conteo[int(a)] = int(b)
    assert len(por_est) == 109 and len(sec_est) == 400

    # --- asignacion comisaria -> distrito
    DEMO = {1: 'Lima', 2: 'Lima', 3: 'Breña', 4: 'San Martín de Porres'}
    resto = sorted(n for n in dist if n not in set(DEMO.values()))
    peso = {n: math.sqrt(km2(dist[n])) for n in resto}
    tot = sum(peso.values())
    ests = [e for e in sorted(por_est) if e not in DEMO]
    cupo = {n: 1 for n in resto}
    libres = len(ests) - len(resto)
    ideal = {n: peso[n] / tot * len(ests) for n in resto}
    extra = {n: max(0, math.floor(ideal[n]) - 1) for n in resto}
    while sum(extra.values()) > libres:
        extra[max(extra, key=lambda n: extra[n])] -= 1
    for n in resto:
        cupo[n] += extra[n]
    quedan = len(ests) - sum(cupo.values())
    for n in sorted(resto, key=lambda n: -(ideal[n] - cupo[n]))[:max(0, quedan)]:
        cupo[n] += 1
    assert sum(cupo.values()) == len(ests), (sum(cupo.values()), len(ests))
    asig = dict(DEMO)
    it = iter(ests)
    for n in resto:
        for _ in range(cupo[n]):
            asig[next(it)] = n
    est_de = collections.defaultdict(list)
    for e, n in asig.items():
        est_de[n].append(e)

    # --- generacion por distrito
    previos = None
    sectores = {}
    region_de = {}
    for n in sorted(est_de):
        lst = sorted(est_de[n])
        k_sec = sum(len(por_est[e]) for e in lst)
        sem = SEMILLA + sum(map(ord, n))
        tol = 0.00008
        while True:
            poly = dist[n].simplify(tol, preserve_topology=True)
            if previos is not None and poly.intersects(previos):
                poly = poly.difference(previos)
            if poly.geom_type != 'Polygon':
                poly = max(poly.geoms, key=lambda q: q.area)
            # regiones: una por comisaria
            if len(lst) == 1:
                regs = [poly]
            elif n == 'Lima':   # Cercado de Lima: 1 (Alfonso Ugarte) al oeste, 2 (Monserrate) al este
                vor = voronoi_diagram(MultiPoint([(-77.0430, -12.0560), (-77.0290, -12.0520)]), envelope=poly.buffer(0.2))
                regs = sin_fragmentos([next(v for v in vor.geoms if v.contains(Point(pt))).intersection(poly)
                                       for pt in [(-77.0430, -12.0560), (-77.0290, -12.0520)]])
            else:
                pen, regs = mejor_particion(poly, len(lst), sem, 25)
                regs = sorted(regs, key=lambda g: (-round(g.centroid.y, 2), g.centroid.x))
            res = []
            ok = True
            for e, reg in zip(lst, regs):
                ids = sorted(por_est[e])
                pen, cels = mejor_particion(reg, len(ids), sem + e, 40)
                cels = sorted(cels, key=lambda g: (-round(g.centroid.y, 3), g.centroid.x))
                if any(verts(c) > MAX_V for c in cels):
                    ok = False
                    break
                res.append((e, ids, cels, pen))
            if ok:
                break
            tol *= 1.35
        for e, ids, cels, pen in res:
            for sid, g in zip(ids, cels):
                sectores[sid] = (e, n, g, tol)
            region_de[e] = (n, pen)
        previos = poly if previos is None else unary_union([previos, poly])
        # nota: previos recorta solo el solape de distritos vecinos; no se rellenan huecos

    # --- verificacion y salida
    ids = sorted(sectores)
    rep = []
    malos = []
    for sid in ids:
        e, n, g, tol = sectores[sid]
        r = ratio(g)
        a = km2(g)
        fuera_tierra = km2(g.difference(tierra))
        rep.append((sid, e, n, verts(g), round(a, 2), round(r, 2), round(fuera_tierra, 3), g.is_valid))
    solape = 0.0
    from shapely import STRtree
    arbol = STRtree([sectores[i][2] for i in ids])
    for ia, i in enumerate(ids):
        for j in arbol.query(sectores[i][2]):
            if ids[j] > i:
                solape += sectores[i][2].intersection(sectores[ids[j]][2]).area
    lineas = ['sector comisaria distrito vertices km2 largo_ancho km2_fuera_de_tierra valido']
    lineas += [' '.join(map(str, r)) for r in rep]
    lineas.append('')
    lineas.append('sectores: %d | comisarias: %d | distritos usados: %d' % (len(rep), len({r[1] for r in rep}), len({r[2] for r in rep})))
    lineas.append('invalidos: %d | max vertices: %d | solape (grados2): %.3g' % (sum(1 for r in rep if not r[7]), max(r[3] for r in rep), solape))
    lineas.append('incumplen largo/ancho > %.1f: %d | area < %.2f km2: %d' % (MAX_RATIO, sum(1 for r in rep if r[5] > MAX_RATIO), MIN_KM2, sum(1 for r in rep if r[4] < MIN_KM2)))
    lineas.append('area total fuera de tierra (km2): %.2f' % sum(r[6] for r in rep))
    open(os.path.join(SAL, 'informe_calidad.txt'), 'w', encoding='utf-8').write('\n'.join(lineas) + '\n')
    print('\n'.join(lineas[-4:]))

    json.dump({'type': 'FeatureCollection', 'features': [
        {'type': 'Feature', 'properties': {'id': sid, 'comisaria': sectores[sid][0], 'distrito': sectores[sid][1], 'vertices': r[3]},
         'geometry': mapping(sectores[sid][2])} for sid, r in zip(ids, rep)]},
        open(os.path.join(SAL, 'sectores_109.geojson'), 'w', encoding='utf-8'))
    json.dump({str(e): n for e, n in sorted(asig.items())}, open(os.path.join(SAL, 'comisarias_109.json'), 'w', encoding='utf-8'),
              ensure_ascii=False)

    # puntos de la muestra (solo para dibujar): dentro del sector y de tierra, a MARGEN del borde
    rng = random.Random(SEMILLA)
    pts = []
    for sid in ids:
        g = sectores[sid][2].intersection(tierra).buffer(-MARGEN)
        if g.is_empty:
            continue
        if g.geom_type != 'Polygon':
            g = max(g.geoms, key=lambda q: q.area)
        for lon, lat in muestrear(g, conteo.get(sid, 50), rng):
            pts.append([sid, round(lat, 6), round(lon, 6)])
    json.dump(pts, open(os.path.join(SAL, 'denuncias_muestra.json'), 'w'))
    print('puntos de muestra:', len(pts))


if __name__ == '__main__':
    main()
