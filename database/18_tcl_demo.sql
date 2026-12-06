-- 18_tcl_demo.sql (atomicity test with SAVEPOINT and ROLLBACK). Run as SIGDAE after scripts 12 to 14.
SET SERVEROUTPUT ON
DECLARE
  v_before PLS_INTEGER;
  v_after  PLS_INTEGER;
  v_during PLS_INTEGER;
  v_id     complaint.id%TYPE;
BEGIN
  SELECT COUNT(*) INTO v_before FROM complaint;
  SAVEPOINT sp_registro;
  v_id := pkg_complaint_workflow.register_complaint(
            p_modality_id => 1, p_complainant_id => 1, p_officer_id => 1,
            p_occurred_at => SYSTIMESTAMP, p_description => 'Prueba TCL',
            p_incident_address => 'Av. Prueba 123', p_identity_protected => 'N',
            p_latitude => -12.0464, p_longitude => -77.0428);
  SELECT COUNT(*) INTO v_during FROM complaint;
  ROLLBACK TO sp_registro;   -- se simula la caída antes de confirmar
  ROLLBACK;
  SELECT COUNT(*) INTO v_after FROM complaint;
  DBMS_OUTPUT.PUT_LINE('Antes del registro:    ' || v_before);
  DBMS_OUTPUT.PUT_LINE('Tras registrar:        ' || v_during);
  DBMS_OUTPUT.PUT_LINE('Tras el ROLLBACK:      ' || v_after);
END;
/
