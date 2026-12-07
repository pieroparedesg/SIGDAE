"""SIGDAE - genera sectores organicos de las comisarias del demo (1 a 4) a partir de limites de OpenStreetMap.

NO toca la base de datos: lee datos/osm/distritos_demo_overpass.json y escribe datos/osm/preview/*.json.
Datos (c) OpenStreetMap contributors, ODbL. Los limites resultantes son ilustrativos y no oficiales.

Uso:  python -I herramientas/geografia/generar_sectores.py
Requiere: shapely >= 2.1, numpy, scipy.
"""
import json, os, random, collections
import numpy as np
from scipy.cluster.vq import kmeans2
from shapely.geometry import LineString, Point, mapping
from shapely.ops import linemerge, polygonize, unary_union, voronoi_diagram
import shapely

RAIZ = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
OSM = os.path.join(RAIZ, 'datos', 'osm')
SALIDA = os.path.join(OSM, 'preview')
SEMILLA = 20261207
MAX_VERTICES = 40
MARGEN = 0.00005            # ~5,5 m: las denuncias no quedan pegadas al borde
# comisaria -> (distrito OSM, ids de sector actuales, punto de la comisaria [lon, lat] aproximado)
DEMO = {
    1: ('Lima', [1, 110, 219, 328], (-77.0430, -12.0560)),   # Alfonso Ugarte  (Cercado de Lima)
    2: ('Lima', [2, 111, 220, 329], (-77.0290, -12.0520)),   # Monserrate      (Cercado de Lima)
    3: ('Breña', [3, 112, 221, 330], (-77.0510, -12.0600)),  # Brena
    4: ('San Martín de Porres', [4, 113, 222, 331], (-77.0680, -11.9980)),  # Condevilla
}


def distrito(e):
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


def partir(region, k, rng):
    """k sectores organicos: k-means sobre puntos de la region + Voronoi recortado a la region."""
    pts = np.array(muestrear(region, 1500, rng))
    cent, _ = kmeans2(pts, k, minit='++', seed=SEMILLA)
    vor = voronoi_diagram(shapely.MultiPoint([tuple(c) for c in cent]), envelope=region.buffer(0.05))
    cel = []
    for c in cent:
        pc = Point(c)
        g = next(v for v in vor.geoms if v.contains(pc))
        cel.append(g.intersection(region))
    return _sin_fragmentos(cel)


def _sin_fragmentos(cel):
    """Cada sector debe ser un solo poligono: los fragmentos sueltos pasan al vecino con el que mas borde comparten."""
    for _ in range(10):
        suelto = False
        for i, g in enumerate(cel):
            if g.geom_type == 'MultiPolygon':
                partes = sorted(g.geoms, key=lambda q: -q.area)
                cel[i] = partes[0]
                for q in partes[1:]:
                    j = max((j for j in range(len(cel)) if j != i),
                            key=lambda j: q.buffer(1e-7).intersection(cel[j]).length if cel[j].geom_type != 'GeometryCollection' else 0)
                    cel[j] = unary_union([cel[j], q])
                suelto = True
        if not suelto:
            break
    return cel


