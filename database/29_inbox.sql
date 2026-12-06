-- 29_inbox.sql
-- Run as SIGDAE (owner of the objects), connected to FREEPDB1, after scripts 12, 23 and 28.
-- Read-only package for the web application inboxes and the lookups of the complaint form. It returns the complaints of the station
-- of the officer who asks, so the web tier never reads tables and never chooses the station.
-- Error codes follow script 12: -20001 row not found.
-- 'Observed' is NOT a catalog status: observe_complaint leaves the complaint in REGISTERED and adds
-- a status_history row with the reason. Here a complaint is observed when it is REGISTERED and its
-- history has more than one row (the first row is the registration itself).
-- p_status accepts the catalog names plus the virtual value 'OBSERVED'.
SET ECHO ON

CREATE OR REPLACE PACKAGE pkg_complaint_query AS
  -- Page of complaints of the officer's station, newest first. p_status NULL = all statuses.
  -- Columns: complaint_id, registered_at, status, observed ('Y'/'N'), modality, sector_name,
  --          complainant_name, demanded_amount, currency_code, incident_address, total_rows (all pages).
  FUNCTION list_inbox (p_officer_id IN officer.id%TYPE,
                       p_status     IN VARCHAR2 DEFAULT NULL,
                       p_offset     IN NUMBER   DEFAULT 0,
                       p_limit      IN NUMBER   DEFAULT 25) RETURN SYS_REFCURSOR;

  -- Totals per status for the officer's station, for EVERY status of the catalog (0 when none),
  -- in catalog order, plus the virtual row 'OBSERVED' right after REGISTERED. Columns: status, total.
  -- 'OBSERVED' is a subset of REGISTERED: do not add it to the grand total.
  FUNCTION count_by_status (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;

  -- Lookups for the complaint form (the desk role cannot read the catalog tables).
  FUNCTION list_modalities RETURN SYS_REFCURSOR;                       -- id, name
  FUNCTION list_currencies RETURN SYS_REFCURSOR;                       -- id, code
  -- Sectors of the officer's station with a reference point (a real complaint of the sector).
  FUNCTION list_sectors (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;  -- id, name, latitude, longitude
  -- Id of the complainant with that national id, or NULL. Lets the form reuse a known person.
  FUNCTION find_complainant (p_national_id IN complainant.national_id%TYPE) RETURN complainant.id%TYPE;

  -- Where a complaint is, relative to the officer's station: 'OWN', 'OTHER' (another station) or 'NONE'.
  FUNCTION complaint_scope (p_officer_id IN officer.id%TYPE,
                            p_complaint_id IN complaint.id%TYPE) RETURN VARCHAR2;
  -- One row with the complaint detail (RN04 applied); no rows unless the scope is 'OWN'.
  -- Columns: complaint_id, registered_at, occurred_at, status, observed, modality, sector_name,
  --   complainant_name, demanded_amount, currency_code, payment_frequency, incident_address,
  --   description, registered_by, principal_id, principal_name.
  FUNCTION get_detail (p_officer_id IN officer.id%TYPE,
                       p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR;
  -- Status history, oldest first. Columns: status, officer_name, changed_at, remarks.
  FUNCTION get_timeline (p_officer_id IN officer.id%TYPE,
                         p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR;
  -- Investigators of the officer's station with their active cases (v_detective_workload) and the
  -- limit. Columns: id, cip, first_name, last_name, rank_name, active_cases, case_limit.
  FUNCTION list_detectives (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;
END pkg_complaint_query;
/

CREATE OR REPLACE PACKAGE BODY pkg_complaint_query AS

  FUNCTION station_of (p_officer_id IN officer.id%TYPE) RETURN officer.police_station_id%TYPE IS
    v_station officer.police_station_id%TYPE;
  BEGIN
    SELECT police_station_id INTO v_station FROM officer WHERE id = p_officer_id;
    RETURN v_station;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'officer not found: ' || p_officer_id);
  END station_of;

  FUNCTION list_inbox (p_officer_id IN officer.id%TYPE,
                       p_status     IN VARCHAR2 DEFAULT NULL,
                       p_offset     IN NUMBER   DEFAULT 0,
                       p_limit      IN NUMBER   DEFAULT 25) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    v_offset  PLS_INTEGER := GREATEST(NVL(p_offset, 0), 0);
    v_limit   PLS_INTEGER := LEAST(GREATEST(NVL(p_limit, 25), 1), 100);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT x.*, COUNT(*) OVER () AS total_rows
        FROM (SELECT c.id AS complaint_id, c.registered_at, st.name AS status,
                     CASE WHEN st.name = 'REGISTERED'
                           AND (SELECT COUNT(*) FROM status_history h WHERE h.complaint_id = c.id) > 1
                          THEN 'Y' ELSE 'N' END AS observed,
                     m.name AS modality, sc.name AS sector_name,
                     CASE WHEN cp.id IS NULL THEN 'ANONYMOUS'
                          WHEN c.identity_protected = 'Y' THEN 'PROTECTED'      -- RN04
                          ELSE cp.first_name || ' ' || cp.last_name END AS complainant_name,
                     c.demanded_amount, cu.code AS currency_code, c.incident_address
                FROM complaint c
                JOIN complaint_status st ON st.id = c.complaint_status_id
                JOIN extortion_modality m ON m.id = c.extortion_modality_id
                JOIN sector sc ON sc.id = c.sector_id
                LEFT JOIN complainant cp ON cp.id = c.complainant_id
                LEFT JOIN currency cu ON cu.id = c.currency_id
               WHERE c.police_station_id = v_station) x
       WHERE p_status IS NULL
          OR (p_status = 'OBSERVED' AND x.observed = 'Y')
          OR (p_status <> 'OBSERVED' AND x.status = p_status)
       ORDER BY x.registered_at DESC, x.complaint_id DESC
      OFFSET v_offset ROWS FETCH NEXT v_limit ROWS ONLY;
    RETURN cur_result;
  END list_inbox;

  FUNCTION count_by_status (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT status, total FROM (
        SELECT st.name AS status, COUNT(c.id) AS total, st.id * 10 AS sort_key
          FROM complaint_status st
          LEFT JOIN complaint c ON c.complaint_status_id = st.id
                               AND c.police_station_id = v_station
         GROUP BY st.id, st.name
        UNION ALL
        SELECT 'OBSERVED', COUNT(*), 15
          FROM complaint c
          JOIN complaint_status st ON st.id = c.complaint_status_id
         WHERE c.police_station_id = v_station AND st.name = 'REGISTERED'
           AND (SELECT COUNT(*) FROM status_history h WHERE h.complaint_id = c.id) > 1)
       ORDER BY sort_key;
    RETURN cur_result;
  END count_by_status;

  FUNCTION list_modalities RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR SELECT id, name FROM extortion_modality ORDER BY id;
    RETURN cur_result;
  END list_modalities;

  FUNCTION list_currencies RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR SELECT id, code FROM currency ORDER BY id;
    RETURN cur_result;
  END list_currencies;

  FUNCTION list_sectors (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT s.id, s.name,
             MIN(c.latitude)  KEEP (DENSE_RANK FIRST ORDER BY c.id) AS latitude,
             MIN(c.longitude) KEEP (DENSE_RANK FIRST ORDER BY c.id) AS longitude
        FROM sector s
        JOIN complaint c ON c.sector_id = s.id
       WHERE s.police_station_id = v_station
       GROUP BY s.id, s.name
       ORDER BY s.id;
    RETURN cur_result;
  END list_sectors;

  FUNCTION find_complainant (p_national_id IN complainant.national_id%TYPE) RETURN complainant.id%TYPE IS
    v_id complainant.id%TYPE;
  BEGIN
    SELECT id INTO v_id FROM complainant WHERE national_id = p_national_id;
    RETURN v_id;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RETURN NULL;
  END find_complainant;
  FUNCTION complaint_scope (p_officer_id IN officer.id%TYPE,
                            p_complaint_id IN complaint.id%TYPE) RETURN VARCHAR2 IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    v_other   complaint.police_station_id%TYPE;
  BEGIN
    SELECT police_station_id INTO v_other FROM complaint WHERE id = p_complaint_id;
    RETURN CASE WHEN v_other = v_station THEN 'OWN' ELSE 'OTHER' END;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RETURN 'NONE';
  END complaint_scope;

  FUNCTION get_detail (p_officer_id IN officer.id%TYPE,
                       p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT c.id AS complaint_id, c.registered_at, c.occurred_at, st.name AS status,
             CASE WHEN st.name = 'REGISTERED'
                   AND (SELECT COUNT(*) FROM status_history h WHERE h.complaint_id = c.id) > 1
                  THEN 'Y' ELSE 'N' END AS observed,
             m.name AS modality, sc.name AS sector_name,
             CASE WHEN cp.id IS NULL THEN 'ANONYMOUS'
                  WHEN c.identity_protected = 'Y' THEN 'PROTECTED'          -- RN04
                  ELSE cp.first_name || ' ' || cp.last_name END AS complainant_name,
             c.demanded_amount, cu.code AS currency_code, c.payment_frequency,
             c.incident_address, c.description,
             ro.first_name || ' ' || ro.last_name AS registered_by,
             pr.id AS principal_id, pr.first_name || ' ' || pr.last_name AS principal_name
        FROM complaint c
        JOIN complaint_status st ON st.id = c.complaint_status_id
        JOIN extortion_modality m ON m.id = c.extortion_modality_id
        JOIN sector sc ON sc.id = c.sector_id
        JOIN officer ro ON ro.id = c.officer_id
        LEFT JOIN complainant cp ON cp.id = c.complainant_id
        LEFT JOIN currency cu ON cu.id = c.currency_id
        LEFT JOIN assignment a ON a.complaint_id = c.id AND a.assignment_role = 'PRIMARY'
        LEFT JOIN officer pr ON pr.id = a.officer_id
       WHERE c.id = p_complaint_id AND c.police_station_id = v_station;
    RETURN cur_result;
  END get_detail;

  FUNCTION get_timeline (p_officer_id IN officer.id%TYPE,
                         p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT st.name AS status, o.first_name || ' ' || o.last_name AS officer_name,
             h.changed_at, h.remarks
        FROM status_history h
        JOIN complaint c ON c.id = h.complaint_id
        JOIN complaint_status st ON st.id = h.complaint_status_id
        JOIN officer o ON o.id = h.officer_id
       WHERE h.complaint_id = p_complaint_id AND c.police_station_id = v_station
       ORDER BY h.changed_at, h.id;
    RETURN cur_result;
  END get_timeline;

  FUNCTION list_detectives (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT o.id, o.cip, o.first_name, o.last_name, r.name AS rank_name,
             NVL(w.active_cases, 0) AS active_cases,
             pkg_complaint_rules.max_active_cases AS case_limit
        FROM officer o
        JOIN police_rank r ON r.id = o.police_rank_id
        JOIN specialty sp ON sp.id = o.specialty_id
        LEFT JOIN v_detective_workload w ON w.officer_id = o.id
       WHERE o.police_station_id = v_station AND o.status = 'ACTIVE'
         AND sp.name = 'INVESTIGATION' AND r.name <> 'COMMANDER'
       ORDER BY NVL(w.active_cases, 0), o.last_name, o.first_name, o.id;
    RETURN cur_result;
  END list_detectives;
END pkg_complaint_query;
/

SHOW ERRORS

-- Least privilege (same pattern as script 23): execute only, never tables.
GRANT EXECUTE ON pkg_complaint_query TO role_station_desk;
GRANT EXECUTE ON pkg_complaint_query TO role_commissioner;
GRANT EXECUTE ON pkg_complaint_query TO role_investigator;

-- Verification (as SIGDAE): first page for the desk officer 655 (station 1), then the totals
VARIABLE c REFCURSOR
EXEC :c := pkg_complaint_query.list_inbox(655, NULL, 0, 5)
PRINT c
VARIABLE t REFCURSOR
EXEC :t := pkg_complaint_query.count_by_status(655)
PRINT t

SELECT grantee, privilege FROM user_tab_privs_made
 WHERE table_name = 'PKG_COMPLAINT_QUERY' ORDER BY grantee;
