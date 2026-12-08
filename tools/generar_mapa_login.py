"""SIGDAE - genera el mapa de fondo del login como recurso estatico (sin consultas a Internet al cargar).

Entrada: datos/osm/distritos_overpass.json y las provincias de Lima y Callao (datos/osm).
Salida:  sigdae-app/src/main/resources/static/img/mapa-lima.svg  (las dos provincias completas, sin recortes)
Datos de los limites: (c) OpenStreetMap contributors, ODbL.   Uso: python -I herramientas/generar_mapa_login.py
"""
import json, math, os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'geografia'))
from shapely.geometry import shape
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
MOVER = {'Ventanilla': (-14, 22), 'Puente Piedra': (10, -8), 'Comas': (-6, -8), 'San Juan de Lurigancho': (34, 12)}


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
           '<title>Mapa de Lima Metropolitana y el Callao (limites de distritos)</title>'
           '<g fill="rgba(255,255,255,.035)" stroke="#9BD1B8" stroke-width="1" stroke-opacity=".45" stroke-linejoin="round">%s</g>'
           '<path d="%s" fill="none" stroke="#CFE8DB" stroke-width="2.2" stroke-opacity=".9" stroke-linejoin="round"/>'
           '<g fill="#CFE8DB" fill-opacity=".55" font-family="Arial,Helvetica,sans-serif" font-size="13" letter-spacing="1" '
           'text-anchor="middle" font-weight="600">%s</g>'
           '</svg>') % (w, H, ''.join(paths), contorno, ''.join(textos))
    open(os.path.join(OUT, 'img', 'mapa-lima.svg'), 'w', encoding='utf-8').write(svg)
    print('svg:', round(len(svg) / 1024), 'KB | viewBox', w, H, '| etiquetas:', len(textos))


if __name__ == '__main__':
    main()
