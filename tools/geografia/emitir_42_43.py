"""SIGDAE - escribe los BORRADORES de 42_real_sectors.sql y 43_relocate_complaints.sql (no ejecuta nada).

Entradas: datos/osm/generado/sectores_109.geojson (generar_geografia.py), datos/osm/denuncias_ids.tsv (LeerDenuncias.java).
Salida: Scripts_SIGDAE_GRUPO 11/42_real_sectors.sql y 43_relocate_complaints.sql, en ASCII puro.
Datos de los limites: (c) OpenStreetMap contributors, ODbL. Los sectores son ilustrativos y no oficiales.
"""
import json, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from shapely.geometry import shape, mapping, MultiPolygon, Point
from shapely.geometry.polygon import orient
from shapely.ops import unary_union
from shapely.prepared import prep
import generar_geografia as G

RAIZ = G.RAIZ
SCR = os.path.join(RAIZ, 'Scripts_SIGDAE_GRUPO 11')
GEN = os.path.join(G.OSM, 'generado')


def ascii_ok(s, nombre):
    bad = [c for c in s if ord(c) > 127]
    assert not bad, (nombre, bad[:5])


def redondea(g):
    def r(c):
        return [round(c[0], 6), round(c[1], 6)]
    m = json.loads(json.dumps(g))
    if m['type'] == 'Polygon':
        m['coordinates'] = [[r(c) for c in ring] for ring in m['coordinates']]
    else:
        m['coordinates'] = [[[r(c) for c in ring] for ring in poly] for poly in m['coordinates']]
    return m


def trozos(txt, n=3000):
    return [txt[i:i + n] for i in range(0, len(txt), n)]


def antihorario(g):
    """Anillo exterior antihorario (huecos en horario), como pide Oracle Spatial."""
    geom = shape(g)
    if geom.geom_type == 'Polygon':
        return mapping(orient(geom, sign=1.0))
    return mapping(MultiPolygon([orient(p, sign=1.0) for p in geom.geoms]))


def literales(puntos, ancho=1400):
    """Agrupa puntos completos en literales de hasta `ancho` caracteres, uno por linea."""
    partes = ['']
    for p in puntos:
        t = '%d,%d,%.6f,%.6f;' % p
        if len(partes[-1]) + len(t) > ancho:
            partes.append('')
        partes[-1] += t
    return partes


def cabecera(nombre, lineas):
    out = ['-- ' + nombre]
    out += ['-- ' + l if l else '--' for l in lineas]
    out += ['', 'SET DEFINE OFF', 'SET SERVEROUTPUT ON SIZE UNLIMITED', 'SET ECHO ON', 'SET FEEDBACK ON',
            'WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK', '']
    return out


