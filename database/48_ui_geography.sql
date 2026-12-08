-- 48_ui_geography.sql
-- Run as SIGDAE, connected to FREEPDB1, after scripts 12, 23, 35 and 42.
-- READ ONLY package pkg_ui_geography for the map of the data administrator. Additive and idempotent: it creates no
-- table, view, type or index, changes no existing package, trigger or grant and writes no data.
--
-- Creates 1 package (specification + body = 2 objects in USER_OBJECTS) with 2 functions, and 1 grant:
--   list_station_points              one row per police station: station_id, station_name, division_id,
--                                    division_name, latitude, longitude, sectors, officers, complaints.
--   list_station_sectors (station)   one row per sector of ONE station: sector_id, sector_name, complaints,
--                                    geojson (CLOB, GeoJSON geometry, WGS 84 / SRID 4326, [longitude, latitude]).
--   GRANT EXECUTE ON pkg_ui_geography TO role_data_admin
--
-- The point of a station is the area weighted center of the centers of its sectors. If that point falls outside
-- every sector of the station (concave territory), a point on the surface of its largest sector is used instead.
-- A station without sectors has no coordinates. The polygons are not simplified: script 42 already limits them to
-- 40 vertices each (PART 0 shows the current maximum).
-- Only counts and polygons: no complainant, no complaint, no description and no address of any complaint.
-- No date or time is returned, so there is no time zone conversion.
--
-- How to run: PART 0 first (only SELECT, optional), then PART 1 (package and grant), then PART 2 (tests).

-- ============================================================================
-- PART 0. Diagnosis (only SELECT)
-- ============================================================================
-- 0.1 Stations, sectors and stations without sectors
SELECT (SELECT COUNT(*) FROM police_station) AS stations,
       (SELECT COUNT(*) FROM sector) AS sectors,
       (SELECT COUNT(*) FROM police_station p
         WHERE NOT EXISTS (SELECT 1 FROM sector s WHERE s.police_station_id = p.id)) AS stations_without_sectors
  FROM dual;

-- 0.2 SRID and size of the sector polygons. Expected: one line with srid 4326 and at most 40 vertices.
SELECT s.boundary.sdo_srid AS srid, COUNT(*) AS sectors,
       MAX(SDO_UTIL.GETNUMVERTICES(s.boundary)) - 1 AS max_vertices
  FROM sector s
 GROUP BY s.boundary.sdo_srid;

-- 0.3 Complaints by sector must add up to the complaints that have a sector
SELECT COUNT(*) AS complaints, COUNT(sector_id) AS with_sector FROM complaint;

-- ============================================================================
-- PART 1. Package and grant
-- ============================================================================
CREATE OR REPLACE PACKAGE pkg_ui_geography AS
  -- One row per police station with a representative point and its totals.
  FUNCTION list_station_points RETURN SYS_REFCURSOR;

  -- Polygons of the sectors of one station; no rows if the station does not exist or has no sectors.
  FUNCTION list_station_sectors (p_station_id IN police_station.id%TYPE) RETURN SYS_REFCURSOR;
END pkg_ui_geography;
/
SHOW ERRORS

