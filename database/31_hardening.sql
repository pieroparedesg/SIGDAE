-- 31_hardening.sql
-- Run as SIGDAE, connected to FREEPDB1, after scripts 12, 13 and 32.
-- Moves into the database rules that so far only the web application enforced:
--  1. observe_complaint: only the commander of the complaint's station (RN07) and only while the complaint is
--     REGISTERED. New error -20024 (wrong status); -20021 is the same one validate_complaint raises.
--  2. assign_principal: the actor must be the commander of the complaint's station (-20021) and the complaint
--     must be VALIDATED_BY_STATION (-20017), checked before anything is locked or inserted. A missing complaint
--     or detective now raises -20001 instead of ORA-01403.
--     Not added on purpose: the detective does not have to belong to the complaint's station (the load and
--     scripts 15 and 16 assign detectives of other stations).
--  3. Fixed catalog names the rules depend on can no longer be renamed or deleted, whoever calls:
--     the 7 complaint statuses (trg_complaint_status_fixed), the rank COMMANDER (trg_police_rank_fixed) and the
--     specialty INVESTIGATION (trg_specialty_fixed). New error codes -20071, -20072 and -20073.
-- register_complaint and observe_complaint keep their behavior; they only read the id of the REGISTERED status into a
-- local variable before the INSERT, because get_status_id is private and cannot be used inside SQL (PLS-00231).
-- Signatures do not change, so the other packages stay valid. Part 1 and 2 are the body of pkg_complaint_workflow
-- from script 12 with observe_complaint and assign_principal hardened and the PLS-00231 fix in register_complaint: if script 12 is run again, run this
-- one again afterwards.
-- Still pending after this script: change_status, archive_early and close_case do not check who acts, and
-- modify_sector / add_sector do not validate the polygon (see CAMBIOS_PENDIENTES.md).
SET ECHO ON