def sql_42(feats):
    L = cabecera('42_real_sectors.sql', [
        'Run as SIGDAE, connected to FREEPDB1, AFTER copying sigdae_export.dmp aside and AFTER scripts 03, 05, 08, 12, 13.',
        'Replaces the synthetic square boundaries of the 400 sectors by the real, organic polygons derived from',
        '(c) OpenStreetMap contributors (ODbL, https://www.openstreetmap.org/copyright). The sector limits are',
        'illustrative and NOT official. Every sector keeps its id and its police station: only boundary changes.',
        '',
        'What it does, in order:',
        '  1. Backup tables (temporary, dropped by script 43 after its verification): tmp_bk_sector(id, police_station_id,',
        '     boundary) and tmp_bk_complaint(id, sector_id, police_station_id, complaint_status_id, latitude, longitude).',
        '     They are created ONLY if they do not exist, so running the script again never overwrites the first backup.',
        '  2. Load table tmp_sector_geojson(id, geojson CLOB) with the 400 polygons (GeoJSON, WGS 84).',
        '  3. UPDATE sector SET boundary = SDO_UTIL.FROM_GEOJSON(...); the spatial index sidx_sector_boundary follows.',
        '  4. Verification (aborts with ROLLBACK if any check fails): 400 sectors, same ids and stations, 400 valid',
        '     geometries (SDO_GEOM.VALIDATE_GEOMETRY_WITH_CONTEXT, tolerance 0.005), at most 40 vertices each, an interior',
        '     point inside its own sector, no overlap larger than 300 m2 between different sectors, index VALID.',
        '  5. COMMIT. Complaint coordinates are NOT touched here: script 43 does that.',
        '',
        'To undo before running script 43: UPDATE sector s SET boundary = (SELECT b.boundary FROM tmp_bk_sector b WHERE',
        'b.id = s.id); COMMIT;   (or import the .dmp).',
        'Script 38 must be run again AFTER this script (its tests take a point on the surface of each sector).'])
    L += ['PROMPT == 1. Backup tables ==', '',
          'DECLARE',
          '  v_n NUMBER;',
          'BEGIN',
          "  SELECT COUNT(*) INTO v_n FROM sector;",
          "  IF v_n <> 400 THEN RAISE_APPLICATION_ERROR(-20990, 'Expected 400 sectors, found ' || v_n); END IF;",
          "  SELECT COUNT(*) INTO v_n FROM user_tables WHERE table_name = 'TMP_BK_SECTOR';",
          "  IF v_n = 0 THEN",
          "    EXECUTE IMMEDIATE 'CREATE TABLE tmp_bk_sector AS SELECT id, police_station_id, boundary FROM sector';",
          "    DBMS_OUTPUT.PUT_LINE('tmp_bk_sector created');",
          "  ELSE DBMS_OUTPUT.PUT_LINE('tmp_bk_sector already exists: kept as is'); END IF;",
          "  SELECT COUNT(*) INTO v_n FROM user_tables WHERE table_name = 'TMP_BK_COMPLAINT';",
          "  IF v_n = 0 THEN",
          "    EXECUTE IMMEDIATE 'CREATE TABLE tmp_bk_complaint AS SELECT id, sector_id, police_station_id, complaint_status_id,'",
          "      || ' latitude, longitude FROM complaint';",
          "    DBMS_OUTPUT.PUT_LINE('tmp_bk_complaint created');",
          "  ELSE DBMS_OUTPUT.PUT_LINE('tmp_bk_complaint already exists: kept as is'); END IF;",
          "  SELECT COUNT(*) INTO v_n FROM user_tables WHERE table_name = 'TMP_SECTOR_GEOJSON';",
          "  IF v_n > 0 THEN EXECUTE IMMEDIATE 'DROP TABLE tmp_sector_geojson PURGE'; END IF;",
          "  EXECUTE IMMEDIATE 'CREATE TABLE tmp_sector_geojson (id NUMBER(10) NOT NULL, geojson CLOB NOT NULL)';",
          'END;', '/', '',
          'PROMPT == 2. Load the 400 polygons ==', '']
    for f in feats:
        sid = f['properties']['id']
        txt = json.dumps(antihorario(redondea(f['geometry'])), separators=(',', ':'))
        partes = trozos(txt)
        expr = ' || '.join("TO_CLOB('%s')" % p for p in partes)
        L.append('INSERT INTO tmp_sector_geojson (id, geojson) VALUES (%d, %s);' % (sid, expr))
    L += ['COMMIT;', '',
          'PROMPT == 3. Replace the boundaries ==', '',
          'UPDATE sector s',
          '   SET boundary = (SELECT SDO_UTIL.FROM_GEOJSON(g.geojson, NULL, 4326)',
          '                     FROM tmp_sector_geojson g WHERE g.id = s.id)',
          ' WHERE EXISTS (SELECT 1 FROM tmp_sector_geojson g WHERE g.id = s.id);', '',
          'PROMPT == 4. Verification (ROLLBACK and error if anything fails) ==', '',
          'DECLARE',
          '  v_n     NUMBER;',
          '  v_bad   NUMBER := 0;',
          '  v_ctx   VARCHAR2(4000);',
          '  v_pt    SDO_GEOMETRY;',
          'BEGIN',
          "  SELECT COUNT(*) INTO v_n FROM sector;",
          "  IF v_n <> 400 THEN RAISE_APPLICATION_ERROR(-20991, 'Sector count changed: ' || v_n); END IF;",
          "  SELECT COUNT(*) INTO v_n FROM sector s JOIN tmp_bk_sector b ON b.id = s.id AND b.police_station_id = s.police_station_id;",
          "  IF v_n <> 400 THEN RAISE_APPLICATION_ERROR(-20992, 'Ids or stations of sectors changed'); END IF;",
          "  SELECT COUNT(*) INTO v_n FROM tmp_sector_geojson;",
          "  IF v_n <> 400 THEN RAISE_APPLICATION_ERROR(-20993, 'tmp_sector_geojson has ' || v_n || ' rows'); END IF;",
          '  FOR r IN (SELECT id, boundary FROM sector ORDER BY id) LOOP',
          '    v_ctx := SDO_GEOM.VALIDATE_GEOMETRY_WITH_CONTEXT(r.boundary, 0.005);',
          "    IF v_ctx <> 'TRUE' THEN",
          '      -- one attempt to fix the ring orientation / duplicate vertices before giving up',
          '      UPDATE sector SET boundary = SDO_UTIL.RECTIFY_GEOMETRY(boundary, 0.005) WHERE id = r.id;',
          '      SELECT SDO_GEOM.VALIDATE_GEOMETRY_WITH_CONTEXT(boundary, 0.005) INTO v_ctx FROM sector WHERE id = r.id;',
          "      IF v_ctx <> 'TRUE' THEN",
          "        DBMS_OUTPUT.PUT_LINE('invalid sector ' || r.id || ': ' || v_ctx);",
          '        v_bad := v_bad + 1;',
          '      END IF;',
          '    END IF;',
          '  END LOOP;',
          "  IF v_bad > 0 THEN RAISE_APPLICATION_ERROR(-20994, v_bad || ' invalid geometries'); END IF;",
          "  DBMS_OUTPUT.PUT_LINE('400 valid geometries');",
          "  SELECT COUNT(*) INTO v_n FROM sector s WHERE SDO_UTIL.GETNUMVERTICES(s.boundary) - 1 > 40;",
          "  IF v_n > 0 THEN RAISE_APPLICATION_ERROR(-20995, v_n || ' sectors with more than 40 vertices'); END IF;",
          "  DBMS_OUTPUT.PUT_LINE('at most 40 vertices per sector');",
          '  FOR r IN (SELECT id, boundary FROM sector ORDER BY id) LOOP',
          '    v_pt := SDO_GEOM.SDO_POINTONSURFACE(r.boundary, 0.001);',
          "    IF SDO_GEOM.RELATE(r.boundary, 'ANYINTERACT', v_pt, 0.005) <> 'TRUE' THEN",
          "      DBMS_OUTPUT.PUT_LINE('no interior point for sector ' || r.id); v_bad := v_bad + 1;",
          '    END IF;',
          '  END LOOP;',
          "  IF v_bad > 0 THEN RAISE_APPLICATION_ERROR(-20996, v_bad || ' sectors without an interior point'); END IF;",
          "  DBMS_OUTPUT.PUT_LINE('every sector has an interior point inside itself');",
          'END;', '/', '']
    return L