CREATE OR REPLACE PACKAGE BODY pkg_ui_geography AS

  FUNCTION list_station_points RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      WITH sec AS (
        SELECT s.id, s.police_station_id AS station_id,
               SDO_GEOM.SDO_AREA(s.boundary, 0.005, 'unit=SQ_M') AS area_m2,
               SDO_UTIL.TO_GEOJSON(SDO_GEOM.SDO_CENTROID(s.boundary, 0.005)) AS center_json,
               SDO_UTIL.TO_GEOJSON(SDO_GEOM.SDO_POINTONSURFACE(s.boundary, 0.001)) AS surface_json,
               (SELECT COUNT(*) FROM complaint c WHERE c.sector_id = s.id) AS complaints
          FROM sector s),
      xy AS (
        SELECT id, station_id, area_m2, complaints,
               JSON_VALUE(center_json, '$.coordinates[0]' RETURNING NUMBER) AS c_lon,
               JSON_VALUE(center_json, '$.coordinates[1]' RETURNING NUMBER) AS c_lat,
               JSON_VALUE(surface_json, '$.coordinates[0]' RETURNING NUMBER) AS s_lon,
               JSON_VALUE(surface_json, '$.coordinates[1]' RETURNING NUMBER) AS s_lat
          FROM sec),
      tot AS (
        SELECT station_id, COUNT(*) AS sectors, SUM(complaints) AS complaints,
               ROUND(SUM(c_lon * area_m2) / NULLIF(SUM(area_m2), 0), 6) AS w_lon,
               ROUND(SUM(c_lat * area_m2) / NULLIF(SUM(area_m2), 0), 6) AS w_lat,
               MAX(s_lon) KEEP (DENSE_RANK LAST ORDER BY area_m2, id) AS big_lon,
               MAX(s_lat) KEEP (DENSE_RANK LAST ORDER BY area_m2, id) AS big_lat
          FROM xy
         GROUP BY station_id),
      pt AS (
        SELECT t.station_id, t.sectors, t.complaints, t.w_lon, t.w_lat, t.big_lon, t.big_lat,
               CASE WHEN EXISTS (SELECT 1 FROM sector x
                                  WHERE x.police_station_id = t.station_id
                                    AND SDO_GEOM.RELATE(x.boundary, 'ANYINTERACT',
                                          SDO_GEOMETRY(2001, 4326, SDO_POINT_TYPE(t.w_lon, t.w_lat, NULL), NULL, NULL),
                                          0.005) = 'TRUE')
                    THEN 1 ELSE 0 END AS inside
          FROM tot t)
      SELECT p.id AS station_id, p.name AS station_name, d.id AS division_id, d.name AS division_name,
             CASE WHEN pt.inside = 1 THEN pt.w_lat ELSE pt.big_lat END AS latitude,
             CASE WHEN pt.inside = 1 THEN pt.w_lon ELSE pt.big_lon END AS longitude,
             NVL(pt.sectors, 0) AS sectors,
             (SELECT COUNT(*) FROM officer o WHERE o.police_station_id = p.id) AS officers,
             NVL(pt.complaints, 0) AS complaints
        FROM police_station p
        JOIN police_division d ON d.id = p.police_division_id
        LEFT JOIN pt ON pt.station_id = p.id
       ORDER BY p.id;
    RETURN cur_result;
  END list_station_points;

  FUNCTION list_station_sectors (p_station_id IN police_station.id%TYPE) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT s.id AS sector_id, s.name AS sector_name,
             (SELECT COUNT(*) FROM complaint c WHERE c.sector_id = s.id) AS complaints,
             SDO_UTIL.TO_GEOJSON(s.boundary) AS geojson
        FROM sector s
       WHERE s.police_station_id = p_station_id
       ORDER BY s.id;
    RETURN cur_result;
  END list_station_sectors;

END pkg_ui_geography;
/
SHOW ERRORS

GRANT EXECUTE ON pkg_ui_geography TO role_data_admin;

-- ============================================================================
-- PART 2. Tests. They run as SIGDAE, only read and END WITH ROLLBACK. Expected: every line prints OK.
-- ============================================================================
SET SERVEROUTPUT ON
DECLARE
  TYPE t_point IS RECORD (
    station_id NUMBER, station_name VARCHAR2(200), division_id NUMBER, division_name VARCHAR2(200),
    latitude NUMBER, longitude NUMBER, sectors NUMBER, officers NUMBER, complaints NUMBER);
  c            SYS_REFCURSOR;
  r            t_point;
  v_rows       NUMBER := 0;
  v_no_point   NUMBER := 0;
  v_far        NUMBER := 0;
  v_outside    NUMBER := 0;
  v_sectors    NUMBER := 0;
  v_officers   NUMBER := 0;
  v_complaints NUMBER := 0;
  v_expected   NUMBER;
  v_n          NUMBER;
  v_wrong      NUMBER;
  v_id         NUMBER;
  v_name       VARCHAR2(200);
  v_count      NUMBER;
  v_geo        CLOB;

  PROCEDURE show (p_test IN VARCHAR2, p_ok IN BOOLEAN, p_detail IN VARCHAR2 DEFAULT NULL) IS
  BEGIN
    DBMS_OUTPUT.PUT_LINE(CASE WHEN p_ok THEN 'OK    ' ELSE 'FAIL  ' END || p_test
                         || CASE WHEN p_detail IS NOT NULL THEN ' (' || p_detail || ')' END);
  END show;

  -- Column names of a cursor, in order, to prove that nothing else is returned.
  FUNCTION columns_of (p_cursor IN OUT SYS_REFCURSOR) RETURN VARCHAR2 IS
    v_cur  INTEGER;
    v_cols INTEGER;
    v_desc DBMS_SQL.DESC_TAB;
    v_list VARCHAR2(1000);
  BEGIN
    v_cur := DBMS_SQL.TO_CURSOR_NUMBER(p_cursor);
    DBMS_SQL.DESCRIBE_COLUMNS(v_cur, v_cols, v_desc);
    FOR i IN 1 .. v_cols LOOP
      v_list := v_list || CASE WHEN i > 1 THEN ',' END || v_desc(i).col_name;
    END LOOP;
    DBMS_SQL.CLOSE_CURSOR(v_cur);
    RETURN v_list;
  END columns_of;
