-- 45_ui_intervention.sql
-- Run as SIGDAE, connected to FREEPDB1, after scripts 12, 13, 31, 32 and 37.
-- READ ONLY package pkg_ui_intervention. Additive and idempotent: it creates no table, column or index, changes no
-- existing package, trigger or grant and writes no data (the test block at the end rolls back).
--
-- Creates:
--   * package pkg_ui_intervention with
--       list_my_interventions   (officer)             interventions of the cases where the officer is the PRIMARY
--                                                     detective. Never the cases of another detective.
--       list_case_interventions (officer, complaint)  interventions of one complaint, only for the COMMANDER of the
--                                                     complaint's police station (needed to decide a referral, RN18).
--     Both return: intervention_id, complaint_id, intervention_type (INTERVENTION, PATROL), scheduled_at_lima
--     (already converted from UTC to America/Lima: do NOT convert it again), sector_name, outcome (PENDING,
--     WITH_FINDINGS, NO_FINDINGS), state (SCHEDULED, AWAITING_OUTCOME, DONE) and staff_total (officers assigned).
--     No data of complainants, detainees or evidence.
-- Who gets what:
--   GRANT EXECUTE ON pkg_ui_intervention TO role_investigator, role_commissioner
--
-- Note: all detectives share one database account, so the database cannot tell them apart. As in pkg_case_followup,
-- the application passes the officer id taken from the signed-in web session.
--
-- How to run: PART 0 first (only SELECT, optional), then PART 1 (package and grants), then PART 2 (tests).

-- ============================================================================
-- PART 0. Diagnosis (only SELECT). Officer 1200 is the demo account detective01.
-- ============================================================================
-- 0.1 All interventions: how many, date range (Lima), future ones and ones without result
SELECT COUNT(*) AS interventions,
       CAST(FROM_TZ(MIN(scheduled_at), 'UTC') AT TIME ZONE 'America/Lima' AS TIMESTAMP(0)) AS first_lima,
       CAST(FROM_TZ(MAX(scheduled_at), 'UTC') AT TIME ZONE 'America/Lima' AS TIMESTAMP(0)) AS last_lima,
       COUNT(CASE WHEN scheduled_at > SYS_EXTRACT_UTC(SYSTIMESTAMP) THEN 1 END) AS future,
       COUNT(CASE WHEN outcome = 'PENDING' THEN 1 END) AS without_result,
       COUNT(CASE WHEN outcome = 'PENDING' AND scheduled_at <= SYS_EXTRACT_UTC(SYSTIMESTAMP) THEN 1 END)
         AS past_without_result
  FROM intervention;

-- 0.2 The same for the cases of detective01
SELECT COUNT(*) AS interventions,
       COUNT(CASE WHEN i.scheduled_at > SYS_EXTRACT_UTC(SYSTIMESTAMP) THEN 1 END) AS future,
       COUNT(CASE WHEN i.outcome = 'PENDING' AND i.scheduled_at <= SYS_EXTRACT_UTC(SYSTIMESTAMP) THEN 1 END)
         AS past_without_result,
       COUNT(CASE WHEN i.outcome <> 'PENDING' THEN 1 END) AS done
  FROM intervention i
  JOIN assignment a ON a.complaint_id = i.complaint_id AND a.assignment_role = 'PRIMARY'
 WHERE a.officer_id = 1200;

-- 0.3 One line per intervention of detective01
SELECT i.id AS intervention_id, i.complaint_id, st.name AS complaint_status, i.intervention_type,
       CAST(FROM_TZ(i.scheduled_at, 'UTC') AT TIME ZONE 'America/Lima' AS TIMESTAMP(0)) AS scheduled_lima,
       i.outcome
  FROM intervention i
  JOIN assignment a ON a.complaint_id = i.complaint_id AND a.assignment_role = 'PRIMARY'
  JOIN complaint c ON c.id = i.complaint_id
  JOIN complaint_status st ON st.id = c.complaint_status_id
 WHERE a.officer_id = 1200
 ORDER BY i.scheduled_at DESC;

