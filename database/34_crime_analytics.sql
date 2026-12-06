-- 34_crime_analytics.sql
-- Run as SIGDAE, connected to FREEPDB1, after scripts 12 and 23.
-- Read-only package for the crime map of the analyst role (web application). It replaces direct access
-- to tables: the role only gets EXECUTE on the package and still cannot read complaint, complainant or
-- any other table. No function returns the complainant, the description or the address of a complaint;
-- the columns are limited to id, coordinates, date, status, modality and sector.
-- Filters (all optional, NULL = no filter): modality id, status name, registered_at range, sector id.
-- The range is p_from inclusive and p_to EXCLUSIVE, in UTC (SYSTIMESTAMP is stored in UTC); the web
-- application converts the Lima days typed by the analyst before calling.
-- Map cells: the visible area is split in a grid; each cell returns its count, so the browser never
-- receives the 31 000+ complaints. A cell with one complaint is a single point.
-- Error codes (new): -20051 invalid area, -20052 invalid number of columns.
-- The package is read-only: it does not insert, update or commit.
SET ECHO ON

CREATE OR REPLACE PACKAGE pkg_crime_analytics AS
  -- Sector polygons as GeoJSON geometry (SDO_UTIL.TO_GEOJSON). Columns: sector_id, sector_name,
  --   police_station_id, geojson.
  FUNCTION sector_polygons RETURN SYS_REFCURSOR;
  -- Filter lists. Columns: id, name.
  FUNCTION list_modalities RETURN SYS_REFCURSOR;
  FUNCTION list_statuses RETURN SYS_REFCURSOR;   -- id, name

  -- Complaints per sector with the filters (0 when none); with p_sector_id only that sector.
  -- Columns: sector_id, total.
  FUNCTION sector_counts (p_modality_id IN NUMBER, p_status IN VARCHAR2, p_from IN TIMESTAMP,
                          p_to IN TIMESTAMP, p_sector_id IN NUMBER) RETURN SYS_REFCURSOR;
  -- Summary under all the filters. Columns: total, first_registered_at, last_registered_at.
  FUNCTION summary_totals (p_modality_id IN NUMBER, p_status IN VARCHAR2, p_from IN TIMESTAMP,
                           p_to IN TIMESTAMP, p_sector_id IN NUMBER) RETURN SYS_REFCURSOR;
  -- Breakdowns: each ignores its own filter, so the analyst sees what changing it would give.
  -- Every catalog row is returned (0 when none). Columns: id, name, total.
  FUNCTION summary_by_modality (p_status IN VARCHAR2, p_from IN TIMESTAMP, p_to IN TIMESTAMP,
                                p_sector_id IN NUMBER) RETURN SYS_REFCURSOR;
  FUNCTION summary_by_status (p_modality_id IN NUMBER, p_from IN TIMESTAMP, p_to IN TIMESTAMP,
                              p_sector_id IN NUMBER) RETURN SYS_REFCURSOR;

  -- Grid of the visible area (WGS 84 degrees). p_columns (4 to 60) cells across the width; square
  -- cells in degrees. Columns: cell_min_lat, cell_min_lon, cell_max_lat, cell_max_lon, latitude,
  --   longitude (average of the complaints of the cell), total, single_id (smallest id of the cell).
  FUNCTION map_cells (p_min_lat IN NUMBER, p_min_lon IN NUMBER, p_max_lat IN NUMBER, p_max_lon IN NUMBER,
                      p_columns IN NUMBER, p_modality_id IN NUMBER, p_status IN VARCHAR2,
                      p_from IN TIMESTAMP, p_to IN TIMESTAMP, p_sector_id IN NUMBER) RETURN SYS_REFCURSOR;
  -- What is inside one cell (or any rectangle): count per modality, and the newest complaints
  -- (limit 1 to 50). Columns: modality_id, name, total / complaint_id, registered_at, status,
  --   modality, sector_name, latitude, longitude.
  FUNCTION area_by_modality (p_min_lat IN NUMBER, p_min_lon IN NUMBER, p_max_lat IN NUMBER,
                             p_max_lon IN NUMBER, p_modality_id IN NUMBER, p_status IN VARCHAR2,
                             p_from IN TIMESTAMP, p_to IN TIMESTAMP, p_sector_id IN NUMBER) RETURN SYS_REFCURSOR;
  FUNCTION area_complaints (p_min_lat IN NUMBER, p_min_lon IN NUMBER, p_max_lat IN NUMBER,
                            p_max_lon IN NUMBER, p_modality_id IN NUMBER, p_status IN VARCHAR2,
                            p_from IN TIMESTAMP, p_to IN TIMESTAMP, p_sector_id IN NUMBER,
                            p_limit IN NUMBER DEFAULT 25) RETURN SYS_REFCURSOR;