-- ============================================================================
-- 1 and 2. pkg_complaint_workflow body (observe_complaint and assign_principal hardened)
-- ============================================================================
CREATE OR REPLACE PACKAGE BODY pkg_complaint_workflow AS

  FUNCTION get_status_id (p_name IN VARCHAR2) RETURN complaint_status.id%TYPE IS
    v_id complaint_status.id%TYPE;
  BEGIN
    SELECT id INTO v_id FROM complaint_status WHERE name = p_name;
    RETURN v_id;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20012, 'Unknown status ' || p_name);
  END get_status_id;

  -- RN14: the history row is written first, then the complaint is updated (RN13 and RN12
  -- are checked by the triggers). If anything fails, both changes are undone.
  PROCEDURE write_status (p_complaint_id IN NUMBER, p_new_status IN VARCHAR2,
                          p_officer_id IN NUMBER, p_remarks IN VARCHAR2) IS
    v_status_id complaint_status.id%TYPE := get_status_id(p_new_status);
  BEGIN
    SAVEPOINT sp_write_status;
    INSERT INTO status_history (complaint_id, complaint_status_id, officer_id,
                                changed_at, remarks)
    VALUES (p_complaint_id, v_status_id, p_officer_id, SYSTIMESTAMP, p_remarks);
    UPDATE complaint SET complaint_status_id = v_status_id
     WHERE id = p_complaint_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint not found: ' || p_complaint_id);
    END IF;
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_write_status;
      RAISE;
  END write_status;

  FUNCTION is_station_commander (p_officer_id IN NUMBER, p_station_id IN NUMBER)
    RETURN BOOLEAN IS
    v_total PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_total
      FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
     WHERE o.id = p_officer_id AND o.police_station_id = p_station_id
       AND r.name = 'COMMANDER';
    RETURN v_total = 1;
  END is_station_commander;

  FUNCTION register_complaint (
    p_modality_id        IN extortion_modality.id%TYPE,
    p_complainant_id     IN complainant.id%TYPE,
    p_officer_id         IN officer.id%TYPE,
    p_occurred_at        IN TIMESTAMP,
    p_description        IN VARCHAR2,
    p_incident_address   IN VARCHAR2,
    p_identity_protected IN CHAR,
    p_latitude           IN NUMBER,
    p_longitude          IN NUMBER,
    p_demanded_amount    IN NUMBER   DEFAULT NULL,
    p_currency_id        IN currency.id%TYPE DEFAULT NULL,
    p_payment_frequency  IN VARCHAR2 DEFAULT NULL,
    p_establishment_id   IN affected_establishment.id%TYPE DEFAULT NULL
  ) RETURN complaint.id%TYPE IS
    v_sector_id  sector.id%TYPE;
    v_station_id police_station.id%TYPE;
    v_id         complaint.id%TYPE;
    v_registered_id complaint_status.id%TYPE;
  BEGIN
    SAVEPOINT sp_register;
    v_sector_id := pkg_crime_map.get_sector_for_point(p_latitude, p_longitude);
    SELECT police_station_id INTO v_station_id FROM sector WHERE id = v_sector_id;
    -- get_status_id is a private function: it cannot be called inside a SQL statement (PLS-00231).
    v_registered_id := get_status_id('REGISTERED');
    -- The location column is filled by trg_complaint_location.
    INSERT INTO complaint (sector_id, police_station_id, extortion_modality_id,
                           complainant_id, officer_id, complaint_status_id, currency_id,
                           affected_establishment_id, registered_at, occurred_at,
                           description, incident_address, identity_protected,
                           latitude, longitude, demanded_amount, payment_frequency)
    VALUES (v_sector_id, v_station_id, p_modality_id, p_complainant_id, p_officer_id,
            v_registered_id, p_currency_id, p_establishment_id,
            SYSTIMESTAMP, p_occurred_at, p_description, p_incident_address,
            p_identity_protected, p_latitude, p_longitude, p_demanded_amount,
            p_payment_frequency)
    RETURNING id INTO v_id;
    INSERT INTO status_history (complaint_id, complaint_status_id, officer_id,
                                changed_at, remarks)
    VALUES (v_id, v_registered_id, p_officer_id, SYSTIMESTAMP,
            'Complaint registered');
    RETURN v_id;
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_register;
      RAISE;
  END register_complaint;

  PROCEDURE validate_complaint (p_complaint_id IN NUMBER,
                                p_officer_id IN NUMBER) IS
    v_station_id police_station.id%TYPE;
  BEGIN
    SELECT police_station_id INTO v_station_id
      FROM complaint WHERE id = p_complaint_id;
    IF NOT is_station_commander(p_officer_id, v_station_id) THEN
      RAISE_APPLICATION_ERROR(-20021,
        'Only the station commander can validate a complaint (RN07)');
    END IF;
    write_status(p_complaint_id, 'VALIDATED_BY_STATION', p_officer_id,
                 'Validated by the station commander');
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint not found: ' || p_complaint_id);
  END validate_complaint;

  -- RN08: a complaint that does not proceed stays REGISTERED and the reason is kept.
  -- Hardened (script 31): only the commander of the complaint's station can observe it (RN07, same rule
  -- and error as validate_complaint), and only while it is REGISTERED.
  PROCEDURE observe_complaint (p_complaint_id IN NUMBER,
                               p_officer_id IN NUMBER, p_reason IN VARCHAR2) IS
    v_station_id    police_station.id%TYPE;
    v_status        complaint_status.name%TYPE;
    v_registered_id complaint_status.id%TYPE;
  BEGIN
    IF TRIM(p_reason) IS NULL THEN
      RAISE_APPLICATION_ERROR(-20023, 'A reason is required (RN08)');
    END IF;
    SELECT c.police_station_id, s.name INTO v_station_id, v_status
      FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
     WHERE c.id = p_complaint_id;
    IF NOT is_station_commander(p_officer_id, v_station_id) THEN
      RAISE_APPLICATION_ERROR(-20021,
        'Only the station commander can observe a complaint (RN07)');
    END IF;
    IF v_status <> 'REGISTERED' THEN
      RAISE_APPLICATION_ERROR(-20024,
        'Only a REGISTERED complaint can be observed (RN08)');
    END IF;
    v_registered_id := get_status_id('REGISTERED');   -- a private function cannot be called inside SQL (PLS-00231)
    INSERT INTO status_history (complaint_id, complaint_status_id, officer_id,
                                changed_at, remarks)
    VALUES (p_complaint_id, v_registered_id, p_officer_id,
            SYSTIMESTAMP, TRIM(p_reason));
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint not found: ' || p_complaint_id);
  END observe_complaint;

  -- Hardened (script 31): p_actor_id must be the commander of the complaint's station (RN07, -20021) and the
  -- complaint must be VALIDATED_BY_STATION (RN09, -20017) before anything is locked or inserted.
  PROCEDURE assign_principal (p_complaint_id IN NUMBER,
                              p_officer_id IN NUMBER, p_actor_id IN NUMBER) IS
    v_locked     officer.id%TYPE;
    v_station_id police_station.id%TYPE;
    v_status     complaint_status.name%TYPE;
  BEGIN
    SAVEPOINT sp_assign;
    SELECT c.police_station_id, s.name INTO v_station_id, v_status
      FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
     WHERE c.id = p_complaint_id;
    IF NOT is_station_commander(p_actor_id, v_station_id) THEN
      RAISE_APPLICATION_ERROR(-20021,
        'Only the station commander can assign the principal detective (RN07)');
    END IF;
    IF v_status <> 'VALIDATED_BY_STATION' THEN
      RAISE_APPLICATION_ERROR(-20017,
        'Only validated complaints can be assigned (RN09)');
    END IF;
    -- Lock the officer row first, so two sessions cannot exceed
    -- the active case limit at the same time (RN11)
    SELECT id INTO v_locked
      FROM officer
     WHERE id = p_officer_id
       FOR UPDATE;
    -- RN09, RN10 and RN11 are also checked by trg_assignment_case_limit and uq_assignment_primary.
    INSERT INTO assignment (officer_id, complaint_id, assignment_role, assigned_at)
    VALUES (p_officer_id, p_complaint_id, 'PRIMARY', SYSTIMESTAMP);
    write_status(p_complaint_id, 'UNDER_INVESTIGATION', p_actor_id,
                 'Principal detective assigned');
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      ROLLBACK TO sp_assign;
      RAISE_APPLICATION_ERROR(-20001, 'complaint or officer not found');
    WHEN OTHERS THEN
      ROLLBACK TO sp_assign;
      RAISE;
  END assign_principal;

  PROCEDURE add_support (p_complaint_id IN NUMBER, p_officer_id IN NUMBER) IS
  BEGIN
    INSERT INTO assignment (officer_id, complaint_id, assignment_role, assigned_at)
    VALUES (p_officer_id, p_complaint_id, 'SUPPORT', SYSTIMESTAMP);
  END add_support;

  PROCEDURE change_status (p_complaint_id IN NUMBER, p_new_status IN VARCHAR2,
                           p_officer_id IN NUMBER,
                           p_remarks IN VARCHAR2 DEFAULT NULL) IS
  BEGIN
    write_status(p_complaint_id, p_new_status, p_officer_id, p_remarks);
  END change_status;

  PROCEDURE archive_early (p_complaint_id IN NUMBER,
                           p_officer_id IN NUMBER, p_reason IN VARCHAR2) IS
  BEGIN
    IF p_reason IS NULL THEN
      RAISE_APPLICATION_ERROR(-20013, 'Early archive requires a reason (RN13)');
    END IF;
    write_status(p_complaint_id, 'ARCHIVED', p_officer_id, p_reason);
  END archive_early;

  PROCEDURE refer_to_prosecutor (p_complaint_id IN NUMBER,
                                 p_prosecutor_office_id IN NUMBER,
                                 p_commissioner_id IN NUMBER,
                                 p_report IN VARCHAR2) IS
    v_station_id police_station.id%TYPE;
    v_principal  PLS_INTEGER;
  BEGIN
    SAVEPOINT sp_refer;
    IF p_report IS NULL THEN
      RAISE_APPLICATION_ERROR(-20020,
        'The report of the principal detective is required (RN18)');
    END IF;
    SELECT police_station_id INTO v_station_id
      FROM complaint WHERE id = p_complaint_id;
    SELECT COUNT(*) INTO v_principal FROM assignment
     WHERE complaint_id = p_complaint_id AND assignment_role = 'PRIMARY';
    IF v_principal = 0 OR NOT is_station_commander(p_commissioner_id, v_station_id) THEN
      RAISE_APPLICATION_ERROR(-20020,
        'A principal detective and the commander authorization are required (RN18)');
    END IF;
    INSERT INTO referral (complaint_id, prosecutor_office_id, officer_id,
                          referred_at, report)
    VALUES (p_complaint_id, p_prosecutor_office_id, p_commissioner_id,
            SYSTIMESTAMP, p_report);
    write_status(p_complaint_id, 'REFERRED_TO_PROSECUTOR', p_commissioner_id,
                 'Referred to the prosecutor office');
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint not found: ' || p_complaint_id);
    WHEN OTHERS THEN
      ROLLBACK TO sp_refer;
      RAISE;
  END refer_to_prosecutor;

  PROCEDURE close_case (p_complaint_id IN NUMBER, p_officer_id IN NUMBER,
                        p_final_status IN VARCHAR2,
                        p_remarks IN VARCHAR2 DEFAULT NULL) IS
  BEGIN
    IF p_final_status NOT IN ('RESOLVED', 'ARCHIVED') THEN
      RAISE_APPLICATION_ERROR(-20012,
        'A case can only be closed as RESOLVED or ARCHIVED (RN19)');
    END IF;
    write_status(p_complaint_id, p_final_status, p_officer_id, p_remarks);
  END close_case;

  FUNCTION count_active_cases (p_officer_id IN NUMBER) RETURN PLS_INTEGER IS
    v_total PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_total
      FROM assignment a
      JOIN complaint c ON c.id = a.complaint_id
      JOIN complaint_status s ON s.id = c.complaint_status_id
     WHERE a.officer_id = p_officer_id AND a.assignment_role = 'PRIMARY'
       AND s.name NOT IN ('RESOLVED', 'ARCHIVED');
    RETURN v_total;
  END count_active_cases;