-- 0.4 Cases of detective01 marked as intervention scheduled that have no intervention row
SELECT c.id AS complaint_id
  FROM complaint c
  JOIN complaint_status st ON st.id = c.complaint_status_id AND st.name = 'INTERVENTION_SCHEDULED'
  JOIN assignment a ON a.complaint_id = c.id AND a.assignment_role = 'PRIMARY'
 WHERE a.officer_id = 1200
   AND NOT EXISTS (SELECT 1 FROM intervention i WHERE i.complaint_id = c.id);

-- ============================================================================
-- PART 1. Package and grants
-- ============================================================================
CREATE OR REPLACE PACKAGE pkg_ui_intervention AS
  -- Interventions of the cases where the officer is the principal detective, newest first.
  FUNCTION list_my_interventions (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;

  -- Interventions of one complaint; no rows unless the officer is the commander of the complaint's station.
  FUNCTION list_case_interventions (p_officer_id   IN officer.id%TYPE,
                                    p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR;
END pkg_ui_intervention;
/
SHOW ERRORS

CREATE OR REPLACE PACKAGE BODY pkg_ui_intervention AS

  FUNCTION list_my_interventions (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT i.id AS intervention_id, i.complaint_id, i.intervention_type,
             CAST(FROM_TZ(i.scheduled_at, 'UTC') AT TIME ZONE 'America/Lima' AS TIMESTAMP(0)) AS scheduled_at_lima,
             s.name AS sector_name, i.outcome,
             CASE WHEN i.outcome <> 'PENDING' THEN 'DONE'
                  WHEN i.scheduled_at > SYS_EXTRACT_UTC(SYSTIMESTAMP) THEN 'SCHEDULED'
                  ELSE 'AWAITING_OUTCOME' END AS state,
             (SELECT COUNT(*) FROM participation p WHERE p.intervention_id = i.id) AS staff_total
        FROM assignment a
        JOIN intervention i ON i.complaint_id = a.complaint_id
        JOIN sector s ON s.id = i.sector_id
       WHERE a.officer_id = p_officer_id AND a.assignment_role = 'PRIMARY'
       ORDER BY i.scheduled_at DESC, i.id DESC;
    RETURN cur_result;
  END list_my_interventions;

  FUNCTION list_case_interventions (p_officer_id   IN officer.id%TYPE,
                                    p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT i.id AS intervention_id, i.complaint_id, i.intervention_type,
             CAST(FROM_TZ(i.scheduled_at, 'UTC') AT TIME ZONE 'America/Lima' AS TIMESTAMP(0)) AS scheduled_at_lima,
             s.name AS sector_name, i.outcome,
             CASE WHEN i.outcome <> 'PENDING' THEN 'DONE'
                  WHEN i.scheduled_at > SYS_EXTRACT_UTC(SYSTIMESTAMP) THEN 'SCHEDULED'
                  ELSE 'AWAITING_OUTCOME' END AS state,
             (SELECT COUNT(*) FROM participation p WHERE p.intervention_id = i.id) AS staff_total
        FROM intervention i
        JOIN sector s ON s.id = i.sector_id
        JOIN complaint c ON c.id = i.complaint_id
       WHERE i.complaint_id = p_complaint_id
         AND EXISTS (SELECT 1
                       FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
                      WHERE o.id = p_officer_id AND r.name = 'COMMANDER'
                        AND o.police_station_id = c.police_station_id)
       ORDER BY i.scheduled_at DESC, i.id DESC;
    RETURN cur_result;
  END list_case_interventions;

END pkg_ui_intervention;
/
SHOW ERRORS

GRANT EXECUTE ON pkg_ui_intervention TO role_investigator;
GRANT EXECUTE ON pkg_ui_intervention TO role_commissioner;

-- ============================================================================
-- PART 2. Tests. They run as SIGDAE and END WITH ROLLBACK: nothing is kept (only seq_intervention advances).
-- Expected: every line prints OK. Test 4 needs a case of detective01 in INTERVENTION_SCHEDULED.
-- ============================================================================
SET SERVEROUTPUT ON
DECLARE
  c_detective CONSTANT NUMBER := 1200;   -- detective01
  c_commander CONSTANT NUMBER := 1;      -- commander of station 1
  TYPE t_row IS RECORD (
    intervention_id NUMBER, complaint_id NUMBER, intervention_type VARCHAR2(20), scheduled_at_lima TIMESTAMP,
    sector_name VARCHAR2(200), outcome VARCHAR2(20), state VARCHAR2(20), staff_total NUMBER);
  v_other     NUMBER;
  v_case      NUMBER;
  v_own       NUMBER;
  v_foreign   NUMBER;
  v_future    NUMBER;
  v_past      NUMBER;
  v_row       t_row;
  v_total     NUMBER;
  v_wrong     NUMBER;
  v_expected  NUMBER;

  PROCEDURE show (p_test IN VARCHAR2, p_ok IN BOOLEAN, p_detail IN VARCHAR2 DEFAULT NULL) IS
  BEGIN
    DBMS_OUTPUT.PUT_LINE(CASE WHEN p_ok THEN 'OK    ' ELSE 'FAIL  ' END || p_test
                         || CASE WHEN p_detail IS NOT NULL THEN ' (' || p_detail || ')' END);
  END show;

  -- Reads the cursor of list_my_interventions: total rows and rows of cases that are not of that officer.
  PROCEDURE read_mine (p_officer IN NUMBER, p_total OUT NUMBER, p_not_mine OUT NUMBER) IS
    c SYS_REFCURSOR; r t_row; v_n NUMBER;
  BEGIN
    p_total := 0; p_not_mine := 0;
    c := pkg_ui_intervention.list_my_interventions(p_officer);
    LOOP
      FETCH c INTO r;
      EXIT WHEN c%NOTFOUND;
      p_total := p_total + 1;
      SELECT COUNT(*) INTO v_n FROM assignment
       WHERE officer_id = p_officer AND complaint_id = r.complaint_id AND assignment_role = 'PRIMARY';
      IF v_n = 0 THEN p_not_mine := p_not_mine + 1; END IF;
    END LOOP;
    CLOSE c;
  END read_mine;

  FUNCTION find_mine (p_officer IN NUMBER, p_intervention IN NUMBER) RETURN t_row IS
    c SYS_REFCURSOR; r t_row; v_found t_row;
  BEGIN
    c := pkg_ui_intervention.list_my_interventions(p_officer);
    LOOP
      FETCH c INTO r;
      EXIT WHEN c%NOTFOUND;
      IF r.intervention_id = p_intervention THEN v_found := r; END IF;
    END LOOP;
    CLOSE c;
    RETURN v_found;
  END find_mine;

  FUNCTION case_total (p_officer IN NUMBER, p_complaint IN NUMBER) RETURN NUMBER IS
    c SYS_REFCURSOR; r t_row; v_n NUMBER := 0;
  BEGIN
    c := pkg_ui_intervention.list_case_interventions(p_officer, p_complaint);
    LOOP
      FETCH c INTO r;
      EXIT WHEN c%NOTFOUND;
      v_n := v_n + 1;
    END LOOP;
    CLOSE c;
    RETURN v_n;
  END case_total;
BEGIN
  -- 1. The detective sees all the interventions of his cases and only those
  read_mine(c_detective, v_total, v_wrong);
  SELECT COUNT(*) INTO v_expected
    FROM intervention i JOIN assignment a ON a.complaint_id = i.complaint_id AND a.assignment_role = 'PRIMARY'
   WHERE a.officer_id = c_detective;
  show('detective01: same total as the tables', v_total = v_expected, v_total || ' of ' || v_expected);
  show('detective01: no case of another detective', v_wrong = 0, v_wrong || ' foreign rows');

  -- 2. Another detective gets his own list, without any of detective01
  SELECT MIN(a.officer_id) INTO v_other
    FROM intervention i JOIN assignment a ON a.complaint_id = i.complaint_id AND a.assignment_role = 'PRIMARY'
   WHERE a.officer_id <> c_detective;
  read_mine(v_other, v_total, v_wrong);
  show('officer ' || v_other || ': only his own cases', v_total > 0 AND v_wrong = 0, v_total || ' rows');

  -- 3. An officer without principal cases gets nothing
  read_mine(c_commander, v_total, v_wrong);
  show('officer without cases: empty list', v_total = 0, v_total || ' rows');

  -- 4. Lima time, state and staff, with two rows inserted only for this test
  SELECT MIN(c.id) INTO v_case
    FROM complaint c
    JOIN complaint_status st ON st.id = c.complaint_status_id AND st.name = 'INTERVENTION_SCHEDULED'
    JOIN assignment a ON a.complaint_id = c.id AND a.assignment_role = 'PRIMARY'
   WHERE a.officer_id = c_detective;
  IF v_case IS NULL THEN
    show('Lima time and state: no INTERVENTION_SCHEDULED case to test with', FALSE);
  ELSE
    INSERT INTO intervention (complaint_id, sector_id, scheduled_at, intervention_type, outcome)
    SELECT id, sector_id, TIMESTAMP '2030-01-15 20:30:00', 'INTERVENTION', 'PENDING' FROM complaint WHERE id = v_case;
    SELECT MAX(id) INTO v_future FROM intervention WHERE complaint_id = v_case AND scheduled_at = TIMESTAMP '2030-01-15 20:30:00';
    INSERT INTO participation (officer_id, intervention_id, duty) VALUES (c_detective, v_future, 'CHIEF');
    INSERT INTO intervention (complaint_id, sector_id, scheduled_at, intervention_type, outcome)
    SELECT id, sector_id, TIMESTAMP '2020-01-15 03:00:00', 'PATROL', 'PENDING' FROM complaint WHERE id = v_case;
    SELECT MAX(id) INTO v_past FROM intervention WHERE complaint_id = v_case AND scheduled_at = TIMESTAMP '2020-01-15 03:00:00';

    v_row := find_mine(c_detective, v_future);
    show('20:30 UTC is 15:30 in Lima', v_row.scheduled_at_lima = TIMESTAMP '2030-01-15 15:30:00',
         TO_CHAR(v_row.scheduled_at_lima, 'YYYY-MM-DD HH24:MI'));
    show('future and pending is SCHEDULED', v_row.state = 'SCHEDULED', v_row.state);
    show('one officer assigned', v_row.staff_total = 1, TO_CHAR(v_row.staff_total));
    v_row := find_mine(c_detective, v_past);
    show('03:00 UTC is 22:00 of the day before in Lima', v_row.scheduled_at_lima = TIMESTAMP '2020-01-14 22:00:00',
         TO_CHAR(v_row.scheduled_at_lima, 'YYYY-MM-DD HH24:MI'));
    show('past and pending is AWAITING_OUTCOME', v_row.state = 'AWAITING_OUTCOME', v_row.state);
    v_row := find_mine(v_other, v_future);
    show('the other detective does not see the new row', v_row.intervention_id IS NULL);
  END IF;

  -- 5. The commander reads one complaint of his station; nobody else gets rows
  SELECT MIN(i.complaint_id) INTO v_own
    FROM intervention i JOIN complaint c ON c.id = i.complaint_id
   WHERE c.police_station_id = (SELECT police_station_id FROM officer WHERE id = c_commander);
  SELECT MIN(i.complaint_id) INTO v_foreign
    FROM intervention i JOIN complaint c ON c.id = i.complaint_id
   WHERE c.police_station_id <> (SELECT police_station_id FROM officer WHERE id = c_commander);
  show('commander: complaint of his station', case_total(c_commander, v_own) > 0, 'complaint ' || v_own);
  show('commander: complaint of another station is empty', case_total(c_commander, v_foreign) = 0, 'complaint ' || v_foreign);
  show('detective is not a commander: empty', case_total(c_detective, v_own) = 0);

  -- 6. Only the two expected roles can execute the package
  SELECT COUNT(*), COUNT(CASE WHEN grantee NOT IN ('ROLE_INVESTIGATOR', 'ROLE_COMMISSIONER') THEN 1 END)
    INTO v_total, v_wrong
    FROM user_tab_privs_made
   WHERE table_name = 'PKG_UI_INTERVENTION' AND privilege = 'EXECUTE';
  show('grants: investigator and commissioner only', v_total = 2 AND v_wrong = 0, v_total || ' grants');
END;
/
ROLLBACK;

-- 7. A role without the grant. Run it by hand in a connection of u_desk01 (or u_analyst01), not as SIGDAE.
--    Expected: ORA-06550 with PLS-00201 (identifier SIGDAE.PKG_UI_INTERVENTION must be declared).
--
--    DECLARE
--      c SYS_REFCURSOR;
--    BEGIN
--      c := sigdae.pkg_ui_intervention.list_my_interventions(1200);
--    END;
--    /
