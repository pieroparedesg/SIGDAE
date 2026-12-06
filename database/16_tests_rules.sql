-- 16_tests_rules.sql
-- Run as SIGDAE after scripts 12 to 14. Tests F01 to F16: every case must be REJECTED by the database.
-- A case is OK when the error received is the expected one. Everything is rolled back at the end.
SET SERVEROUTPUT ON SIZE UNLIMITED
SET ECHO ON

DECLARE
  c_lat           CONSTANT NUMBER := -12.046;
  c_lon           CONSTANT NUMBER := -77.030;
  v_station_id    police_station.id%TYPE;
  v_commander_id  officer.id%TYPE;
  v_code          PLS_INTEGER;
  v_id            NUMBER;
  v_id2           NUMBER;
  v_detective_id  officer.id%TYPE := 12010;

  PROCEDURE check_result (p_case IN VARCHAR2, p_expected IN PLS_INTEGER,
                          p_code IN PLS_INTEGER) IS
  BEGIN
    IF p_code = p_expected THEN
      DBMS_OUTPUT.PUT_LINE(p_case || ' OK - rejected with error ' || p_code);
    ELSE
      DBMS_OUTPUT.PUT_LINE(p_case || ' FAILED - expected ' || p_expected
        || ' but got ' || p_code);
    END IF;
  END check_result;

  -- Registers and validates a complaint in the test sector.
  FUNCTION new_validated_complaint RETURN NUMBER IS
    v_new NUMBER;
  BEGIN
    v_new := pkg_complaint_workflow.register_complaint(
      1, NULL, v_commander_id, SYSTIMESTAMP - INTERVAL '3' HOUR, 'Test complaint',
      'Av. Example 789', 'N', c_lat, c_lon);
    pkg_complaint_workflow.validate_complaint(v_new, v_commander_id);
    RETURN v_new;
  END new_validated_complaint;

  FUNCTION new_registered_complaint RETURN NUMBER IS
  BEGIN
    RETURN pkg_complaint_workflow.register_complaint(
      1, NULL, v_commander_id, SYSTIMESTAMP - INTERVAL '3' HOUR, 'Test complaint',
      'Av. Example 790', 'N', c_lat, c_lon);
  END new_registered_complaint;