def main():
    os.makedirs(SALIDA, exist_ok=True)
    rng = random.Random(SEMILLA)
    d = json.load(open(os.path.join(OSM, 'distritos_demo_overpass.json'), encoding='utf-8'))
    dist = {e['tags']['name']: distrito(e) for e in d['elements']}
    conteo = collections.Counter()
    for l in open(os.path.join(OSM, 'muestra_conteo_sector.tsv'), encoding='utf-8'):
        a, b = l.split()
        conteo[int(a)] = int(b)

    # 1) region de cada comisaria: Voronoi entre las comisarias del mismo distrito
    region = {}
    por_dist = collections.defaultdict(list)
    for est, (nom, _, pt) in DEMO.items():
        por_dist[nom].append((est, pt))
    for nom, lst in por_dist.items():
        poly = dist[nom]
        if len(lst) == 1:
            region[lst[0][0]] = poly
            continue
        vor = voronoi_diagram(shapely.MultiPoint([pt for _, pt in lst]), envelope=poly.buffer(0.05))
        for est, pt in lst:
            region[est] = next(v for v in vor.geoms if v.contains(Point(pt))).intersection(poly)
        # una region = un solo poligono: los fragmentos sueltos pasan a la otra comisaria del distrito
        reg = _sin_fragmentos([region[e] for e, _ in lst])
        for (e, _), g in zip(lst, reg):
            region[e] = g

    # 2) sectores por comisaria
    sectores = {}   # id -> (est, geom)
    for est, (nom, ids, _) in DEMO.items():
        cel = partir(region[est], len(ids), rng)
        cel.sort(key=lambda g: (-round(g.centroid.y, 3), g.centroid.x))   # norte a sur
        for sid, g in zip(sorted(ids), cel):
            sectores[sid] = (est, g)

    # 3) simplificar con topologia compartida (cobertura), sin pasar de MAX_VERTICES
    ids = sorted(sectores)
    geoms = [sectores[i][1] for i in ids]
    tol = 0.00015
    while True:
        simp = list(shapely.coverage_simplify(geoms, tol))
        if max(len(g.exterior.coords) for g in simp) - 1 <= MAX_VERTICES:
            break
        tol *= 1.25
    for i, g in zip(ids, simp):
        sectores[i] = (sectores[i][0], g)

    # 4) denuncias: dentro de su sector, sobre tierra (el sector ya esta dentro del distrito), lejos del borde
    pts = []
    tierra = unary_union(list(dist.values()))
    for sid in ids:
        est, g = sectores[sid]
        interior = g.intersection(tierra).buffer(-MARGEN)
        n = conteo.get(sid, 50)
        for lon, lat in muestrear(interior, n, rng):
            pts.append({'sector': sid, 'lat': round(lat, 6), 'lon': round(lon, 6)})

    # 5) verificaciones
    rep = []
    for sid in ids:
        est, g = sectores[sid]
        ok = g.is_valid
        dentro = sum(1 for p in pts if p['sector'] == sid and g.contains(Point(p['lon'], p['lat'])))
        tot = sum(1 for p in pts if p['sector'] == sid)
        agua = sum(1 for p in pts if p['sector'] == sid and not tierra.contains(Point(p['lon'], p['lat'])))
        rep.append((sid, est, len(g.exterior.coords) - 1, round(g.area * 111.32 * 108.9, 2), ok, dentro, tot, agua))
    solape = sum(sectores[a][1].intersection(sectores[b][1]).area for a in ids for b in ids if a < b)
    print('tolerancia de simplificacion (grados):', round(tol, 6))
    print('sector comisaria vertices km2 valido denuncias_dentro/total denuncias_en_agua')
    for r in rep:
        print(*r)
    print('area de sectores fuera de tierra (km2, efecto de simplificar):', round(sum(sectores[i][1].difference(tierra).area for i in ids) * 111.32 * 108.9, 3))
    print('solape entre sectores (grados^2):', solape)
    print('sectores sin simplificar -> max vertices:', max(r[2] for r in rep))

    json.dump({'type': 'FeatureCollection', 'features': [
        {'type': 'Feature', 'properties': {'id': sid, 'comisaria': sectores[sid][0], 'vertices': r[2]},
         'geometry': mapping(sectores[sid][1])} for sid, r in zip(ids, rep)]},
        open(os.path.join(SALIDA, 'sectores_1a4.geojson'), 'w', encoding='utf-8'))
    json.dump(pts, open(os.path.join(SALIDA, 'denuncias_1a4.json'), 'w', encoding='utf-8'))
    json.dump({str(e): mapping(g) for e, g in region.items()}, open(os.path.join(SALIDA, 'regiones_1a4.json'), 'w'))


if __name__ == '__main__':
    main()
