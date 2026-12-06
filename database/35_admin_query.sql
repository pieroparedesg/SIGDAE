-- 35_admin_query.sql
-- Run as SIGDAE, connected to FREEPDB1, after scripts 12 and 23.
-- Read functions for the data administrator role (web application). pkg_catalog_mgmt, pkg_geography_mgmt
-- and pkg_personnel_mgmt only write (add_, modify_, remove_), and role_data_admin has no SELECT, so the
-- screens need lists. This package is read-only except update_sector_info, a thin wrapper that edits the
-- data of a sector WITHOUT touching its boundary (modify_sector requires the geometry).
-- Nothing here reads complainants: the lists only count complaints (in_use) to tell whether a row can be
-- deleted; no complaint, complainant or description is ever returned.
-- Error codes (new): -20061 a sector with complaints cannot change its station. -20001 row not found.
-- Scope left out on purpose: establishments, extortionists and the creation of new sectors with a
-- polygon (GeoJSON).
SET ECHO ON

CREATE OR REPLACE PACKAGE pkg_admin_query AS
  -- ---- Catalogs: columns id, name (+ code, symbol for currency) and in_use (rows that reference it) ----
  FUNCTION list_modalities RETURN SYS_REFCURSOR;          -- id, name, in_use (complaints)
  FUNCTION list_currencies RETURN SYS_REFCURSOR;          -- id, code, symbol, in_use (complaints)
  FUNCTION list_prosecutor_offices RETURN SYS_REFCURSOR;  -- id, name, in_use (referrals)
  FUNCTION list_specialties RETURN SYS_REFCURSOR;         -- id, name, in_use (officers)
  FUNCTION list_ranks RETURN SYS_REFCURSOR;               -- id, name, in_use (officers)
  FUNCTION list_statuses RETURN SYS_REFCURSOR;            -- id, name, in_use (complaints); read-only in the application

  -- ---- Personnel ----------------------------------------------------------------------------------------
  -- Officers with optional filters (NULL = all); p_search looks in CIP and names. Newest id last.
  -- Columns: id, cip, first_name, last_name, station_id, station_name, rank_id, rank_name, specialty_id,
  --   specialty_name, supervisor_id, supervisor_name, status, active_cases, total_rows.
  FUNCTION list_officers (p_station_id IN NUMBER, p_rank_id IN NUMBER, p_specialty_id IN NUMBER,
                          p_status IN VARCHAR2, p_search IN VARCHAR2,
                          p_offset IN NUMBER DEFAULT 0, p_limit IN NUMBER DEFAULT 25) RETURN SYS_REFCURSOR;
  FUNCTION get_officer (p_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;   -- same columns, one row
  -- Active officers of a station who can supervise (LIEUTENANT, CAPTAIN, COMMANDER). Columns: id, cip, name, rank_name.
  FUNCTION list_supervisors (p_station_id IN NUMBER) RETURN SYS_REFCURSOR;
  -- Helpers for the business checks of the screen.
  FUNCTION count_commanders (p_station_id IN NUMBER, p_exclude_officer_id IN NUMBER DEFAULT NULL) RETURN NUMBER;
  FUNCTION count_active_cases (p_officer_id IN NUMBER) RETURN NUMBER;

  -- ---- Geography ----------------------------------------------------------------------------------------
  FUNCTION list_divisions RETURN SYS_REFCURSOR;           -- id, name, zone_name, stations
  FUNCTION list_station_options RETURN SYS_REFCURSOR;     -- id, name (all stations, for drop-downs)
  -- Columns: id, division_id, division_name, name, address, phone, sectors, officers, total_rows.
  FUNCTION list_stations (p_division_id IN NUMBER, p_search IN VARCHAR2,
                          p_offset IN NUMBER DEFAULT 0, p_limit IN NUMBER DEFAULT 25) RETURN SYS_REFCURSOR;
  FUNCTION get_station (p_id IN police_station.id%TYPE) RETURN SYS_REFCURSOR;
  -- Columns: id, station_id, station_name, name, description, complaints, total_rows. The boundary is NOT returned.
  FUNCTION list_sectors (p_station_id IN NUMBER, p_search IN VARCHAR2,
                         p_offset IN NUMBER DEFAULT 0, p_limit IN NUMBER DEFAULT 25) RETURN SYS_REFCURSOR;
  FUNCTION get_sector (p_id IN sector.id%TYPE) RETURN SYS_REFCURSOR;

  -- Edits name, description and station of a sector; the boundary stays as it is. A sector that already has
  -- complaints cannot change station (their police_station_id would stop matching the sector): -20061.
  PROCEDURE update_sector_info (p_id IN sector.id%TYPE, p_police_station_id IN sector.police_station_id%TYPE,
                                p_name IN sector.name%TYPE, p_description IN sector.description%TYPE);
END pkg_admin_query;
/

CREATE OR REPLACE PACKAGE BODY pkg_admin_query AS

  FUNCTION list_modalities RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT m.id, m.name, (SELECT COUNT(*) FROM complaint c WHERE c.extortion_modality_id = m.id) AS in_use
        FROM extortion_modality m ORDER BY m.id;
    RETURN cur_result;
  END list_modalities;

  FUNCTION list_currencies RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT cu.id, cu.code, cu.symbol, (SELECT COUNT(*) FROM complaint c WHERE c.currency_id = cu.id) AS in_use
        FROM currency cu ORDER BY cu.id;
    RETURN cur_result;
  END list_currencies;

  FUNCTION list_prosecutor_offices RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT p.id, p.name, (SELECT COUNT(*) FROM referral r WHERE r.prosecutor_office_id = p.id) AS in_use
        FROM prosecutor_office p ORDER BY p.id;
    RETURN cur_result;
  END list_prosecutor_offices;

  FUNCTION list_specialties RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT s.id, s.name, (SELECT COUNT(*) FROM officer o WHERE o.specialty_id = s.id) AS in_use
        FROM specialty s ORDER BY s.id;
    RETURN cur_result;
  END list_specialties;

  FUNCTION list_ranks RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT r.id, r.name, (SELECT COUNT(*) FROM officer o WHERE o.police_rank_id = r.id) AS in_use
        FROM police_rank r ORDER BY r.id;
    RETURN cur_result;
  END list_ranks;

  FUNCTION list_statuses RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT s.id, s.name, (SELECT COUNT(*) FROM complaint c WHERE c.complaint_status_id = s.id) AS in_use
        FROM complaint_status s ORDER BY s.id;
    RETURN cur_result;
  END list_statuses;

  -- ---- personnel ---------------------------------------------------------------------------------------
  FUNCTION list_officers (p_station_id IN NUMBER, p_rank_id IN NUMBER, p_specialty_id IN NUMBER,
                          p_status IN VARCHAR2, p_search IN VARCHAR2,
                          p_offset IN NUMBER DEFAULT 0, p_limit IN NUMBER DEFAULT 25) RETURN SYS_REFCURSOR IS
    v_offset PLS_INTEGER := GREATEST(NVL(p_offset, 0), 0);
    v_limit  PLS_INTEGER := LEAST(GREATEST(NVL(p_limit, 25), 1), 100);
    v_search VARCHAR2(100) := UPPER(TRIM(SUBSTR(p_search, 1, 100)));
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT x.*, COUNT(*) OVER () AS total_rows
        FROM (SELECT o.id, o.cip, o.first_name, o.last_name, o.police_station_id AS station_id,
                     st.name AS station_name, o.police_rank_id AS rank_id, rk.name AS rank_name,
                     o.specialty_id, sp.name AS specialty_name, o.supervisor_id,
                     sv.first_name || ' ' || sv.last_name AS supervisor_name, o.status,
                     (SELECT COUNT(*) FROM assignment a JOIN complaint c ON c.id = a.complaint_id
                        JOIN complaint_status cs ON cs.id = c.complaint_status_id
                       WHERE a.officer_id = o.id AND a.assignment_role = 'PRIMARY'
                         AND cs.name NOT IN ('RESOLVED', 'ARCHIVED')) AS active_cases
                FROM officer o
                JOIN police_station st ON st.id = o.police_station_id
                JOIN police_rank rk ON rk.id = o.police_rank_id
                JOIN specialty sp ON sp.id = o.specialty_id
                LEFT JOIN officer sv ON sv.id = o.supervisor_id
               WHERE (p_station_id IS NULL OR o.police_station_id = p_station_id)
                 AND (p_rank_id IS NULL OR o.police_rank_id = p_rank_id)
                 AND (p_specialty_id IS NULL OR o.specialty_id = p_specialty_id)
                 AND (p_status IS NULL OR o.status = p_status)
                 AND (v_search IS NULL
                      OR INSTR(UPPER(o.cip || ' ' || o.first_name || ' ' || o.last_name), v_search) > 0)) x
       ORDER BY x.station_id, x.last_name, x.first_name, x.id
      OFFSET v_offset ROWS FETCH NEXT v_limit ROWS ONLY;
    RETURN cur_result;
  END list_officers;

  FUNCTION get_officer (p_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT o.id, o.cip, o.first_name, o.last_name, o.police_station_id AS station_id,
             st.name AS station_name, o.police_rank_id AS rank_id, rk.name AS rank_name,
             o.specialty_id, sp.name AS specialty_name, o.supervisor_id,
             sv.first_name || ' ' || sv.last_name AS supervisor_name, o.status,
             count_active_cases(o.id) AS active_cases, 1 AS total_rows
        FROM officer o
        JOIN police_station st ON st.id = o.police_station_id
        JOIN police_rank rk ON rk.id = o.police_rank_id
        JOIN specialty sp ON sp.id = o.specialty_id
        LEFT JOIN officer sv ON sv.id = o.supervisor_id
       WHERE o.id = p_id;
    RETURN cur_result;
  END get_officer;

  FUNCTION list_supervisors (p_station_id IN NUMBER) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT o.id, o.cip, o.first_name || ' ' || o.last_name AS name, rk.name AS rank_name
        FROM officer o JOIN police_rank rk ON rk.id = o.police_rank_id
       WHERE o.police_station_id = p_station_id AND o.status = 'ACTIVE'
         AND rk.name IN ('LIEUTENANT', 'CAPTAIN', 'COMMANDER')
       ORDER BY rk.id DESC, o.last_name, o.first_name, o.id;
    RETURN cur_result;
  END list_supervisors;

  FUNCTION count_commanders (p_station_id IN NUMBER, p_exclude_officer_id IN NUMBER DEFAULT NULL) RETURN NUMBER IS
    v_total NUMBER;
  BEGIN
    SELECT COUNT(*) INTO v_total
      FROM officer o JOIN police_rank rk ON rk.id = o.police_rank_id
     WHERE o.police_station_id = p_station_id AND rk.name = 'COMMANDER' AND o.status = 'ACTIVE'
       AND (p_exclude_officer_id IS NULL OR o.id <> p_exclude_officer_id);
    RETURN v_total;
  END count_commanders;

  FUNCTION count_active_cases (p_officer_id IN NUMBER) RETURN NUMBER IS
    v_total NUMBER;
  BEGIN
    SELECT COUNT(*) INTO v_total
      FROM assignment a
      JOIN complaint c ON c.id = a.complaint_id
      JOIN complaint_status cs ON cs.id = c.complaint_status_id
     WHERE a.officer_id = p_officer_id AND a.assignment_role = 'PRIMARY'
       AND cs.name NOT IN ('RESOLVED', 'ARCHIVED');
    RETURN v_total;
  END count_active_cases;

  -- ---- geography ---------------------------------------------------------------------------------------
  FUNCTION list_divisions RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT d.id, d.name, z.name AS zone_name,
             (SELECT COUNT(*) FROM police_station s WHERE s.police_division_id = d.id) AS stations
        FROM police_division d JOIN zone z ON z.id = d.zone_id
       ORDER BY d.id;
    RETURN cur_result;
  END list_divisions;

  FUNCTION list_station_options RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR SELECT id, name FROM police_station ORDER BY id;
    RETURN cur_result;
  END list_station_options;

  FUNCTION list_stations (p_division_id IN NUMBER, p_search IN VARCHAR2,
                          p_offset IN NUMBER DEFAULT 0, p_limit IN NUMBER DEFAULT 25) RETURN SYS_REFCURSOR IS
    v_offset PLS_INTEGER := GREATEST(NVL(p_offset, 0), 0);
    v_limit  PLS_INTEGER := LEAST(GREATEST(NVL(p_limit, 25), 1), 100);
    v_search VARCHAR2(100) := UPPER(TRIM(SUBSTR(p_search, 1, 100)));
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT x.*, COUNT(*) OVER () AS total_rows
        FROM (SELECT s.id, s.police_division_id AS division_id, d.name AS division_name, s.name, s.address, s.phone,
                     (SELECT COUNT(*) FROM sector sc WHERE sc.police_station_id = s.id) AS sectors,
                     (SELECT COUNT(*) FROM officer o WHERE o.police_station_id = s.id) AS officers
                FROM police_station s JOIN police_division d ON d.id = s.police_division_id
               WHERE (p_division_id IS NULL OR s.police_division_id = p_division_id)
                 AND (v_search IS NULL OR INSTR(UPPER(s.name || ' ' || s.address), v_search) > 0)) x
       ORDER BY x.id
      OFFSET v_offset ROWS FETCH NEXT v_limit ROWS ONLY;
    RETURN cur_result;
  END list_stations;

  FUNCTION get_station (p_id IN police_station.id%TYPE) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT s.id, s.police_division_id AS division_id, d.name AS division_name, s.name, s.address, s.phone,
             (SELECT COUNT(*) FROM sector sc WHERE sc.police_station_id = s.id) AS sectors,
             (SELECT COUNT(*) FROM officer o WHERE o.police_station_id = s.id) AS officers, 1 AS total_rows
        FROM police_station s JOIN police_division d ON d.id = s.police_division_id
       WHERE s.id = p_id;
    RETURN cur_result;
  END get_station;

  FUNCTION list_sectors (p_station_id IN NUMBER, p_search IN VARCHAR2,
                         p_offset IN NUMBER DEFAULT 0, p_limit IN NUMBER DEFAULT 25) RETURN SYS_REFCURSOR IS
    v_offset PLS_INTEGER := GREATEST(NVL(p_offset, 0), 0);
    v_limit  PLS_INTEGER := LEAST(GREATEST(NVL(p_limit, 25), 1), 100);
    v_search VARCHAR2(100) := UPPER(TRIM(SUBSTR(p_search, 1, 100)));
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT x.*, COUNT(*) OVER () AS total_rows
        FROM (SELECT s.id, s.police_station_id AS station_id, st.name AS station_name, s.name, s.description,
                     (SELECT COUNT(*) FROM complaint c WHERE c.sector_id = s.id) AS complaints
                FROM sector s JOIN police_station st ON st.id = s.police_station_id
               WHERE (p_station_id IS NULL OR s.police_station_id = p_station_id)
                 AND (v_search IS NULL OR INSTR(UPPER(s.name || ' ' || NVL(s.description, '')), v_search) > 0)) x
       ORDER BY x.id
      OFFSET v_offset ROWS FETCH NEXT v_limit ROWS ONLY;
    RETURN cur_result;
  END list_sectors;

  FUNCTION get_sector (p_id IN sector.id%TYPE) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT s.id, s.police_station_id AS station_id, st.name AS station_name, s.name, s.description,
             (SELECT COUNT(*) FROM complaint c WHERE c.sector_id = s.id) AS complaints, 1 AS total_rows
        FROM sector s JOIN police_station st ON st.id = s.police_station_id
       WHERE s.id = p_id;
    RETURN cur_result;
  END get_sector;

  PROCEDURE update_sector_info (p_id IN sector.id%TYPE, p_police_station_id IN sector.police_station_id%TYPE,
                                p_name IN sector.name%TYPE, p_description IN sector.description%TYPE) IS
    v_boundary   sector.boundary%TYPE;
    v_station    sector.police_station_id%TYPE;
    v_complaints PLS_INTEGER;
  BEGIN
    SAVEPOINT sp_sector;
    SELECT boundary, police_station_id INTO v_boundary, v_station FROM sector WHERE id = p_id FOR UPDATE;
    IF p_police_station_id <> v_station THEN
      SELECT COUNT(*) INTO v_complaints FROM complaint WHERE sector_id = p_id;
      IF v_complaints > 0 THEN
        RAISE_APPLICATION_ERROR(-20061, 'The sector has complaints and cannot change its station');
      END IF;
    END IF;
    pkg_geography_mgmt.modify_sector(p_id, p_police_station_id, p_name, p_description, v_boundary);
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'sector not found: ' || p_id);
    WHEN OTHERS THEN
      ROLLBACK TO sp_sector;
      RAISE;
  END update_sector_info;
END pkg_admin_query;
/

SHOW ERRORS

-- Least privilege (same pattern as script 23): the administrator executes the package, nothing else is added.
GRANT EXECUTE ON pkg_admin_query TO role_data_admin;

-- Verification (as SIGDAE)
SELECT object_name, object_type FROM user_objects WHERE status = 'INVALID';
SELECT grantee, privilege FROM user_tab_privs_made WHERE table_name = 'PKG_ADMIN_QUERY' ORDER BY grantee;