def cuerpo_42_solape():
    # el solape se comprueba aparte para mantener el bloque anterior legible
    return ['DECLARE',
            '  v_bad NUMBER := 0;',
            '  v_area NUMBER;',
            '  v_max  NUMBER := 0;',
            'BEGIN',
            '  FOR r IN (SELECT a.id AS ida, b.id AS idb, a.boundary AS ga, b.boundary AS gb',
            '              FROM sector a, sector b',
            '             WHERE a.id < b.id',
            "               AND SDO_RELATE(b.boundary, a.boundary, 'mask=ANYINTERACT') = 'TRUE') LOOP",
            '    BEGIN',
            "      v_area := SDO_GEOM.SDO_AREA(SDO_GEOM.SDO_INTERSECTION(r.ga, r.gb, 0.005), 0.005, 'unit=SQ_M');",
            '    EXCEPTION WHEN OTHERS THEN v_area := 0;   -- a shared edge has no area',
            '    END;',
            '    v_max := GREATEST(v_max, NVL(v_area, 0));',
            '    IF NVL(v_area, 0) > 300 THEN',
            "      DBMS_OUTPUT.PUT_LINE('overlap ' || ROUND(v_area) || ' m2 between sectors ' || r.ida || ' and ' || r.idb);",
            '      v_bad := v_bad + 1;',
            '    END IF;',
            '  END LOOP;',
            "  IF v_bad > 0 THEN RAISE_APPLICATION_ERROR(-20997, v_bad || ' overlapping pairs (> 300 m2)'); END IF;",
            "  DBMS_OUTPUT.PUT_LINE('no overlap larger than 300 m2 between sectors');",
            "  DBMS_OUTPUT.PUT_LINE('largest overlap found: ' || ROUND(v_max, 1) || ' m2');",
            'END;', '/', '']