END pkg_complaint_workflow;
/

-- ============================================================================
-- 3. Fixed catalog names
-- ============================================================================
-- Complaint statuses: the state machine (pkg_complaint_rules, trg_complaint_state_flow) is built on these seven
-- names. Inserting is allowed only for them, so the load script 07 keeps working on an empty database.
CREATE OR REPLACE TRIGGER trg_complaint_status_fixed
BEFORE INSERT OR UPDATE OF name OR DELETE ON complaint_status
FOR EACH ROW
BEGIN
  IF INSERTING THEN
    IF :NEW.name NOT IN ('REGISTERED', 'VALIDATED_BY_STATION', 'UNDER_INVESTIGATION',
                         'INTERVENTION_SCHEDULED', 'REFERRED_TO_PROSECUTOR', 'RESOLVED', 'ARCHIVED') THEN
      RAISE_APPLICATION_ERROR(-20071,
        'The complaint statuses are fixed by the business rules: ' || :NEW.name || ' is not one of them');
    END IF;
  ELSIF UPDATING THEN
    IF :NEW.name <> :OLD.name THEN
      RAISE_APPLICATION_ERROR(-20071,
        'The status ' || :OLD.name || ' is used by the business rules and cannot be renamed');
    END IF;
  ELSE
    RAISE_APPLICATION_ERROR(-20071,
      'The status ' || :OLD.name || ' is used by the business rules and cannot be deleted');
  END IF;
