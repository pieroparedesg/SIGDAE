-- 33_demo_intervention_case.sql
-- DEMONSTRATION DATA, NOT PRODUCTION DATA. Run as SIGDAE, connected to FREEPDB1, after script 32.
-- Creates ONE complaint of station 1 that goes through the real workflow up to INTERVENTION_SCHEDULED,
-- with detective officer 1200 as principal detective. The seed data has no case in that status, and a
-- referral to the prosecutor (RN18) can only be requested and approved from it.
-- Rows created: 1 complaint (+ 4 status_history rows), 1 assignment, 1 intervention, 1 participation.
-- Detective 1200 gets one more active case (counts towards the limit of 10, RN11).
-- The description starts with 'DEMO DATA (script 33)' so the row can be found and explained.
-- The script does nothing if the demo case already exists.
SET SERVEROUTPUT ON
SET ECHO ON

DECLARE
  c_marker     CONSTANT VARCHAR2(40) := 'DEMO DATA (script 33)';
  c_desk       CONSTANT officer.id%TYPE := 655;    -- duty officer of station 1 (u_desk01)
  c_commander  CONSTANT officer.id%TYPE := 1;      -- commander of station 1 (u_commissioner01)
  c_detective  CONSTANT officer.id%TYPE := 1200;   -- principal detective (u_detective01)
  v_existing   PLS_INTEGER;
  v_complaint  complaint.id%TYPE;
  v_chief      intervention.id%TYPE;
BEGIN
  SELECT COUNT(*) INTO v_existing FROM complaint WHERE description LIKE c_marker || '%';
  IF v_existing > 0 THEN
    DBMS_OUTPUT.PUT_LINE('The demo case already exists: nothing was created.');
    RETURN;
  END IF;

  -- Point of sector 110 (a sector of station 1) so the complaint belongs to station 1.
  v_complaint := pkg_complaint_workflow.register_complaint(
    p_modality_id        => 1,
    p_complainant_id     => NULL,                                   -- anonymous complainant
    p_officer_id         => c_desk,
    p_occurred_at        => CAST(SYSTIMESTAMP - INTERVAL '3' DAY AS TIMESTAMP),
    p_description        => c_marker || ': demo case with an intervention scheduled.',
    p_incident_address   => 'Av. Demo 100, sector 110',
    p_identity_protected => 'N',
    p_latitude           => -12.111611,
    p_longitude          => -77.064064,
    p_demanded_amount    => 2500,
    p_currency_id        => 1,
    p_payment_frequency  => 'WEEKLY');
  pkg_complaint_workflow.validate_complaint(v_complaint, c_commander);
  pkg_complaint_workflow.assign_principal(v_complaint, c_detective, c_commander);
  v_chief := pkg_intervention_proc.schedule_intervention(
    v_complaint, CAST(SYSTIMESTAMP + INTERVAL '2' DAY AS TIMESTAMP), 'INTERVENTION', c_detective);
  COMMIT;
  DBMS_OUTPUT.PUT_LINE('Demo case created: complaint ' || v_complaint || ', intervention ' || v_chief);
EXCEPTION
  WHEN OTHERS THEN
    ROLLBACK;
    RAISE;
END;
/

-- Verification
SELECT c.id, s.name AS status, a.officer_id AS principal_detective
  FROM complaint c
  JOIN complaint_status s ON s.id = c.complaint_status_id
  JOIN assignment a ON a.complaint_id = c.id AND a.assignment_role = 'PRIMARY'
 WHERE c.description LIKE 'DEMO DATA (script 33)%';
