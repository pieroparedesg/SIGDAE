-- 15_tests_packages.sql
-- Run as SIGDAE after scripts 12 to 14. Tests P01 to P11 (cases that must work).
-- Officers 12000 and above never receive cases in the load, so they are used as test actors.
SET SERVEROUTPUT ON SIZE UNLIMITED
SET ECHO ON

DECLARE
  c_lat           CONSTANT NUMBER := -12.046;
  c_lon           CONSTANT NUMBER := -77.030;
  v_sector_id     sector.id%TYPE;
  v_station_id    police_station.id%TYPE;
  v_commander_id  officer.id%TYPE;
  v_detective_id  officer.id%TYPE := 12000;
  v_support_id    officer.id%TYPE := 12001;
  v_chief_id      officer.id%TYPE := 12002;
  v_complaint_id  complaint.id%TYPE;
  v_intervention  intervention.id%TYPE;
  v_detainee_id   detainee.id%TYPE;
  v_status        complaint_status.name%TYPE;
  v_count         PLS_INTEGER;
  v_new_id        currency.id%TYPE;
  v_cursor        SYS_REFCURSOR;
  v_row_id        complaint.id%TYPE;
  v_row_at        complaint.registered_at%TYPE;
  v_row_addr      complaint.incident_address%TYPE;

  FUNCTION current_status (p_id IN NUMBER) RETURN VARCHAR2 IS
    v_name complaint_status.name%TYPE;
  BEGIN
    SELECT s.name INTO v_name FROM complaint c
      JOIN complaint_status s ON s.id = c.complaint_status_id WHERE c.id = p_id;
    RETURN v_name;
  END current_status;
BEGIN
  v_sector_id := pkg_crime_map.get_sector_for_point(c_lat, c_lon);
  SELECT police_station_id INTO v_station_id FROM sector WHERE id = v_sector_id;
  SELECT o.id INTO v_commander_id FROM officer o
    JOIN police_rank r ON r.id = o.police_rank_id
   WHERE o.police_station_id = v_station_id AND r.name = 'COMMANDER';

  -- P01
  v_complaint_id := pkg_complaint_workflow.register_complaint(
    p_modality_id => 1, p_complainant_id => 1, p_officer_id => v_commander_id,
    p_occurred_at => SYSTIMESTAMP - INTERVAL '2' HOUR,
    p_description => 'Weekly payment demanded from a grocery store',
    p_incident_address => 'Av. Example 123', p_identity_protected => 'N',
    p_latitude => c_lat, p_longitude => c_lon,
    p_demanded_amount => 500, p_currency_id => 2, p_payment_frequency => 'WEEKLY');
  DBMS_OUTPUT.PUT_LINE('P01 register_complaint -> complaint ' || v_complaint_id
    || ' status ' || current_status(v_complaint_id));

  -- P02
  pkg_complaint_workflow.validate_complaint(v_complaint_id, v_commander_id);
  DBMS_OUTPUT.PUT_LINE('P02 validate_complaint -> ' || current_status(v_complaint_id));

  -- P03
  pkg_complaint_workflow.assign_principal(v_complaint_id, v_detective_id, v_commander_id);
  pkg_complaint_workflow.add_support(v_complaint_id, v_support_id);
  SELECT COUNT(*) INTO v_count FROM assignment WHERE complaint_id = v_complaint_id;
  DBMS_OUTPUT.PUT_LINE('P03 assign_principal and add_support -> ' || v_count
    || ' assignments, status ' || current_status(v_complaint_id));

  -- P04
  v_intervention := pkg_intervention_proc.schedule_intervention(
    v_complaint_id, SYSTIMESTAMP + INTERVAL '1' HOUR, 'INTERVENTION', v_chief_id);
  pkg_intervention_proc.assign_officer(v_intervention, v_support_id, 'TEAM_MEMBER');
  DBMS_OUTPUT.PUT_LINE('P04 schedule_intervention -> intervention ' || v_intervention
    || ', status ' || current_status(v_complaint_id));

  -- P05
  pkg_intervention_proc.register_outcome(v_intervention, 'WITH_FINDINGS');
  v_detainee_id := pkg_intervention_proc.register_detainee(
    v_intervention, 'Test', 'Detainee', '99999999');
  pkg_intervention_proc.register_evidence(
    v_intervention, v_chief_id, 'PHOTO', '/evidence/test/photo.dat');
  DBMS_OUTPUT.PUT_LINE('P05 outcome, detainee ' || v_detainee_id || ' and evidence registered');

  -- P06
  pkg_complaint_workflow.refer_to_prosecutor(
    v_complaint_id, 1, v_commander_id, 'Report of the principal detective');
  DBMS_OUTPUT.PUT_LINE('P06 refer_to_prosecutor -> ' || current_status(v_complaint_id));

  -- P07
  pkg_complaint_workflow.close_case(v_complaint_id, v_commander_id, 'RESOLVED', 'Case closed');
  SELECT COUNT(*) INTO v_count FROM status_history WHERE complaint_id = v_complaint_id;
  DBMS_OUTPUT.PUT_LINE('P07 close_case -> ' || current_status(v_complaint_id)
    || ', history rows ' || v_count);

  -- P08
  v_complaint_id := pkg_complaint_workflow.register_complaint(
    1, NULL, v_commander_id, SYSTIMESTAMP - INTERVAL '1' HOUR, 'Doubtful complaint',
    'Av. Example 456', 'N', c_lat, c_lon);
  pkg_complaint_workflow.observe_complaint(v_complaint_id, v_commander_id,
    'The facts do not describe an extortion');
  SELECT COUNT(*) INTO v_count FROM status_history WHERE complaint_id = v_complaint_id;
  DBMS_OUTPUT.PUT_LINE('P08 observe_complaint -> ' || current_status(v_complaint_id)
    || ', history rows ' || v_count);

  -- P09
  pkg_catalog_mgmt.add_currency('CHF', 'Fr', v_new_id);
  pkg_catalog_mgmt.modify_currency(v_new_id, 'CHF', 'CHF');
  pkg_catalog_mgmt.remove_currency(v_new_id);
  DBMS_OUTPUT.PUT_LINE('P09 add, modify and remove of currency ' || v_new_id || ' completed');

  -- P10
  v_cursor := pkg_crime_map.complaints_near(c_lat, c_lon, 2000);
  v_count := 0;
  LOOP
    FETCH v_cursor INTO v_row_id, v_row_at, v_row_addr;
    EXIT WHEN v_cursor%NOTFOUND;
    v_count := v_count + 1;
  END LOOP;
  CLOSE v_cursor;
  DBMS_OUTPUT.PUT_LINE('P10 sector ' || v_sector_id || ', complaints within 2 km: ' || v_count
    || ', complaints of the sector in 2026: '
    || pkg_crime_map.count_by_sector(v_sector_id, DATE '2026-01-01', DATE '2026-12-31'));

  -- P11
  SELECT MAX(active_cases) INTO v_count FROM v_detective_workload;
  DBMS_OUTPUT.PUT_LINE('P11 highest number of active cases per detective: ' || v_count
    || ' (limit ' || pkg_complaint_rules.max_active_cases || ')');

  ROLLBACK;
END;
/