END trg_complaint_status_fixed;
/

-- COMMANDER is how is_station_commander (validate, observe, assign, refer) recognizes the station commander.
CREATE OR REPLACE TRIGGER trg_police_rank_fixed
BEFORE UPDATE OF name OR DELETE ON police_rank
FOR EACH ROW
BEGIN
  IF :OLD.name = 'COMMANDER' THEN
    IF DELETING THEN
      RAISE_APPLICATION_ERROR(-20072, 'The rank COMMANDER is used by the business rules and cannot be deleted');
    ELSIF :NEW.name <> :OLD.name THEN
      RAISE_APPLICATION_ERROR(-20072, 'The rank COMMANDER is used by the business rules and cannot be renamed');
    END IF;
  END IF;
END trg_police_rank_fixed;
/

-- INVESTIGATION is how the application recognizes the detectives who can receive cases.
CREATE OR REPLACE TRIGGER trg_specialty_fixed
BEFORE UPDATE OF name OR DELETE ON specialty
FOR EACH ROW
BEGIN
  IF :OLD.name = 'INVESTIGATION' THEN
    IF DELETING THEN
      RAISE_APPLICATION_ERROR(-20073, 'The specialty INVESTIGATION is used by the business rules and cannot be deleted');
    ELSIF :NEW.name <> :OLD.name THEN
      RAISE_APPLICATION_ERROR(-20073, 'The specialty INVESTIGATION is used by the business rules and cannot be renamed');
    END IF;
  END IF;
END trg_specialty_fixed;
/

SHOW ERRORS

-- ============================================================================
-- Verification: every attempt below must be REJECTED. Everything is rolled back at the end.
-- ============================================================================
SET SERVEROUTPUT ON SIZE UNLIMITED
DECLARE
  v_registered complaint.id%TYPE;
  v_archived   complaint.id%TYPE;
  v_arch_cmd   officer.id%TYPE;
  v_station    police_station.id%TYPE;
  v_commander  officer.id%TYPE;
  v_other_cmd  officer.id%TYPE;
  v_code       PLS_INTEGER;

  PROCEDURE check_result (p_case IN VARCHAR2, p_expected IN PLS_INTEGER, p_actual IN PLS_INTEGER) IS
  BEGIN
    DBMS_OUTPUT.PUT_LINE(p_case || CASE WHEN p_expected = p_actual THEN ' OK - rejected with error '
                                        ELSE ' FAILED - expected ' || p_expected || ' and got ' END || p_actual);
  END check_result;