BEGIN
  -- 1. One row per station, with the same totals as the tables
  c := pkg_ui_geography.list_station_points;
  LOOP
    FETCH c INTO r;
    EXIT WHEN c%NOTFOUND;
    v_rows := v_rows + 1;
    v_sectors := v_sectors + r.sectors;
    v_officers := v_officers + r.officers;
    v_complaints := v_complaints + r.complaints;
    IF r.sectors > 0 THEN
      IF r.latitude IS NULL OR r.longitude IS NULL THEN
        v_no_point := v_no_point + 1;
      ELSE
        -- Metropolitan Lima and Callao
        IF r.latitude NOT BETWEEN -12.8 AND -11.2 OR r.longitude NOT BETWEEN -77.4 AND -76.4 THEN
          v_far := v_far + 1;
        END IF;
        SELECT COUNT(*) INTO v_n FROM sector s
         WHERE s.police_station_id = r.station_id
           AND SDO_GEOM.RELATE(s.boundary, 'ANYINTERACT',
                 SDO_GEOMETRY(2001, 4326, SDO_POINT_TYPE(r.longitude, r.latitude, NULL), NULL, NULL), 0.005) = 'TRUE';
        IF v_n = 0 THEN v_outside := v_outside + 1; END IF;
      END IF;
    END IF;
  END LOOP;
  CLOSE c;
  SELECT COUNT(*) INTO v_expected FROM police_station;
  show('one row per station', v_rows = v_expected, v_rows || ' of ' || v_expected);
  SELECT COUNT(*) INTO v_expected FROM sector;
  show('sectors add up', v_sectors = v_expected, v_sectors || ' of ' || v_expected);
  SELECT COUNT(*) INTO v_expected FROM officer;
  show('officers add up', v_officers = v_expected, v_officers || ' of ' || v_expected);
  SELECT COUNT(sector_id) INTO v_expected FROM complaint;
  show('complaints add up', v_complaints = v_expected, v_complaints || ' of ' || v_expected);
  show('every station with sectors has a point', v_no_point = 0, v_no_point || ' without');
  show('latitude and longitude are not swapped (all inside Lima)', v_far = 0, v_far || ' outside');
  show('every point is inside a sector of its station', v_outside = 0, v_outside || ' outside');

  -- 2. Polygons of one station (the first one with sectors)
  SELECT MIN(police_station_id) INTO v_id FROM sector;
  SELECT COUNT(*) INTO v_expected FROM sector WHERE police_station_id = v_id;
  v_rows := 0; v_wrong := 0;
  c := pkg_ui_geography.list_station_sectors(v_id);
  LOOP
    FETCH c INTO v_n, v_name, v_count, v_geo;
    EXIT WHEN c%NOTFOUND;
    v_rows := v_rows + 1;
    IF JSON_VALUE(v_geo, '$.type') NOT IN ('Polygon', 'MultiPolygon') OR JSON_VALUE(v_geo, '$.type') IS NULL THEN
      v_wrong := v_wrong + 1;
    END IF;
    SELECT COUNT(*) INTO v_n FROM complaint WHERE sector_id = v_n;
    IF v_n <> v_count THEN v_wrong := v_wrong + 1; END IF;
  END LOOP;
  CLOSE c;
  show('station ' || v_id || ': all its sectors', v_rows = v_expected AND v_rows > 0, v_rows || ' of ' || v_expected);
  show('valid GeoJSON and counts', v_wrong = 0, v_wrong || ' wrong');

  -- 3. A station that does not exist gives no rows
  c := pkg_ui_geography.list_station_sectors(-1);
  FETCH c INTO v_n, v_name, v_count, v_geo;
  show('unknown station: empty', c%NOTFOUND);
  CLOSE c;

  -- 4. Only these columns: no personal data
  c := pkg_ui_geography.list_station_points;
  v_name := SUBSTR(columns_of(c), 1, 200);
  show('columns of the points', v_name =
    'STATION_ID,STATION_NAME,DIVISION_ID,DIVISION_NAME,LATITUDE,LONGITUDE,SECTORS,OFFICERS,COMPLAINTS', v_name);
  c := pkg_ui_geography.list_station_sectors(v_id);
  v_name := SUBSTR(columns_of(c), 1, 200);
  show('columns of the polygons', v_name = 'SECTOR_ID,SECTOR_NAME,COMPLAINTS,GEOJSON', v_name);

  -- 5. Only the data administrator role can execute the package
  SELECT COUNT(*), COUNT(CASE WHEN grantee <> 'ROLE_DATA_ADMIN' THEN 1 END)
    INTO v_n, v_wrong
    FROM user_tab_privs_made
   WHERE table_name = 'PKG_UI_GEOGRAPHY' AND privilege = 'EXECUTE';
  show('grants: data administrator only', v_n = 1 AND v_wrong = 0, v_n || ' grants');
END;
/
ROLLBACK;

-- 6. A role without the grant. Run it by hand in a connection of u_desk01 (or u_analyst01), not as SIGDAE.
--    Expected: ORA-06550 with PLS-00201 (identifier SIGDAE.PKG_UI_GEOGRAPHY must be declared).
--
--    DECLARE
--      c SYS_REFCURSOR;
--    BEGIN
--      c := sigdae.pkg_ui_geography.list_station_points;
--    END;
--    /