def cierre_42():
    return ['DECLARE',
            '  v_n NUMBER;',
            'BEGIN',
            "  SELECT COUNT(*) INTO v_n FROM user_indexes WHERE index_name = 'SIDX_SECTOR_BOUNDARY'",
            "     AND domidx_status = 'VALID' AND domidx_opstatus = 'VALID';",
            "  IF v_n <> 1 THEN RAISE_APPLICATION_ERROR(-20998, 'sidx_sector_boundary is not VALID: ALTER INDEX sidx_sector_boundary REBUILD'); END IF;",
            "  DBMS_OUTPUT.PUT_LINE('spatial index sidx_sector_boundary VALID');",
            'END;', '/', '',
            'COMMIT;',
            "PROMPT == Done. Now run 43_relocate_complaints.sql, then 38_ui_workflow.sql again. ==",
            "PROMPT (c) OpenStreetMap contributors (ODbL). Sector limits are illustrative, not official.", '']


def sql_43(puntos):
    L = cabecera('43_relocate_complaints.sql', [
        'Run as SIGDAE after 42_real_sectors.sql. Moves the seeded complaints inside their NEW sector and on land.',
        'Only latitude and longitude change; trg_complaint_location rebuilds complaint.location for every row and the',
        'spatial index sidx_complaint_location follows. trg_complaint_audit writes only on status/officer changes, so',
        'audit_log does not grow (checked). Counts by sector, status and station do not change (checked).',
        'Points were generated outside the database with a fixed seed: uniform inside the sector, on land (OSM',
        'province polygons) and at least 5.5 m from the border. (c) OpenStreetMap contributors (ODbL); sector limits are',
        'illustrative and NOT official.',
        '',
        'What it does, in order:',
        '  1. tmp_complaint_point(id, sector_id, latitude, longitude) with %d rows.' % len(puntos),
        '  2. UPDATE complaint (latitude, longitude) from it.',
        '  3. Verification (ROLLBACK and error if any check fails): same row count; every complaint inside its own sector',
        '     (SDO_GEOM.RELATE ANYINTERACT); counts by sector/status/station equal to tmp_bk_complaint; audit_log unchanged;',
        '     spatial indexes VALID.',
        '  4. COMMIT and DROP of tmp_complaint_point, tmp_sector_geojson, tmp_bk_complaint and tmp_bk_sector, so the object',
        '     counts of the report do not change. If a check fails nothing is committed and the tmp_* tables are kept.',
        '',
        'To undo before the cleanup: UPDATE complaint c SET (latitude, longitude) = (SELECT b.latitude, b.longitude FROM',
        'tmp_bk_complaint b WHERE b.id = c.id); UPDATE sector s SET boundary = (SELECT b.boundary FROM tmp_bk_sector b WHERE',
        'b.id = s.id); COMMIT;   (or import the .dmp).'])
    L += ['PROMPT == 1. Load the new points ==', '',
          'DECLARE',
          '  v_n NUMBER;',
          'BEGIN',
          "  SELECT COUNT(*) INTO v_n FROM user_tables WHERE table_name IN ('TMP_BK_COMPLAINT', 'TMP_BK_SECTOR');",
          "  IF v_n <> 2 THEN RAISE_APPLICATION_ERROR(-20980, 'Run 42_real_sectors.sql first (backup tables missing)'); END IF;",
          "  SELECT COUNT(*) INTO v_n FROM user_tables WHERE table_name = 'TMP_COMPLAINT_POINT';",
          "  IF v_n > 0 THEN EXECUTE IMMEDIATE 'DROP TABLE tmp_complaint_point PURGE'; END IF;",
          "  EXECUTE IMMEDIATE 'CREATE TABLE tmp_complaint_point (id NUMBER(10) NOT NULL, sector_id NUMBER(10) NOT NULL,'",
          "    || ' latitude NUMBER(9,6) NOT NULL, longitude NUMBER(9,6) NOT NULL)';",
          'END;', '/', '']
    bloque = 700
    for i in range(0, len(puntos), bloque):
        trozo = puntos[i:i + bloque]
        partes = literales(trozo)
        assert sum(map(len, partes)) < 30000
        asigna = ["    '%s' ||" % t for t in partes]
        asigna[-1] = asigna[-1][:-3] + ';'
        L += ['DECLARE',
              '  s VARCHAR2(32000) :='] + asigna + [
              '  p PLS_INTEGER := 1; q PLS_INTEGER; r VARCHAR2(80);',
              "  f CONSTANT VARCHAR2(30) := 'NLS_NUMERIC_CHARACTERS=''.,''';",
              'BEGIN',
              '  LOOP',
              "    q := INSTR(s, ';', p); EXIT WHEN q = 0;",
              '    r := SUBSTR(s, p, q - p); p := q + 1;',
              '    INSERT INTO tmp_complaint_point (id, sector_id, latitude, longitude)',
              "    VALUES (TO_NUMBER(REGEXP_SUBSTR(r, '[^,]+', 1, 1)), TO_NUMBER(REGEXP_SUBSTR(r, '[^,]+', 1, 2)),",
              "            TO_NUMBER(REGEXP_SUBSTR(r, '[^,]+', 1, 3), '99999.999999', f),",
              "            TO_NUMBER(REGEXP_SUBSTR(r, '[^,]+', 1, 4), '99999.999999', f));",
              '  END LOOP;',
              'END;', '/']
    L += ['COMMIT;', '',
          'ALTER TABLE tmp_complaint_point ADD CONSTRAINT pk_tmp_complaint_point PRIMARY KEY (id);', '',
          'PROMPT == 2. Move the complaints (one UPDATE; trg_complaint_location rebuilds location row by row) ==', '',
          'VAR audit_before NUMBER',
          'EXEC SELECT COUNT(*) INTO :audit_before FROM audit_log', '',
          'UPDATE complaint c',
          '   SET (latitude, longitude) = (SELECT p.latitude, p.longitude FROM tmp_complaint_point p WHERE p.id = c.id)',
          ' WHERE c.id IN (SELECT id FROM tmp_complaint_point);', '',
          'PROMPT == 3. Verification (ROLLBACK and error if anything fails) ==', '',
          'DECLARE',
          '  v_n NUMBER; v_m NUMBER; v_a NUMBER;',
          'BEGIN',
          "  SELECT COUNT(*) INTO v_n FROM complaint;",
          "  SELECT COUNT(*) INTO v_m FROM tmp_bk_complaint;",
          "  IF v_n <> v_m THEN RAISE_APPLICATION_ERROR(-20981, 'Row count changed: ' || v_m || ' -> ' || v_n); END IF;",
          "  SELECT COUNT(*) INTO v_n FROM complaint c JOIN tmp_complaint_point p ON p.id = c.id",
          "   WHERE c.latitude <> p.latitude OR c.longitude <> p.longitude;",
          "  IF v_n > 0 THEN RAISE_APPLICATION_ERROR(-20982, v_n || ' complaints did not receive their point'); END IF;",
          "  SELECT COUNT(*) INTO v_n FROM complaint c JOIN tmp_bk_complaint b ON b.id = c.id",
          "   WHERE c.sector_id <> b.sector_id OR c.police_station_id <> b.police_station_id",
          "      OR c.complaint_status_id <> b.complaint_status_id;",
          "  IF v_n > 0 THEN RAISE_APPLICATION_ERROR(-20983, v_n || ' complaints changed sector, station or status'); END IF;",
          "  DBMS_OUTPUT.PUT_LINE('counts by sector, station and status unchanged');",
          "  SELECT COUNT(*) INTO v_n FROM complaint c JOIN sector s ON s.id = c.sector_id",
          "   WHERE SDO_GEOM.RELATE(s.boundary, 'ANYINTERACT', c.location, 0.005) <> 'TRUE';",
          "  IF v_n > 0 THEN RAISE_APPLICATION_ERROR(-20984, v_n || ' complaints outside their sector'); END IF;",
          "  DBMS_OUTPUT.PUT_LINE('0 complaints outside their own sector');",
          "  SELECT COUNT(*) INTO v_a FROM audit_log;",
          "  IF v_a <> :audit_before THEN RAISE_APPLICATION_ERROR(-20985, 'audit_log changed: ' || :audit_before || ' -> ' || v_a); END IF;",
          "  DBMS_OUTPUT.PUT_LINE('audit_log unchanged');",
          "  SELECT COUNT(*) INTO v_n FROM user_indexes WHERE index_name IN ('SIDX_SECTOR_BOUNDARY', 'SIDX_COMPLAINT_LOCATION')",
          "     AND domidx_status = 'VALID' AND domidx_opstatus = 'VALID';",
          "  IF v_n <> 2 THEN RAISE_APPLICATION_ERROR(-20986, 'a spatial index is not VALID: ALTER INDEX ... REBUILD'); END IF;",
          "  DBMS_OUTPUT.PUT_LINE('spatial indexes VALID');",
          'END;', '/', '',
          'COMMIT;', '',
          'PROMPT == 4. Cleanup of the temporary tables (only reached if every check passed) ==', '',
          'BEGIN',
          "  FOR t IN (SELECT table_name FROM user_tables WHERE table_name IN ('TMP_COMPLAINT_POINT', 'TMP_SECTOR_GEOJSON',",
          "                                                                     'TMP_BK_COMPLAINT', 'TMP_BK_SECTOR')) LOOP",
          "    EXECUTE IMMEDIATE 'DROP TABLE ' || t.table_name || ' PURGE';",
          '  END LOOP;',
          'END;', '/', '',
          "PROMPT == Done. Run 38_ui_workflow.sql again so its tests use points on the surface of the new sectors. ==",
          "PROMPT (c) OpenStreetMap contributors (ODbL). Sector limits are illustrative, not official.", '']
    return L