BEGIN
  SELECT MIN(id) INTO v_registered FROM complaint
   WHERE complaint_status_id = (SELECT id FROM complaint_status WHERE name = 'REGISTERED');
  SELECT police_station_id INTO v_station FROM complaint WHERE id = v_registered;
  SELECT MIN(o.id) INTO v_commander FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
   WHERE o.police_station_id = v_station AND r.name = 'COMMANDER';
  SELECT MIN(o.id) INTO v_other_cmd FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
   WHERE o.police_station_id <> v_station AND r.name = 'COMMANDER';

  v_code := 0;   -- H01: observe by an officer who is not a commander
  BEGIN pkg_complaint_workflow.observe_complaint(v_registered, 12000, 'Not my complaint');
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H01', -20021, v_code);

  v_code := 0;   -- H02: observe by the commander of ANOTHER station
  BEGIN pkg_complaint_workflow.observe_complaint(v_registered, v_other_cmd, 'Another station');
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H02', -20021, v_code);

  v_code := 0;   -- H03: observe a complaint that is not REGISTERED (an ARCHIVED one, by the commander of its own station)
  BEGIN
    SELECT MIN(id) INTO v_archived FROM complaint
     WHERE complaint_status_id = (SELECT id FROM complaint_status WHERE name = 'ARCHIVED');
    SELECT MIN(o.id) INTO v_arch_cmd FROM officer o
      JOIN police_rank r ON r.id = o.police_rank_id
      JOIN complaint c ON c.police_station_id = o.police_station_id
     WHERE c.id = v_archived AND r.name = 'COMMANDER';
    pkg_complaint_workflow.observe_complaint(v_archived, v_arch_cmd, 'Already archived');
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H03', -20024, v_code);

  v_code := 0;   -- H04: observe a complaint that does not exist
  BEGIN pkg_complaint_workflow.observe_complaint(-1, v_commander, 'Nothing here');
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H04', -20001, v_code);

  v_code := 0;   -- H05: assign by an officer who is not a commander
  BEGIN pkg_complaint_workflow.assign_principal(v_registered, 12000, 12001);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H05', -20021, v_code);

  v_code := 0;   -- H06: assign by the commander of ANOTHER station
  BEGIN pkg_complaint_workflow.assign_principal(v_registered, 12000, v_other_cmd);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H06', -20021, v_code);

  v_code := 0;   -- H07: the right commander, but the complaint is not validated
  BEGIN pkg_complaint_workflow.assign_principal(v_registered, 12000, v_commander);
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H07', -20017, v_code);

  v_code := 0;   -- H08: rename a complaint status
  BEGIN UPDATE complaint_status SET name = 'OPEN' WHERE name = 'REGISTERED';
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H08', -20071, v_code);

  v_code := 0;   -- H09: delete a complaint status
  BEGIN DELETE FROM complaint_status WHERE name = 'ARCHIVED';
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H09', -20071, v_code);

  v_code := 0;   -- H10: create a new complaint status
  BEGIN INSERT INTO complaint_status (name) VALUES ('ON_HOLD');
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H10', -20071, v_code);

  v_code := 0;   -- H11: rename the rank COMMANDER
  BEGIN UPDATE police_rank SET name = 'CHIEF' WHERE name = 'COMMANDER';
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H11', -20072, v_code);

  v_code := 0;   -- H12: delete the rank COMMANDER
  BEGIN DELETE FROM police_rank WHERE name = 'COMMANDER';
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H12', -20072, v_code);

  v_code := 0;   -- H13: rename the specialty INVESTIGATION
  BEGIN UPDATE specialty SET name = 'RESEARCH' WHERE name = 'INVESTIGATION';
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H13', -20073, v_code);

  v_code := 0;   -- H14: delete the specialty INVESTIGATION
  BEGIN DELETE FROM specialty WHERE name = 'INVESTIGATION';
  EXCEPTION WHEN OTHERS THEN v_code := SQLCODE; END;
  check_result('H14', -20073, v_code);

  ROLLBACK;
END;
/

SELECT object_name, object_type FROM user_objects WHERE status = 'INVALID';
