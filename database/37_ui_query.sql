-- 37_ui_query.sql
-- Run as SIGDAE, connected to FREEPDB1, after scripts 12, 13, 29, 31, 32 and 36.
-- READ-ONLY package pkg_ui_query for the screens of the web application. It creates one package and grants it;
-- it changes no table, no existing package and no existing grant. Idempotent (CREATE OR REPLACE).
--
-- Who gets what:
--   GRANT EXECUTE ON pkg_ui_query TO role_station_desk, role_commissioner, role_investigator
--   (the roles still have no access to tables; every function is scoped by the station of p_officer_id,
--    the same convention as pkg_complaint_query).
--
-- Rules documented here (also in CAMBIOS_UI.md):
--  * OBSERVED (new definition, D10): a REGISTERED complaint with more than one status_history row whose LAST row is
--    not a correction. A correction is a REGISTERED row whose remarks start with 'Corrected: ' (written by
--    pkg_ui_workflow.correct_complaint, script 38). Complaints observed before this script keep working: their last
--    row is the observation, not a correction.
--  * PRIORITY (D1, in Peruvian soles; USD is converted at 3.80 per dollar):
--      NONE   = RESOLVED or ARCHIVED
--      HIGH   = amount >= S/ 18 000, or waiting for a decision (REGISTERED / VALIDATED_BY_STATION) for more than 900 days
--      LOW    = amount < S/ 6 000 (or no amount) and not waiting more than 540 days
--      MEDIUM = everything else
--    The thresholds are the four constants at the top of the package specification.
--  * RN04: complainant names are only returned when the identity is not protected, and the text search never
--    looks at the names of protected or anonymous complainants.
--  * Times are stored as the server wrote them with SYSTIMESTAMP, which the application treats as UTC (the database
--    server runs in UTC: see the first verification query). "Now", "today" and "yesterday" in Lima are computed with
--    CAST(SYSTIMESTAMP AT TIME ZONE 'America/Lima' AS DATE), which does not depend on the session time zone; a stored
--    value is converted with FROM_TZ(value, 'UTC') AT TIME ZONE 'America/Lima'. Elapsed days (priority) subtract
--    CAST(SYSTIMESTAMP AS DATE) from the stored value, the same basis the value was written with.
-- Status filter values accepted by search_inbox: a catalog status name, or the virtual values
--   OBSERVED, WAITING_VALIDATION (REGISTERED and not observed), IN_PROGRESS (VALIDATED_BY_STATION, UNDER_INVESTIGATION,
--   INTERVENTION_SCHEDULED, REFERRED_TO_PROSECUTOR), HAS_REQUEST (pending archive/referral request) and
--   PENDING_ACTION (WAITING_VALIDATION, VALIDATED_BY_STATION or HAS_REQUEST).
SET ECHO ON