END pkg_crime_analytics;
/

CREATE OR REPLACE PACKAGE BODY pkg_crime_analytics AS

  PROCEDURE check_area (p_min_lat IN NUMBER, p_min_lon IN NUMBER, p_max_lat IN NUMBER, p_max_lon IN NUMBER) IS
  BEGIN
    IF p_min_lat IS NULL OR p_min_lon IS NULL OR p_max_lat IS NULL OR p_max_lon IS NULL
       OR p_min_lat >= p_max_lat OR p_min_lon >= p_max_lon
       OR p_min_lat < -90 OR p_max_lat > 90 OR p_min_lon < -180 OR p_max_lon > 180 THEN
      RAISE_APPLICATION_ERROR(-20051, 'The area is not valid');
    END IF;
  END check_area;

  FUNCTION sector_polygons RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT s.id AS sector_id, s.name AS sector_name, s.police_station_id,
             SDO_UTIL.TO_GEOJSON(s.boundary) AS geojson
        FROM sector s
       ORDER BY s.id;
    RETURN cur_result;
  END sector_polygons;

  FUNCTION list_modalities RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR SELECT id, name FROM extortion_modality ORDER BY id;
    RETURN cur_result;
  END list_modalities;

  FUNCTION list_statuses RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR SELECT id, name FROM complaint_status ORDER BY id;
    RETURN cur_result;
  END list_statuses;

  FUNCTION sector_counts (p_modality_id IN NUMBER, p_status IN VARCHAR2, p_from IN TIMESTAMP,
                          p_to IN TIMESTAMP, p_sector_id IN NUMBER) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT s.id AS sector_id, NVL(x.total, 0) AS total
        FROM sector s
        LEFT JOIN (SELECT c.sector_id, COUNT(*) AS total
                     FROM complaint c
                     JOIN complaint_status st ON st.id = c.complaint_status_id
                    WHERE (p_modality_id IS NULL OR c.extortion_modality_id = p_modality_id)
                      AND (p_status IS NULL OR st.name = p_status)
                      AND (p_from IS NULL OR c.registered_at >= p_from)
                      AND (p_to IS NULL OR c.registered_at < p_to)
                      AND (p_sector_id IS NULL OR c.sector_id = p_sector_id)
                    GROUP BY c.sector_id) x ON x.sector_id = s.id
       WHERE p_sector_id IS NULL OR s.id = p_sector_id
       ORDER BY s.id;
    RETURN cur_result;
  END sector_counts;

  FUNCTION summary_totals (p_modality_id IN NUMBER, p_status IN VARCHAR2, p_from IN TIMESTAMP,
                           p_to IN TIMESTAMP, p_sector_id IN NUMBER) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT COUNT(*) AS total, MIN(c.registered_at) AS first_registered_at,
             MAX(c.registered_at) AS last_registered_at
        FROM complaint c
        JOIN complaint_status st ON st.id = c.complaint_status_id
       WHERE (p_modality_id IS NULL OR c.extortion_modality_id = p_modality_id)
         AND (p_status IS NULL OR st.name = p_status)
         AND (p_from IS NULL OR c.registered_at >= p_from)
         AND (p_to IS NULL OR c.registered_at < p_to)
         AND (p_sector_id IS NULL OR c.sector_id = p_sector_id);
    RETURN cur_result;
  END summary_totals;

  FUNCTION summary_by_modality (p_status IN VARCHAR2, p_from IN TIMESTAMP, p_to IN TIMESTAMP,
                                p_sector_id IN NUMBER) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT m.id, m.name, COUNT(c.id) AS total
        FROM extortion_modality m
        LEFT JOIN (SELECT c2.id, c2.extortion_modality_id
                     FROM complaint c2
                     JOIN complaint_status st ON st.id = c2.complaint_status_id
                    WHERE (p_status IS NULL OR st.name = p_status)
                      AND (p_from IS NULL OR c2.registered_at >= p_from)
                      AND (p_to IS NULL OR c2.registered_at < p_to)
                      AND (p_sector_id IS NULL OR c2.sector_id = p_sector_id)) c
               ON c.extortion_modality_id = m.id
       GROUP BY m.id, m.name
       ORDER BY m.id;
    RETURN cur_result;
  END summary_by_modality;

  FUNCTION summary_by_status (p_modality_id IN NUMBER, p_from IN TIMESTAMP, p_to IN TIMESTAMP,
                              p_sector_id IN NUMBER) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT st.id, st.name, COUNT(c.id) AS total
        FROM complaint_status st
        LEFT JOIN (SELECT c2.id, c2.complaint_status_id
                     FROM complaint c2
                    WHERE (p_modality_id IS NULL OR c2.extortion_modality_id = p_modality_id)
                      AND (p_from IS NULL OR c2.registered_at >= p_from)
                      AND (p_to IS NULL OR c2.registered_at < p_to)
                      AND (p_sector_id IS NULL OR c2.sector_id = p_sector_id)) c
               ON c.complaint_status_id = st.id
       GROUP BY st.id, st.name
       ORDER BY st.id;
    RETURN cur_result;
  END summary_by_status;

  FUNCTION map_cells (p_min_lat IN NUMBER, p_min_lon IN NUMBER, p_max_lat IN NUMBER, p_max_lon IN NUMBER,
                      p_columns IN NUMBER, p_modality_id IN NUMBER, p_status IN VARCHAR2,
                      p_from IN TIMESTAMP, p_to IN TIMESTAMP, p_sector_id IN NUMBER) RETURN SYS_REFCURSOR IS
    v_step NUMBER;
    cur_result SYS_REFCURSOR;
  BEGIN
    check_area(p_min_lat, p_min_lon, p_max_lat, p_max_lon);
    IF p_columns IS NULL OR p_columns < 4 OR p_columns > 60 THEN
      RAISE_APPLICATION_ERROR(-20052, 'The number of columns must be between 4 and 60');
    END IF;
    v_step := (p_max_lon - p_min_lon) / p_columns;
    OPEN cur_result FOR
      SELECT p_min_lat + g.row_idx * v_step AS cell_min_lat, p_min_lon + g.col_idx * v_step AS cell_min_lon,
             p_min_lat + (g.row_idx + 1) * v_step AS cell_max_lat, p_min_lon + (g.col_idx + 1) * v_step AS cell_max_lon,
             g.latitude, g.longitude, g.total, g.single_id
        FROM (SELECT p.col_idx, p.row_idx, AVG(p.latitude) AS latitude, AVG(p.longitude) AS longitude,
                     COUNT(*) AS total, MIN(p.id) AS single_id
                FROM (SELECT TRUNC((c.longitude - p_min_lon) / v_step) AS col_idx,
                             TRUNC((c.latitude - p_min_lat) / v_step) AS row_idx,
                             c.latitude, c.longitude, c.id
                        FROM complaint c
                        JOIN complaint_status st ON st.id = c.complaint_status_id
                       WHERE c.latitude BETWEEN p_min_lat AND p_max_lat
                         AND c.longitude BETWEEN p_min_lon AND p_max_lon
                         AND (p_modality_id IS NULL OR c.extortion_modality_id = p_modality_id)
                         AND (p_status IS NULL OR st.name = p_status)
                         AND (p_from IS NULL OR c.registered_at >= p_from)
                         AND (p_to IS NULL OR c.registered_at < p_to)
                         AND (p_sector_id IS NULL OR c.sector_id = p_sector_id)) p
               GROUP BY p.col_idx, p.row_idx) g
       ORDER BY g.total DESC, g.col_idx, g.row_idx
       FETCH FIRST 2500 ROWS ONLY;
    RETURN cur_result;
  END map_cells;

  FUNCTION area_by_modality (p_min_lat IN NUMBER, p_min_lon IN NUMBER, p_max_lat IN NUMBER,
                             p_max_lon IN NUMBER, p_modality_id IN NUMBER, p_status IN VARCHAR2,
                             p_from IN TIMESTAMP, p_to IN TIMESTAMP, p_sector_id IN NUMBER) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    check_area(p_min_lat, p_min_lon, p_max_lat, p_max_lon);
    OPEN cur_result FOR
      SELECT m.id AS modality_id, m.name, COUNT(*) AS total
        FROM complaint c
        JOIN complaint_status st ON st.id = c.complaint_status_id
        JOIN extortion_modality m ON m.id = c.extortion_modality_id
       WHERE c.latitude >= p_min_lat AND c.latitude < p_max_lat
         AND c.longitude >= p_min_lon AND c.longitude < p_max_lon
         AND (p_modality_id IS NULL OR c.extortion_modality_id = p_modality_id)
         AND (p_status IS NULL OR st.name = p_status)
         AND (p_from IS NULL OR c.registered_at >= p_from)
         AND (p_to IS NULL OR c.registered_at < p_to)
         AND (p_sector_id IS NULL OR c.sector_id = p_sector_id)
       GROUP BY m.id, m.name
       ORDER BY COUNT(*) DESC, m.id;
    RETURN cur_result;
  END area_by_modality;

  FUNCTION area_complaints (p_min_lat IN NUMBER, p_min_lon IN NUMBER, p_max_lat IN NUMBER,
                            p_max_lon IN NUMBER, p_modality_id IN NUMBER, p_status IN VARCHAR2,
                            p_from IN TIMESTAMP, p_to IN TIMESTAMP, p_sector_id IN NUMBER,
                            p_limit IN NUMBER DEFAULT 25) RETURN SYS_REFCURSOR IS
    v_limit PLS_INTEGER := LEAST(GREATEST(NVL(p_limit, 25), 1), 50);
    cur_result SYS_REFCURSOR;
  BEGIN
    check_area(p_min_lat, p_min_lon, p_max_lat, p_max_lon);
    OPEN cur_result FOR
      SELECT c.id AS complaint_id, c.registered_at, st.name AS status, m.name AS modality,
             sc.name AS sector_name, c.latitude, c.longitude
        FROM complaint c
        JOIN complaint_status st ON st.id = c.complaint_status_id
        JOIN extortion_modality m ON m.id = c.extortion_modality_id
        JOIN sector sc ON sc.id = c.sector_id
       WHERE c.latitude >= p_min_lat AND c.latitude < p_max_lat
         AND c.longitude >= p_min_lon AND c.longitude < p_max_lon
         AND (p_modality_id IS NULL OR c.extortion_modality_id = p_modality_id)
         AND (p_status IS NULL OR st.name = p_status)
         AND (p_from IS NULL OR c.registered_at >= p_from)
         AND (p_to IS NULL OR c.registered_at < p_to)
         AND (p_sector_id IS NULL OR c.sector_id = p_sector_id)
       ORDER BY c.registered_at DESC, c.id DESC
       FETCH FIRST v_limit ROWS ONLY;
    RETURN cur_result;
  END area_complaints;
END pkg_crime_analytics;
/

SHOW ERRORS

-- Least privilege (same pattern as script 23): the analyst only executes the package.
GRANT EXECUTE ON pkg_crime_analytics TO role_analyst;

-- Verification (as SIGDAE)
SELECT object_name, object_type FROM user_objects WHERE status = 'INVALID';
SELECT grantee, privilege FROM user_tab_privs_made WHERE table_name = 'PKG_CRIME_ANALYTICS' ORDER BY grantee;
