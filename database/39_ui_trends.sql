-- 39_ui_trends.sql
-- Run as SIGDAE, connected to FREEPDB1, after scripts 12, 29 and 36 to 38. READ-ONLY and idempotent (CREATE OR REPLACE).
-- It creates one small package, pkg_ui_trends, with the weekly series that the "Registradas hoy" chart of the home
-- screen needs (12 weeks instead of 7 days, so the line shows real movement). It changes no table, no existing package
-- and no existing grant.
--
--   pkg_ui_trends.registered_by_week(p_officer_id, p_weeks)
--       Complaints registered in the officer's station per Lima week (Monday to Sunday, ISO), the last p_weeks weeks
--       (default 12, from 1 to 104), the current week included and weeks without complaints returned with 0.
--       Columns: week_start (DATE, the Monday in Lima), total.
--
-- Who gets what:  GRANT EXECUTE ON pkg_ui_trends TO role_station_desk, role_commissioner, role_investigator
-- (the same three roles as pkg_ui_query; the function is scoped by the station of p_officer_id).
-- Time rules (same as script 37): stored times are UTC; "now" in Lima is CAST(SYSTIMESTAMP AT TIME ZONE 'America/Lima' AS DATE)
-- and a stored value is converted with FROM_TZ(value, 'UTC') AT TIME ZONE 'America/Lima'.
SET ECHO ON

CREATE OR REPLACE PACKAGE pkg_ui_trends AS
  FUNCTION registered_by_week (p_officer_id IN officer.id%TYPE, p_weeks IN NUMBER DEFAULT 12) RETURN SYS_REFCURSOR;
END pkg_ui_trends;
/

CREATE OR REPLACE PACKAGE BODY pkg_ui_trends AS

  FUNCTION registered_by_week (p_officer_id IN officer.id%TYPE, p_weeks IN NUMBER DEFAULT 12) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE;
    v_weeks   PLS_INTEGER := LEAST(GREATEST(NVL(p_weeks, 12), 1), 104);
    -- Monday (Lima) of the first week of the window
    v_start   DATE := TRUNC(CAST(SYSTIMESTAMP AT TIME ZONE 'America/Lima' AS DATE), 'IW') - 7 * (LEAST(GREATEST(NVL(p_weeks, 12), 1), 104) - 1);
    v_from    TIMESTAMP;
    cur_result SYS_REFCURSOR;
  BEGIN
    BEGIN
      SELECT police_station_id INTO v_station FROM officer WHERE id = p_officer_id;
    EXCEPTION
      WHEN NO_DATA_FOUND THEN
        RAISE_APPLICATION_ERROR(-20001, 'officer not found: ' || p_officer_id);
    END;
    -- that Monday, 00:00 in Lima, expressed in UTC (the basis of the stored values)
    v_from := CAST(FROM_TZ(CAST(v_start AS TIMESTAMP), 'America/Lima') AT TIME ZONE 'UTC' AS TIMESTAMP);
    OPEN cur_result FOR
      SELECT d.week_start, NVL(x.total, 0) AS total
        FROM (SELECT v_start + 7 * (LEVEL - 1) AS week_start FROM dual CONNECT BY LEVEL <= v_weeks) d
        LEFT JOIN (SELECT TRUNC(CAST(FROM_TZ(c.registered_at, 'UTC') AT TIME ZONE 'America/Lima' AS DATE), 'IW') AS week_start,
                          COUNT(*) AS total
                     FROM complaint c
                    WHERE c.police_station_id = v_station AND c.registered_at >= v_from
                    GROUP BY TRUNC(CAST(FROM_TZ(c.registered_at, 'UTC') AT TIME ZONE 'America/Lima' AS DATE), 'IW')) x
               ON x.week_start = d.week_start
       ORDER BY d.week_start;
    RETURN cur_result;
  END registered_by_week;

END pkg_ui_trends;
/
SHOW ERRORS

GRANT EXECUTE ON pkg_ui_trends TO role_station_desk;
GRANT EXECUTE ON pkg_ui_trends TO role_commissioner;
GRANT EXECUTE ON pkg_ui_trends TO role_investigator;

-- ============================================================================
-- Verification (read-only). Expected: 12 rows, one per Monday, the last one is the current week; the sum of the 12
-- totals equals the complaints of station 1 registered since the first Monday; every week_start is a Monday.
-- ============================================================================
VAR c REFCURSOR
EXEC :c := pkg_ui_trends.registered_by_week(1, 12)
PRINT c
SELECT TO_CHAR(TRUNC(CAST(SYSTIMESTAMP AT TIME ZONE 'America/Lima' AS DATE), 'IW'), 'DY DD/MM/YYYY') AS monday_of_this_week FROM dual;