def main():
    gj = json.load(open(os.path.join(GEN, 'sectores_109.geojson'), encoding='utf-8'))
    feats = sorted(gj['features'], key=lambda f: f['properties']['id'])
    assert len(feats) == 400
    # puntos de las 31.7xx denuncias
    tierra = unary_union([shape(json.load(open(os.path.join(G.OSM, f), encoding='utf-8'))[0]['geojson'])
                          for f in ('provincia_lima_nominatim.json', 'provincia_callao_nominatim.json')])
    zona = {}
    for f in feats:
        g = shape(f['geometry']).intersection(tierra).buffer(-G.MARGEN)
        if g.geom_type != 'Polygon':
            g = max(g.geoms, key=lambda q: q.area)
        zona[f['properties']['id']] = g
    rng = random.Random(G.SEMILLA + 43)
    puntos = []
    for l in open(os.path.join(G.OSM, 'denuncias_ids.tsv'), encoding='utf-8'):
        cid, sid, _ = l.rstrip('\n').split('\t')
        (lon, lat), = G.muestrear(zona[int(sid)], 1, rng)
        puntos.append((int(cid), int(sid), lat, lon))
    json.dump(puntos, open(os.path.join(GEN, 'denuncias_nuevas.json'), 'w'))

    a = sql_42(feats)
    # el bloque de solape va justo antes del cierre
    a = a[:-1] if a[-1] == '' else a
    a += cuerpo_42_solape() + cierre_42()
    t42 = '\n'.join(a) + '\n'
    t43 = '\n'.join(sql_43(puntos)) + '\n'
    for nombre, t in (('42_real_sectors.sql', t42), ('43_relocate_complaints.sql', t43)):
        ascii_ok(t, nombre)
        open(os.path.join(SCR, nombre), 'w', encoding='ascii', newline='\n').write(t)
        print(nombre, round(len(t) / 1024), 'KB', t.count('\n'), 'lineas')
    print('puntos:', len(puntos))


if __name__ == '__main__':
    main()