CREATE OR REPLACE PACKAGE pkg_ui_query AS
  c_usd_rate       CONSTANT NUMBER := 3.80;
  c_high_amount    CONSTANT NUMBER := 18000;   -- soles
  c_low_amount     CONSTANT NUMBER := 6000;    -- soles
  c_high_wait_days CONSTANT NUMBER := 900;
  c_low_wait_days  CONSTANT NUMBER := 540;

  -- Upper case without accents (A E I O U U N for the accented A E I O U, the u with diaeresis and the n with tilde), for searching.
  -- Any other character is left as it is.
  FUNCTION fold (p_text IN VARCHAR2) RETURN VARCHAR2 DETERMINISTIC;
  -- Spanish name of a modality code (same names as the application).
  FUNCTION modality_es (p_name IN VARCHAR2) RETURN VARCHAR2 DETERMINISTIC;
  -- HIGH, MEDIUM, LOW or NONE (rule above).
  FUNCTION priority_of (p_status IN VARCHAR2, p_registered_at IN TIMESTAMP,
                        p_amount IN NUMBER, p_currency IN VARCHAR2) RETURN VARCHAR2;

  -- Inbox of the officer's station with text search. Columns, in this order: complaint_id, registered_at, status,
  -- observed (Y/N), observation (last history remark), modality, sector_name, complainant_name (RN04 applied),
  -- demanded_amount, currency_code, incident_address, priority (HIGH, MEDIUM, LOW, NONE; computed by priority_of in
  -- the query), state_since (time of the last status_history row), detective_name, pending_request
  -- (ARCHIVE, REFERRAL or null), total_rows.
  FUNCTION search_inbox (p_officer_id IN officer.id%TYPE, p_status IN VARCHAR2 DEFAULT NULL,
                         p_text IN VARCHAR2 DEFAULT NULL, p_modality_id IN NUMBER DEFAULT NULL,
                         p_offset IN NUMBER DEFAULT 0, p_limit IN NUMBER DEFAULT 25) RETURN SYS_REFCURSOR;
  -- Totals per catalog status plus the virtual rows OBSERVED, WAITING_VALIDATION and IN_PROGRESS.
  -- Columns (3): status, total, sort_key (the order of the rows).
  FUNCTION count_by_status_v2 (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;
  -- Complaints registered per Lima day for the last p_days days, zero days included. Columns: lima_day, total.
  FUNCTION registered_by_day (p_officer_id IN officer.id%TYPE, p_days IN NUMBER DEFAULT 7) RETURN SYS_REFCURSOR;
  -- One row of movements of today and yesterday (Lima). Columns: registered_today, registered_yesterday,
  -- observed_today, corrected_today, validated_today, closed_today.
  FUNCTION day_movements (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;
  -- Sector polygons of the officer's station as GeoJSON. Columns: sector_id, sector_name, geojson.
  FUNCTION list_station_sectors_geojson (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;
  -- Points of the station's most recent complaints, without personal data. Columns: complaint_id, latitude,
  -- longitude, modality, status, priority.
  FUNCTION list_station_points (p_officer_id IN officer.id%TYPE, p_limit IN NUMBER DEFAULT 400) RETURN SYS_REFCURSOR;
  -- Station log (libro de ocurrencias): last status_history rows. The folio is status_history.id.
  -- Columns: history_id, changed_at, complaint_id, action (REGISTER, OBSERVE, CORRECT, VALIDATE, ASSIGN, PROGRESS,
  -- SCHEDULE, REFER, RESOLVE, ARCHIVE), first_name, last_name, rank_name, remarks.
  FUNCTION list_station_log (p_officer_id IN officer.id%TYPE, p_limit IN NUMBER DEFAULT 20) RETURN SYS_REFCURSOR;
  -- Notices for the bell. Commander: pending requests, validated without detective, oldest waiting for validation.
  -- Any other officer: observed complaints. Columns: kind, complaint_id, event_at, detail.
  FUNCTION list_notifications (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;
END pkg_ui_query;
/

CREATE OR REPLACE PACKAGE BODY pkg_ui_query AS

  FUNCTION station_of (p_officer_id IN officer.id%TYPE) RETURN officer.police_station_id%TYPE IS
    v_station officer.police_station_id%TYPE;
  BEGIN
    SELECT police_station_id INTO v_station FROM officer WHERE id = p_officer_id;
    RETURN v_station;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'officer not found: ' || p_officer_id);
  END station_of;

  -- Start (UTC) of the Lima day that began p_days_ago days ago.
  FUNCTION lima_day_start (p_days_ago IN NUMBER) RETURN TIMESTAMP IS
    v_lima_midnight DATE :=
      TRUNC(CAST(SYSTIMESTAMP AT TIME ZONE 'America/Lima' AS DATE)) - p_days_ago;
  BEGIN
    RETURN CAST(FROM_TZ(CAST(v_lima_midnight AS TIMESTAMP), 'America/Lima') AT TIME ZONE 'UTC' AS TIMESTAMP);
  END lima_day_start;

  FUNCTION fold (p_text IN VARCHAR2) RETURN VARCHAR2 DETERMINISTIC IS
  BEGIN
    RETURN TRANSLATE(UPPER(p_text), TO_CHAR(UNISTR('\00C1\00C9\00CD\00D3\00DA\00DC\00D1')), 'AEIOUUN');
  END fold;

  FUNCTION modality_es (p_name IN VARCHAR2) RETURN VARCHAR2 DETERMINISTIC IS
  BEGIN
    RETURN CASE p_name
             WHEN 'BUSINESS_PROTECTION_FEE' THEN 'Cobro de cupos a negocios'
             WHEN 'PHONE_EXTORTION' THEN UNISTR('Extorsi\00F3n telef\00F3nica')
             WHEN 'BUS_STOP_COLLECTION' THEN 'Cobro a transportistas'
             WHEN 'LOAN_SHARK_COLLECTION' THEN UNISTR('Pr\00E9stamo \00ABgota a gota\00BB')
             WHEN 'PROPERTY_DAMAGE_ATTACK' THEN 'Atentado contra la propiedad'
             ELSE p_name
           END;
  END modality_es;

  FUNCTION priority_of (p_status IN VARCHAR2, p_registered_at IN TIMESTAMP,
                        p_amount IN NUMBER, p_currency IN VARCHAR2) RETURN VARCHAR2 IS
    v_soles   NUMBER := NVL(p_amount, 0) * CASE WHEN p_currency = 'USD' THEN c_usd_rate ELSE 1 END;
    v_days    NUMBER := CAST(SYSTIMESTAMP AS DATE) - CAST(p_registered_at AS DATE);   -- same basis as the stored value
    v_waiting BOOLEAN := p_status IN ('REGISTERED', 'VALIDATED_BY_STATION');
  BEGIN
    IF p_status IN ('RESOLVED', 'ARCHIVED') THEN
      RETURN 'NONE';
    END IF;
    IF v_soles >= c_high_amount OR (v_waiting AND v_days > c_high_wait_days) THEN
      RETURN 'HIGH';
    END IF;
    IF v_soles < c_low_amount AND NOT (v_waiting AND v_days > c_low_wait_days) THEN
      RETURN 'LOW';
    END IF;
    RETURN 'MEDIUM';
  END priority_of;

  FUNCTION search_inbox (p_officer_id IN officer.id%TYPE, p_status IN VARCHAR2 DEFAULT NULL,
                         p_text IN VARCHAR2 DEFAULT NULL, p_modality_id IN NUMBER DEFAULT NULL,
                         p_offset IN NUMBER DEFAULT 0, p_limit IN NUMBER DEFAULT 25) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    v_offset  PLS_INTEGER := GREATEST(NVL(p_offset, 0), 0);
    v_limit   PLS_INTEGER := LEAST(GREATEST(NVL(p_limit, 25), 1), 100);
    v_text    VARCHAR2(100) := fold(TRIM(SUBSTR(p_text, 1, 100)));
    v_like    VARCHAR2(220);
    v_id      VARCHAR2(20);
    v_status  VARCHAR2(40) := p_status;
    cur_result SYS_REFCURSOR;
  BEGIN
    IF v_text IS NOT NULL THEN
      v_like := '%' || REPLACE(REPLACE(REPLACE(v_text, '\', '\\'), '%', '\%'), '_', '\_') || '%';
      -- «31708», «31708-2026» or the start of a number
      IF REGEXP_LIKE(v_text, '^[0-9]+(-[0-9]{4})?$') THEN
        v_id := REGEXP_SUBSTR(v_text, '^[0-9]+');
      END IF;
    END IF;
    OPEN cur_result FOR
      SELECT x.complaint_id, x.registered_at, x.status, x.observed, x.observation, x.modality, x.sector_name,
             x.complainant_name, x.demanded_amount, x.currency_code, x.incident_address, x.priority, x.state_since,
             x.detective_name, x.pending_request, COUNT(*) OVER () AS total_rows
        FROM (SELECT c.id AS complaint_id, c.registered_at, st.name AS status,
                     CASE WHEN st.name = 'REGISTERED'
                           AND (SELECT COUNT(*) FROM status_history h WHERE h.complaint_id = c.id) > 1
                           AND NOT EXISTS (SELECT 1 FROM status_history h2
                                            WHERE h2.complaint_id = c.id
                                              AND h2.id = (SELECT MAX(h3.id) FROM status_history h3 WHERE h3.complaint_id = c.id)
                                              AND h2.remarks LIKE 'Corrected: %')
                          THEN 'Y' ELSE 'N' END AS observed,
                     (SELECT h4.remarks FROM status_history h4
                       WHERE h4.id = (SELECT MAX(h5.id) FROM status_history h5 WHERE h5.complaint_id = c.id)) AS observation,
                     m.name AS modality, sc.name AS sector_name,
                     CASE WHEN cp.id IS NULL THEN 'ANONYMOUS'
                          WHEN c.identity_protected = 'Y' THEN 'PROTECTED'      -- RN04
                          ELSE cp.first_name || ' ' || cp.last_name END AS complainant_name,
                     c.demanded_amount, cu.code AS currency_code, c.incident_address,
                     (SELECT MAX(h6.changed_at) FROM status_history h6 WHERE h6.complaint_id = c.id) AS state_since,
                     (SELECT o.first_name || ' ' || o.last_name
                        FROM assignment a JOIN officer o ON o.id = a.officer_id
                       WHERE a.complaint_id = c.id AND a.assignment_role = 'PRIMARY'
                       FETCH FIRST 1 ROW ONLY) AS detective_name,
                     (SELECT r.request_type FROM case_request r
                       WHERE r.complaint_id = c.id AND r.status = 'PENDING'
                       FETCH FIRST 1 ROW ONLY) AS pending_request,
                     priority_of(st.name, c.registered_at, c.demanded_amount, cu.code) AS priority,
                     CASE WHEN cp.id IS NOT NULL AND c.identity_protected = 'N'
                          THEN fold(cp.first_name || ' ' || cp.last_name) END AS complainant_search
                FROM complaint c
                JOIN complaint_status st ON st.id = c.complaint_status_id
                JOIN extortion_modality m ON m.id = c.extortion_modality_id
                JOIN sector sc ON sc.id = c.sector_id
                LEFT JOIN complainant cp ON cp.id = c.complainant_id
                LEFT JOIN currency cu ON cu.id = c.currency_id
               WHERE c.police_station_id = v_station
                 AND (p_modality_id IS NULL OR c.extortion_modality_id = p_modality_id)) x
       WHERE (v_status IS NULL
              OR (v_status = 'OBSERVED' AND x.observed = 'Y')
              OR (v_status = 'WAITING_VALIDATION' AND x.status = 'REGISTERED' AND x.observed = 'N')
              OR (v_status = 'IN_PROGRESS' AND x.status IN ('VALIDATED_BY_STATION', 'UNDER_INVESTIGATION',
                                                            'INTERVENTION_SCHEDULED', 'REFERRED_TO_PROSECUTOR'))
              OR (v_status = 'HAS_REQUEST' AND x.pending_request IS NOT NULL)
              OR (v_status = 'PENDING_ACTION' AND ((x.status = 'REGISTERED' AND x.observed = 'N')
                                                   OR x.status = 'VALIDATED_BY_STATION'
                                                   OR x.pending_request IS NOT NULL))
              OR (v_status NOT IN ('OBSERVED', 'WAITING_VALIDATION', 'IN_PROGRESS', 'HAS_REQUEST', 'PENDING_ACTION')
                  AND x.status = v_status))
         AND (v_text IS NULL
              OR (v_id IS NOT NULL AND TO_CHAR(x.complaint_id) LIKE v_id || '%')
              OR fold(x.incident_address) LIKE v_like ESCAPE '\'
              OR fold(x.sector_name) LIKE v_like ESCAPE '\'
              OR fold(modality_es(x.modality)) LIKE v_like ESCAPE '\'
              OR x.complainant_search LIKE v_like ESCAPE '\')
       ORDER BY x.registered_at DESC, x.complaint_id DESC
      OFFSET v_offset ROWS FETCH NEXT v_limit ROWS ONLY;
    RETURN cur_result;
  END search_inbox;

  FUNCTION count_by_status_v2 (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      WITH per_status AS (
        SELECT complaint_status_id, COUNT(*) AS total
          FROM complaint WHERE police_station_id = v_station GROUP BY complaint_status_id),
      obs AS (
        SELECT COUNT(*) AS total
          FROM complaint c JOIN complaint_status st ON st.id = c.complaint_status_id
         WHERE c.police_station_id = v_station AND st.name = 'REGISTERED'
           AND (SELECT COUNT(*) FROM status_history h WHERE h.complaint_id = c.id) > 1
           AND NOT EXISTS (SELECT 1 FROM status_history h2
                            WHERE h2.complaint_id = c.id
                              AND h2.id = (SELECT MAX(h3.id) FROM status_history h3 WHERE h3.complaint_id = c.id)
                              AND h2.remarks LIKE 'Corrected: %'))
      SELECT s.name AS status, NVL(p.total, 0) AS total, s.id AS sort_key
        FROM complaint_status s LEFT JOIN per_status p ON p.complaint_status_id = s.id
      UNION ALL
      SELECT 'OBSERVED', (SELECT total FROM obs), 15 FROM dual
      UNION ALL
      SELECT 'WAITING_VALIDATION',
             NVL((SELECT p.total FROM per_status p JOIN complaint_status s ON s.id = p.complaint_status_id
                   WHERE s.name = 'REGISTERED'), 0) - (SELECT total FROM obs), 16 FROM dual
      UNION ALL
      SELECT 'IN_PROGRESS', NVL((SELECT SUM(p.total) FROM per_status p JOIN complaint_status s ON s.id = p.complaint_status_id
                                  WHERE s.name IN ('VALIDATED_BY_STATION', 'UNDER_INVESTIGATION',
                                                   'INTERVENTION_SCHEDULED', 'REFERRED_TO_PROSECUTOR')), 0), 17 FROM dual
      ORDER BY sort_key;
    RETURN cur_result;
  END count_by_status_v2;

  FUNCTION registered_by_day (p_officer_id IN officer.id%TYPE, p_days IN NUMBER DEFAULT 7) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    v_days    PLS_INTEGER := LEAST(GREATEST(NVL(p_days, 7), 1), 90);
    v_from    TIMESTAMP := lima_day_start(v_days - 1);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT d.lima_day, NVL(x.total, 0) AS total
        FROM (SELECT TRUNC(CAST(SYSTIMESTAMP AT TIME ZONE 'America/Lima' AS DATE)) - (v_days - LEVEL) AS lima_day
                FROM dual CONNECT BY LEVEL <= v_days) d
        LEFT JOIN (SELECT TRUNC(CAST(FROM_TZ(c.registered_at, 'UTC') AT TIME ZONE 'America/Lima' AS DATE)) AS lima_day,
                          COUNT(*) AS total
                     FROM complaint c
                    WHERE c.police_station_id = v_station AND c.registered_at >= v_from
                    GROUP BY TRUNC(CAST(FROM_TZ(c.registered_at, 'UTC') AT TIME ZONE 'America/Lima' AS DATE))) x
               ON x.lima_day = d.lima_day
       ORDER BY d.lima_day;
    RETURN cur_result;
  END registered_by_day;

  FUNCTION day_movements (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    v_today   TIMESTAMP := lima_day_start(0);
    v_yest    TIMESTAMP := lima_day_start(1);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT NVL(SUM(CASE WHEN k = 'REG' AND ts >= v_today THEN 1 ELSE 0 END), 0) AS registered_today,
             NVL(SUM(CASE WHEN k = 'REG' AND ts < v_today THEN 1 ELSE 0 END), 0) AS registered_yesterday,
             NVL(SUM(CASE WHEN k = 'OBS' AND ts >= v_today THEN 1 ELSE 0 END), 0) AS observed_today,
             NVL(SUM(CASE WHEN k = 'COR' AND ts >= v_today THEN 1 ELSE 0 END), 0) AS corrected_today,
             NVL(SUM(CASE WHEN k = 'VAL' AND ts >= v_today THEN 1 ELSE 0 END), 0) AS validated_today,
             NVL(SUM(CASE WHEN k = 'CLO' AND ts >= v_today THEN 1 ELSE 0 END), 0) AS closed_today
        FROM (SELECT h.changed_at AS ts,
                     CASE WHEN st.name = 'REGISTERED' THEN
                            CASE WHEN h.id = (SELECT MIN(h2.id) FROM status_history h2 WHERE h2.complaint_id = h.complaint_id) THEN 'REG'
                                 WHEN h.remarks LIKE 'Corrected: %' THEN 'COR'
                                 ELSE 'OBS' END
                          WHEN st.name = 'VALIDATED_BY_STATION' THEN 'VAL'
                          WHEN st.name IN ('RESOLVED', 'ARCHIVED') THEN 'CLO'
                          ELSE 'OTH' END AS k
                FROM status_history h
                JOIN complaint c ON c.id = h.complaint_id
                JOIN complaint_status st ON st.id = h.complaint_status_id
               WHERE c.police_station_id = v_station AND h.changed_at >= v_yest);
    RETURN cur_result;
  END day_movements;

  FUNCTION list_station_sectors_geojson (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT s.id AS sector_id, s.name AS sector_name, SDO_UTIL.TO_GEOJSON(s.boundary) AS geojson
        FROM sector s WHERE s.police_station_id = v_station ORDER BY s.id;
    RETURN cur_result;
  END list_station_sectors_geojson;

  FUNCTION list_station_points (p_officer_id IN officer.id%TYPE, p_limit IN NUMBER DEFAULT 400) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    v_limit   PLS_INTEGER := LEAST(GREATEST(NVL(p_limit, 400), 1), 1000);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT c.id AS complaint_id, c.latitude, c.longitude, m.name AS modality, st.name AS status,
             priority_of(st.name, c.registered_at, c.demanded_amount, cu.code) AS priority
        FROM complaint c
        JOIN complaint_status st ON st.id = c.complaint_status_id
        JOIN extortion_modality m ON m.id = c.extortion_modality_id
        LEFT JOIN currency cu ON cu.id = c.currency_id
       WHERE c.police_station_id = v_station
       ORDER BY c.registered_at DESC, c.id DESC
       FETCH FIRST v_limit ROWS ONLY;
    RETURN cur_result;
  END list_station_points;

  FUNCTION list_station_log (p_officer_id IN officer.id%TYPE, p_limit IN NUMBER DEFAULT 20) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    v_limit   PLS_INTEGER := LEAST(GREATEST(NVL(p_limit, 20), 1), 100);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT h.id AS history_id, h.changed_at, h.complaint_id,
             CASE st.name
               WHEN 'REGISTERED' THEN
                 CASE WHEN h.id = (SELECT MIN(h2.id) FROM status_history h2 WHERE h2.complaint_id = h.complaint_id) THEN 'REGISTER'
                      WHEN h.remarks LIKE 'Corrected: %' THEN 'CORRECT'
                      ELSE 'OBSERVE' END
               WHEN 'VALIDATED_BY_STATION' THEN 'VALIDATE'
               WHEN 'UNDER_INVESTIGATION' THEN
                 CASE WHEN h.remarks = 'Principal detective assigned' OR h.remarks LIKE 'Step %' THEN 'ASSIGN' ELSE 'PROGRESS' END
               WHEN 'INTERVENTION_SCHEDULED' THEN 'SCHEDULE'
               WHEN 'REFERRED_TO_PROSECUTOR' THEN 'REFER'
               WHEN 'RESOLVED' THEN 'RESOLVE'
               WHEN 'ARCHIVED' THEN 'ARCHIVE'
             END AS action,
             o.first_name, o.last_name, r.name AS rank_name, h.remarks
        FROM status_history h
        JOIN complaint c ON c.id = h.complaint_id
        JOIN complaint_status st ON st.id = h.complaint_status_id
        JOIN officer o ON o.id = h.officer_id
        JOIN police_rank r ON r.id = o.police_rank_id
       WHERE c.police_station_id = v_station
       ORDER BY h.changed_at DESC, h.id DESC
       FETCH FIRST v_limit ROWS ONLY;
    RETURN cur_result;
  END list_station_log;

  FUNCTION list_notifications (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station   officer.police_station_id%TYPE := station_of(p_officer_id);
    v_commander NUMBER;
    cur_result  SYS_REFCURSOR;
  BEGIN
    SELECT COUNT(*) INTO v_commander
      FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
     WHERE o.id = p_officer_id AND r.name = 'COMMANDER';
    IF v_commander = 1 THEN
      OPEN cur_result FOR
        SELECT kind, complaint_id, event_at, detail FROM (
          SELECT 'REQUEST' AS kind, r.complaint_id, r.requested_at AS event_at, r.request_type AS detail
            FROM case_request r JOIN complaint c ON c.id = r.complaint_id
           WHERE c.police_station_id = v_station AND r.status = 'PENDING'
           ORDER BY r.requested_at FETCH FIRST 5 ROWS ONLY)
        UNION ALL
        SELECT kind, complaint_id, event_at, detail FROM (
          SELECT 'NO_DETECTIVE' AS kind, c.id AS complaint_id,
                 (SELECT MAX(h.changed_at) FROM status_history h WHERE h.complaint_id = c.id) AS event_at, CAST(NULL AS VARCHAR2(300)) AS detail
            FROM complaint c JOIN complaint_status st ON st.id = c.complaint_status_id
           WHERE c.police_station_id = v_station AND st.name = 'VALIDATED_BY_STATION'
           ORDER BY c.registered_at FETCH FIRST 5 ROWS ONLY)
        UNION ALL
        SELECT kind, complaint_id, event_at, detail FROM (
          SELECT 'WAITING' AS kind, c.id AS complaint_id, c.registered_at AS event_at, CAST(NULL AS VARCHAR2(300)) AS detail
            FROM complaint c JOIN complaint_status st ON st.id = c.complaint_status_id
           WHERE c.police_station_id = v_station AND st.name = 'REGISTERED'
             AND ((SELECT COUNT(*) FROM status_history h WHERE h.complaint_id = c.id) = 1
                  OR EXISTS (SELECT 1 FROM status_history h2
                              WHERE h2.complaint_id = c.id
                                AND h2.id = (SELECT MAX(h3.id) FROM status_history h3 WHERE h3.complaint_id = c.id)
                                AND h2.remarks LIKE 'Corrected: %'))
           ORDER BY c.registered_at FETCH FIRST 5 ROWS ONLY);
    ELSE
      OPEN cur_result FOR
        SELECT 'OBSERVED' AS kind, c.id AS complaint_id,
               (SELECT MAX(h.changed_at) FROM status_history h WHERE h.complaint_id = c.id) AS event_at,
               (SELECT h4.remarks FROM status_history h4
                 WHERE h4.id = (SELECT MAX(h5.id) FROM status_history h5 WHERE h5.complaint_id = c.id)) AS detail
          FROM complaint c JOIN complaint_status st ON st.id = c.complaint_status_id
         WHERE c.police_station_id = v_station AND st.name = 'REGISTERED'
           AND (SELECT COUNT(*) FROM status_history h WHERE h.complaint_id = c.id) > 1
           AND NOT EXISTS (SELECT 1 FROM status_history h2
                            WHERE h2.complaint_id = c.id
                              AND h2.id = (SELECT MAX(h3.id) FROM status_history h3 WHERE h3.complaint_id = c.id)
                              AND h2.remarks LIKE 'Corrected: %')
         ORDER BY event_at DESC
         FETCH FIRST 10 ROWS ONLY;
    END IF;
    RETURN cur_result;
  END list_notifications;

END pkg_ui_query;
/
SHOW ERRORS

GRANT EXECUTE ON pkg_ui_query TO role_station_desk;
GRANT EXECUTE ON pkg_ui_query TO role_commissioner;
GRANT EXECUTE ON pkg_ui_query TO role_investigator;

-- ============================================================================
-- Verification (read-only). Expected:
--   fold          -> BRENA RIOS, all_accents -> AEIOUUN AEIOUUN, question_marks -> 0
--   priority_of   -> HIGH for a REGISTERED complaint of 2024 without amount; NONE for RESOLVED;
--                    LOW for a recent one of S/ 100; HIGH for USD 5 000 (19 000 soles)
--   distribution of the active complaints: about 18 % HIGH, 36 % MEDIUM, 46 % LOW (test complaints included)
--   count_by_status_v2(1): the 7 statuses plus OBSERVED, WAITING_VALIDATION, IN_PROGRESS
-- ============================================================================
SET SERVEROUTPUT ON
-- The application and this package assume that the server writes SYSTIMESTAMP in UTC. Expected: DBTIMEZONE
-- +00:00 (or UTC) and a server time 5 hours ahead of Lima.
SELECT DBTIMEZONE AS db_timezone, SESSIONTIMEZONE AS session_timezone,
       TO_CHAR(SYSTIMESTAMP, 'YYYY-MM-DD HH24:MI TZR') AS server_now,
       TO_CHAR(SYSTIMESTAMP AT TIME ZONE 'America/Lima', 'YYYY-MM-DD HH24:MI TZR') AS lima_now
  FROM dual;
SELECT pkg_ui_query.fold(UNISTR('Bre\00F1a R\00EDos')) AS fold,
       pkg_ui_query.fold(UNISTR('\00E1\00E9\00ED\00F3\00FA\00FC\00F1 \00C1\00C9\00CD\00D3\00DA\00DC\00D1')) AS all_accents,
       INSTR(pkg_ui_query.fold(UNISTR('Bre\00F1a R\00EDos \00C1\00E9\00F1\00FC')), '?') AS question_marks
  FROM dual;
SELECT pkg_ui_query.priority_of('REGISTERED', TIMESTAMP '2024-01-01 00:00:00', NULL, NULL) AS p1,
       pkg_ui_query.priority_of('RESOLVED', TIMESTAMP '2024-01-01 00:00:00', 99999, 'PEN') AS p2,
       pkg_ui_query.priority_of('UNDER_INVESTIGATION', SYSTIMESTAMP, 100, 'PEN') AS p3,
       pkg_ui_query.priority_of('UNDER_INVESTIGATION', SYSTIMESTAMP, 5000, 'USD') AS p4
  FROM dual;
SELECT p, COUNT(*) AS total
  FROM (SELECT pkg_ui_query.priority_of(v.status, v.registered_at, v.demanded_amount, v.currency_code) AS p
          FROM v_complaint_summary v WHERE v.status NOT IN ('RESOLVED', 'ARCHIVED'))
 GROUP BY p ORDER BY p;

VAR c REFCURSOR
EXEC :c := pkg_ui_query.count_by_status_v2(1)
PRINT c
EXEC :c := pkg_ui_query.registered_by_day(1, 7)
PRINT c
EXEC :c := pkg_ui_query.day_movements(1)
PRINT c
EXEC :c := pkg_ui_query.search_inbox(1, 'OBSERVED', NULL, NULL, 0, 5)
PRINT c
EXEC :c := pkg_ui_query.search_inbox(1, NULL, 'cercado', NULL, 0, 3)
PRINT c
EXEC :c := pkg_ui_query.list_station_log(1, 5)
PRINT c
EXEC :c := pkg_ui_query.list_notifications(1)
PRINT c
EXEC :c := pkg_ui_query.list_notifications(655)
PRINT c