BEGIN
  SELECT s.police_station_id INTO v_station_id
    FROM sector s WHERE s.id = pkg_crime_map.get_sector_for_point(c_lat, c_lon);
  SELECT o.id INTO v_commander_id FROM officer o
    JOIN police_rank r ON r.id = o.police_rank_id
   WHERE o.police_station_id = v_station_id AND r.name = 'COMMANDER';

  -- F01 RN22: amount without currency
  v_code := 0;
  BEGIN
    v_id := pkg_complaint_workflow.register_complaint(
      1, NULL, v_commander_id, SYSTIMESTAMP - INTERVAL '1' HOUR, 'No currency',
      'Av. Example 1', 'N', c_lat, c_lon, p_demanded_amount => 100);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F01', -2290, v_code);

  -- F02 RN12: skipping a stage
  v_code := 0;
  BEGIN
    v_id := new_registered_complaint;
    pkg_complaint_workflow.change_status(v_id, 'UNDER_INVESTIGATION', v_commander_id);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F02', -20012, v_code);

  -- F03 RN02: a new complaint must start in REGISTERED
  v_code := 0;
  BEGIN
    INSERT INTO complaint (sector_id, police_station_id, extortion_modality_id, officer_id,
                           complaint_status_id, registered_at, occurred_at, description,
                           incident_address, identity_protected, latitude, longitude)
    VALUES (1, 1, 1, 1, 2, SYSTIMESTAMP, SYSTIMESTAMP - INTERVAL '1' HOUR, 'x', 'x', 'N',
            -12.19, -77.19);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F03', -20016, v_code);

  -- F04 RN19: changing a closed complaint
  v_code := 0;
  BEGIN
    UPDATE complaint SET complaint_status_id = 1
     WHERE id = (SELECT MIN(id) FROM complaint
                  WHERE complaint_status_id = (SELECT id FROM complaint_status
                                                WHERE name = 'RESOLVED'));
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F04', -20015, v_code);

  -- F05 RN13: early archive without a reason
  v_code := 0;
  BEGIN
    v_id := new_validated_complaint;
    pkg_complaint_workflow.assign_principal(v_id, 12011, v_commander_id);
    INSERT INTO status_history (complaint_id, complaint_status_id, officer_id, changed_at, remarks)
    VALUES (v_id, (SELECT id FROM complaint_status WHERE name = 'ARCHIVED'),
            v_commander_id, SYSTIMESTAMP, NULL);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F05', -20013, v_code);

  -- F06 RN14: updating the history
  v_code := 0;
  BEGIN
    UPDATE status_history SET remarks = 'changed' WHERE ROWNUM = 1;
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F06', -20014, v_code);

  -- F07 RN14: deleting from the history
  v_code := 0;
  BEGIN
    DELETE FROM status_history WHERE ROWNUM = 1;
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F07', -20014, v_code);

  -- F08 RN11: the 11th active case of a detective
  v_code := 0;
  BEGIN
    FOR i IN 1 .. 11 LOOP
      v_id := new_validated_complaint;
      pkg_complaint_workflow.assign_principal(v_id, v_detective_id, v_commander_id);
    END LOOP;
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F08', -20011, v_code);

  -- F09 RN10: a second principal detective on the same complaint
  v_code := 0;
  BEGIN
    v_id := new_validated_complaint;
    INSERT INTO assignment (officer_id, complaint_id, assignment_role, assigned_at)
    VALUES (12020, v_id, 'PRIMARY', SYSTIMESTAMP);
    INSERT INTO assignment (officer_id, complaint_id, assignment_role, assigned_at)
    VALUES (12021, v_id, 'PRIMARY', SYSTIMESTAMP);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F09', -1, v_code);

  -- F10 RN09: assigning a complaint that is not validated
  v_code := 0;
  BEGIN
    v_id := new_registered_complaint;
    INSERT INTO assignment (officer_id, complaint_id, assignment_role, assigned_at)
    VALUES (12022, v_id, 'PRIMARY', SYSTIMESTAMP);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F10', -20017, v_code);

  -- F11 RN15: intervention for a complaint that is not INTERVENTION_SCHEDULED
  v_code := 0;
  BEGIN
    v_id := new_registered_complaint;
    INSERT INTO intervention (complaint_id, sector_id, scheduled_at, intervention_type, outcome)
    VALUES (v_id, 1, SYSTIMESTAMP, 'PATROL', 'PENDING');
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F11', -20018, v_code);

  -- F12 RN17: detainee in an intervention without findings
  v_code := 0;
  BEGIN
    SELECT MIN(id) INTO v_id FROM intervention WHERE outcome = 'NO_FINDINGS';
    v_id2 := pkg_intervention_proc.register_detainee(v_id, 'Test', 'Detainee', '88888888');
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F12', -20019, v_code);

  -- F13 RN18: referral without the report
  v_code := 0;
  BEGIN
    v_id := new_validated_complaint;
    pkg_complaint_workflow.refer_to_prosecutor(v_id, 1, v_commander_id, NULL);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F13', -20020, v_code);

  -- F14 RN07: validation by an officer who is not the commander
  v_code := 0;
  BEGIN
    v_id := new_registered_complaint;
    pkg_complaint_workflow.validate_complaint(v_id, 12000);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F14', -20021, v_code);

  -- F15 RN06: coordinates outside every sector
  v_code := 0;
  BEGIN
    v_id := pkg_complaint_workflow.register_complaint(
      1, NULL, v_commander_id, SYSTIMESTAMP - INTERVAL '1' HOUR, 'Outside Lima',
      'Unknown', 'N', 10, 10);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F15', -20022, v_code);

  -- F16 RN20: duplicated CIP
  v_code := 0;
  BEGIN
    pkg_personnel_mgmt.add_officer(1, 1, 1, NULL, '00000001', 'Test', 'Officer', 'ACTIVE', v_id);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE;
  END;
  check_result('F16', -1, v_code);

  ROLLBACK;
END;
/
