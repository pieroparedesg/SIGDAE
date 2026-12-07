"""SIGDAE - genera el mapa de fondo del login como recurso estatico (sin consultas a Internet al cargar).

Entrada: datos/osm/distritos_overpass.json y las provincias de Lima y Callao (datos/osm).
Salida:  sigdae-app/src/main/resources/static/img/mapa-lima.svg  y  static/js/login-puntos.js
Datos de los limites: (c) OpenStreetMap contributors, ODbL.   Uso: python -I herramientas/generar_mapa_login.py
"""
import json, math, os, random, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'geografia'))
from shapely.geometry import shape, box, Point
from shapely.ops import unary_union
import generar_geografia as G

OUT = os.path.join(G.RAIZ, 'sigdae-app', 'src', 'main', 'resources', 'static')
LON0, LON1, LAT0, LAT1 = -77.24, -76.76, -12.17, -11.90
COS = math.cos(math.radians(12.03))
W = 1600
H = round(W * (LAT1 - LAT0) / ((LON1 - LON0) * COS))
PRINCIPALES = {'Lima': 'CERCADO DE LIMA', 'San Mart\u00edn de Porres': 'SAN MART\u00cdN DE PORRES', 'Callao': 'CALLAO',
               'R\u00edmac': 'R\u00cdMAC', 'La Victoria': 'LA VICTORIA', 'Miraflores': 'MIRAFLORES', 'San Isidro': 'SAN ISIDRO',
               'Santiago de Surco': 'SURCO', 'San Juan de Lurigancho': 'SAN JUAN DE LURIGANCHO', 'Ate': 'ATE',
               'Comas': 'COMAS', 'Los Olivos': 'LOS OLIVOS', 'San Miguel': 'SAN MIGUEL', 'Chorrillos': 'CHORRILLOS',
               'Villa El Salvador': 'VILLA EL SALVADOR', 'Villa Mar\u00eda del Triunfo': 'VILLA MAR\u00cdA DEL TRIUNFO',
               'San Juan de Miraflores': 'SAN JUAN DE MIRAFLORES', 'Carabayllo': 'CARABAYLLO', 'Independencia': 'INDEPENDENCIA',
               'Lurigancho': 'LURIGANCHO', 'La Molina': 'LA MOLINA', 'Puente Piedra': 'PUENTE PIEDRA', 'Ventanilla': 'VENTANILLA',
               'Santa Anita': 'SANTA ANITA', 'El Agustino': 'EL AGUSTINO', 'Bre\u00f1a': 'BRE\u00d1A'}


def xy(lon, lat):
    return ((lon - LON0) / (LON1 - LON0) * W, (LAT1 - lat) / (LAT1 - LAT0) * H)


def main():
    tierra = unary_union([shape(json.load(open(os.path.join(G.OSM, f), encoding='utf-8'))[0]['geojson'])
                          for f in ('provincia_lima_nominatim.json', 'provincia_callao_nominatim.json')])
    d = json.load(open(os.path.join(G.OSM, 'distritos_overpass.json'), encoding='utf-8'))
    marco = box(LON0, LAT0, LON1, LAT1)
    dist = {}
    for e in d['elements']:
        p = G.poligono_osm(e)
        if tierra.contains(p.representative_point()) and p.intersects(marco):
            dist[e['tags']['name']] = p
    paths, textos = [], []
    for n, p in sorted(dist.items()):
        g = p.simplify(0.0009, preserve_topology=True).intersection(marco)
        polis = [g] if g.geom_type == 'Polygon' else [q for q in getattr(g, 'geoms', []) if q.geom_type == 'Polygon']
        dd = ''
        for q in polis:
            rings = [q.exterior] + list(q.interiors)
            for r in rings:
                pts = [xy(*c) for c in r.coords]
                dd += 'M' + 'L'.join('%.1f %.1f' % pt for pt in pts) + 'Z'
        paths.append('<path d="%s"/>' % dd)
        if n in PRINCIPALES and not g.is_empty:
            c = g.representative_point() if g.area < 0.0002 else g.centroid
            if not g.contains(c):
                c = g.representative_point()
            x, y = xy(c.x, c.y)
            textos.append('<text x="%.0f" y="%.0f">%s</text>' % (x, y, PRINCIPALES[n]))
    svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %d %d" preserveAspectRatio="xMidYMid slice">'
           '<title>Mapa de Lima y Callao (limites de distritos)</title>'
           '<g fill="rgba(255,255,255,.025)" stroke="#9BD1B8" stroke-width=".9" stroke-opacity=".42" stroke-linejoin="round">%s</g>'
           '<g fill="#CFE8DB" fill-opacity=".22" font-family="Arial,Helvetica,sans-serif" font-size="12" letter-spacing="1.4" '
           'text-anchor="middle" font-weight="600">%s</g>'
           '</svg>') % (W, H, ''.join(paths), ''.join(textos))
    os.makedirs(os.path.join(OUT, 'img'), exist_ok=True)
    open(os.path.join(OUT, 'img', 'mapa-lima.svg'), 'w', encoding='utf-8').write(svg)
    # puntos candidatos para las luces: dentro de tierra, concentrados en el centro urbano
    rng = random.Random(20261207)
    cen = box(-77.16, -12.13, -76.92, -11.93).intersection(tierra)
    pts = []
    while len(pts) < 70:
        p = Point(rng.uniform(-77.16, -76.92), rng.uniform(-12.13, -11.93))
        if cen.contains(p):
            x, y = xy(p.x, p.y)
            pts.append('[%d,%d]' % (x, y))
    js = ('/* Generado por herramientas/generar_mapa_login.py: puntos (en unidades del viewBox de mapa-lima.svg) donde pueden\n'
          '   aparecer las luces del fondo del login. Mapa: (c) OpenStreetMap contributors (ODbL). */\n'
          'window.LOGIN_MAPA = { ancho: %d, alto: %d, puntos: [%s] };\n') % (W, H, ','.join(pts))
    open(os.path.join(OUT, 'js', 'login-puntos.js'), 'w', encoding='utf-8').write(js)
    print('distritos:', len(dist), '| svg:', round(len(svg) / 1024), 'KB | viewBox', W, H, '| etiquetas:', len(textos))


if __name__ == '__main__':
    main()
