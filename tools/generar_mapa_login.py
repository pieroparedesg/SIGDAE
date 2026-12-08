"""SIGDAE - genera el mapa de fondo del login como recurso estatico (sin consultas a Internet al cargar).

Entrada: datos/osm/distritos_overpass.json y las provincias de Lima y Callao (datos/osm).
Salida:  sigdae-app/src/main/resources/static/img/mapa-lima.svg  (las dos provincias completas, sin recortes)
         sigdae-app/src/main/resources/static/js/login-puntos.js  (puntos en tierra para las alertas del fondo)
Datos de los limites: (c) OpenStreetMap contributors, ODbL.   Uso: python -I herramientas/generar_mapa_login.py
"""
import json, math, os, random, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'geografia'))
from shapely.geometry import shape, box, Point
from shapely.prepared import prep
from shapely.ops import unary_union
import generar_geografia as G

OUT = os.path.join(G.RAIZ, 'sigdae-app', 'src', 'main', 'resources', 'static')
H = 1000           # alto del viewBox; el ancho sale de la forma real
MARGEN = 8
ETIQUETAS = {'Ancón': 'ANCÓN', 'Carabayllo': 'CARABAYLLO', 'Puente Piedra': 'PUENTE PIEDRA', 'Ventanilla': 'VENTANILLA',
             'Callao': 'CALLAO', 'Comas': 'COMAS', 'San Juan de Lurigancho': 'S. J. DE LURIGANCHO', 'Lurigancho': 'LURIGANCHO',
             'Lima': 'LIMA', 'Ate': 'ATE', 'Cieneguilla': 'CIENEGUILLA', 'Santiago de Surco': 'SURCO',
             'Chorrillos': 'CHORRILLOS', 'Pachacámac': 'PACHACÁMAC', 'Lurín': 'LURÍN', 'Punta Negra': 'PUNTA NEGRA',
             'Pucusana': 'PUCUSANA'}

# desplazamiento (en unidades del viewBox) de las etiquetas que se pisan
MOVER = {'Ventanilla': (-14, 22), 'Puente Piedra': (10, -8), 'Comas': (-6, -8), 'San Juan de Lurigancho': (24, 2),
         'Lurigancho': (22, 8), 'Punta Negra': (-28, 0)}


def poligonos(g):
    return [g] if g.geom_type == 'Polygon' else [q for q in getattr(g, 'geoms', []) if q.geom_type == 'Polygon']


def main():
    tierra = unary_union([shape(json.load(open(os.path.join(G.OSM, f), encoding='utf-8'))[0]['geojson'])
                          for f in ('provincia_lima_nominatim.json', 'provincia_callao_nominatim.json')])
    lon0, lat0, lon1, lat1 = tierra.bounds
    cos = math.cos(math.radians((lat0 + lat1) / 2))
    escala = (H - 2 * MARGEN) / (lat1 - lat0)
    w = round((lon1 - lon0) * cos * escala + 2 * MARGEN)

    def xy(lon, lat):
        return (MARGEN + (lon - lon0) * cos * escala, MARGEN + (lat1 - lat) * escala)

    def trazo(g):
        d = ''
        for q in poligonos(g):
            for r in [q.exterior] + list(q.interiors):
                d += 'M' + 'L'.join('%.1f %.1f' % xy(*c) for c in r.coords) + 'Z'
        return d

    datos = json.load(open(os.path.join(G.OSM, 'distritos_overpass.json'), encoding='utf-8'))
    dist = {}
    for e in datos['elements']:
        p = G.poligono_osm(e)
        if tierra.contains(p.representative_point()):
            dist[e['tags']['name']] = p
    paths, textos = [], []
    for n, p in sorted(dist.items()):
        g = p.simplify(0.0012, preserve_topology=True)
        paths.append('<path d="%s"/>' % trazo(g))
        if n in ETIQUETAS:
            c = g.centroid
            if not g.contains(c):
                c = g.representative_point()
            x, y = xy(c.x, c.y)
            dx, dy = MOVER.get(n, (0, 0))
            textos.append('<text x="%.0f" y="%.0f">%s</text>' % (x + dx, y + dy, ETIQUETAS[n]))
    print('distritos:', len(dist), '| sin etiqueta encontrada:', sorted(set(ETIQUETAS) - set(dist)))
    # el contorno de las dos provincias va mas marcado: es la linea de costa y el limite exterior
    contorno = trazo(tierra.simplify(0.0012, preserve_topology=True))
    svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %d %d">'
           '<title>Mapa de Lima Metropolitana y el Callao (limites de distritos)</title><metadata>Limites de distritos: (c) OpenStreetMap contributors, Open Database License (ODbL) 1.0. https://www.openstreetmap.org/copyright</metadata>'
           '<g fill="#CFE8DB" fill-opacity=".065" stroke="#B9E3CD" stroke-width="1.1" stroke-opacity=".6" stroke-linejoin="round">%s</g>'
           '<path d="%s" fill="none" stroke="#E3F3EA" stroke-width="2.4" stroke-opacity=".9" stroke-linejoin="round"/>'
           '<g fill="#E3F3EA" fill-opacity=".66" font-family="Arial,Helvetica,sans-serif" font-size="14.5" letter-spacing=".8" '
           'text-anchor="middle" font-weight="600">%s</g>'
           '</svg>') % (w, H, ''.join(paths), contorno, ''.join(textos))
    open(os.path.join(OUT, 'img', 'mapa-lima.svg'), 'w', encoding='utf-8').write(svg)
    print('svg:', round(len(svg) / 1024), 'KB | viewBox', w, H, '| etiquetas:', len(textos))

    # puntos de las alertas: dentro de los poligonos de distritos (punto en poligono, algo retirados del borde);
    # dos de cada tres en la zona urbana central
    suelo = prep(unary_union(list(dist.values())).buffer(-0.002))
    azar = random.Random(20261208)
    zonas = [(box(-77.17, -12.20, -76.92, -11.87), 400), (box(lon0, lat0, lon1, lat1), 200)]
    puntos = []
    for zona, cuantos in zonas:
        a, b, c, d = zona.bounds
        n = 0
        while n < cuantos:
            p = Point(azar.uniform(a, c), azar.uniform(b, d))
            if suelo.contains(p):
                puntos.append('[%d,%d]' % xy(p.x, p.y))
                n += 1
    js = ('/* Generado por herramientas/generar_mapa_login.py: puntos en tierra (en unidades del viewBox de mapa-lima.svg)\n'
          '   donde pueden aparecer las alertas del fondo del login. Mapa: (c) OpenStreetMap contributors (ODbL). */\n'
          'window.LOGIN_MAPA = { ancho: %d, alto: %d, puntos: [%s] };\n') % (w, H, ','.join(puntos))
    open(os.path.join(OUT, 'js', 'login-puntos.js'), 'w', encoding='utf-8').write(js)
    print('puntos:', len(puntos))


if __name__ == '__main__':
    main()
