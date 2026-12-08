-- 51_pruebas_reglas.sql
-- Rule tests inside the database: each block tries to break one rule and expects the rejection.
-- Run as SIGDAE, connected to FREEPDB1, in a NEW session with nothing pending (every block ends with ROLLBACK,
-- which would also undo uncommitted work of that session). It never commits and keeps no row. Sequences may
-- skip numbers, as with any rolled back insert.
-- It only uses loaded complaints (id <= 31700): no demonstration case and none of 32302, 32304, 32305, 32306.
SET DEFINE OFF
SET FEEDBACK OFF
SET SERVEROUTPUT ON SIZE UNLIMITED

PROMPT ==== PRUEBAS DE REGLAS EN LA BASE (todas terminan con ROLLBACK) ====

-- -20081: only the desk officer of the station corrects. Actor: the station commander.
DECLARE
  v_complaint complaint.id%TYPE;
  v_commander officer.id%TYPE;
  v_before    VARCHAR2(100);
  v_after     VARCHAR2(100);
BEGIN
  SELECT (SELECT COUNT(*) FROM complaint) || '/' || (SELECT COUNT(*) FROM status_history) || '/' || (SELECT COUNT(*) FROM audit_log)
    INTO v_before FROM dual;
  SELECT MIN(c.id) INTO v_complaint FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
   WHERE s.name = 'REGISTERED' AND c.police_station_id = 1 AND c.id <= 31700;
  SELECT MIN(o.id) INTO v_commander FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
   WHERE r.name = 'COMMANDER' AND o.police_station_id = 1;
  BEGIN
    pkg_ui_workflow.correct_complaint(v_complaint, v_commander, NULL, 'PRUEBA DE REGLA');
    DBMS_OUTPUT.PUT_LINE('FALLO -20081 no se rechazo');
  EXCEPTION
    WHEN OTHERS THEN
      DBMS_OUTPUT.PUT_LINE(CASE WHEN SQLCODE = -20081 THEN 'OK  -20081 rechazado: ' ELSE 'FALLO -20081, salio otro error: ' END || SQLERRM);
  END;
  ROLLBACK;
  SELECT (SELECT COUNT(*) FROM complaint) || '/' || (SELECT COUNT(*) FROM status_history) || '/' || (SELECT COUNT(*) FROM audit_log)
    INTO v_after FROM dual;
  DBMS_OUTPUT.PUT_LINE('    denuncias/historial/auditoria ' || v_before || ' antes, ' || v_after || ' despues');
END;
/

-- -20082: clarification too short. The complaint is observed first, inside the same transaction.
DECLARE
  v_complaint complaint.id%TYPE;
  v_commander officer.id%TYPE;
  v_desk      officer.id%TYPE;
  v_before    VARCHAR2(100);
  v_after     VARCHAR2(100);
BEGIN
  SELECT (SELECT COUNT(*) FROM complaint) || '/' || (SELECT COUNT(*) FROM status_history) || '/' || (SELECT COUNT(*) FROM audit_log)
    INTO v_before FROM dual;
  SELECT MIN(c.id) INTO v_complaint FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
   WHERE s.name = 'REGISTERED' AND c.police_station_id = 1 AND c.id <= 31700;
  SELECT MIN(o.id) INTO v_commander FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
   WHERE r.name = 'COMMANDER' AND o.police_station_id = 1;
  SELECT MIN(o.id) INTO v_desk FROM officer o JOIN specialty sp ON sp.id = o.specialty_id
   WHERE sp.name = 'STATION_DESK' AND o.police_station_id = 1 AND o.status = 'ACTIVE';
  BEGIN
    pkg_complaint_workflow.observe_complaint(v_complaint, v_commander, 'PRUEBA DE REGLA');
    pkg_ui_workflow.correct_complaint(v_complaint, v_desk, NULL, 'abc');
    DBMS_OUTPUT.PUT_LINE('FALLO -20082 no se rechazo');
  EXCEPTION
    WHEN OTHERS THEN
      DBMS_OUTPUT.PUT_LINE(CASE WHEN SQLCODE = -20082 THEN 'OK  -20082 rechazado: ' ELSE 'FALLO -20082, salio otro error: ' END || SQLERRM);
  END;
  ROLLBACK;
  SELECT (SELECT COUNT(*) FROM complaint) || '/' || (SELECT COUNT(*) FROM status_history) || '/' || (SELECT COUNT(*) FROM audit_log)
    INTO v_after FROM dual;
  DBMS_OUTPUT.PUT_LINE('    denuncias/historial/auditoria ' || v_before || ' antes, ' || v_after || ' despues');
END;
/

-- -20084: the sector belongs to another station.
DECLARE
  v_desk   officer.id%TYPE;
  v_sector sector.id%TYPE;
  v_new    complaint.id%TYPE;
  v_when   TIMESTAMP;
  v_before VARCHAR2(100);
  v_after  VARCHAR2(100);
BEGIN
  SELECT (SELECT COUNT(*) FROM complaint) || '/' || (SELECT COUNT(*) FROM status_history) || '/' || (SELECT COUNT(*) FROM audit_log)
    INTO v_before FROM dual;
  SELECT MIN(o.id) INTO v_desk FROM officer o JOIN specialty sp ON sp.id = o.specialty_id
   WHERE sp.name = 'STATION_DESK' AND o.police_station_id = 1 AND o.status = 'ACTIVE';
  SELECT MIN(id) INTO v_sector FROM sector WHERE police_station_id <> 1;
  SELECT CAST(SYS_EXTRACT_UTC(SYSTIMESTAMP) AS TIMESTAMP) - INTERVAL '1' DAY INTO v_when FROM dual;
  BEGIN
    v_new := pkg_ui_workflow.register_complaint_at(1, NULL, v_desk, v_when,
               'PRUEBA DE REGLA', 'PRUEBA DE REGLA', 'N', v_sector, -12.05, -77.05);
    DBMS_OUTPUT.PUT_LINE('FALLO -20084 no se rechazo');
  EXCEPTION
    WHEN OTHERS THEN
      DBMS_OUTPUT.PUT_LINE(CASE WHEN SQLCODE = -20084 THEN 'OK  -20084 rechazado: ' ELSE 'FALLO -20084, salio otro error: ' END || SQLERRM);
  END;
  ROLLBACK;
  SELECT (SELECT COUNT(*) FROM complaint) || '/' || (SELECT COUNT(*) FROM status_history) || '/' || (SELECT COUNT(*) FROM audit_log)
    INTO v_after FROM dual;
  DBMS_OUTPUT.PUT_LINE('    denuncias/historial/auditoria ' || v_before || ' antes, ' || v_after || ' despues');
END;
/

-- -20085: demand channel outside the list.
DECLARE
  v_desk   officer.id%TYPE;
  v_sector sector.id%TYPE;
  v_new    complaint.id%TYPE;
  v_when   TIMESTAMP;
  v_before VARCHAR2(100);
  v_after  VARCHAR2(100);
BEGIN
  SELECT (SELECT COUNT(*) FROM complaint) || '/' || (SELECT COUNT(*) FROM status_history) || '/' || (SELECT COUNT(*) FROM audit_log)
    INTO v_before FROM dual;
  SELECT MIN(o.id) INTO v_desk FROM officer o JOIN specialty sp ON sp.id = o.specialty_id
   WHERE sp.name = 'STATION_DESK' AND o.police_station_id = 1 AND o.status = 'ACTIVE';
  SELECT MIN(id) INTO v_sector FROM sector WHERE police_station_id = 1;
  SELECT CAST(SYS_EXTRACT_UTC(SYSTIMESTAMP) AS TIMESTAMP) - INTERVAL '1' DAY INTO v_when FROM dual;
  BEGIN
    v_new := pkg_ui_workflow.register_complaint_at(1, NULL, v_desk, v_when,
               'PRUEBA DE REGLA', 'PRUEBA DE REGLA', 'N', v_sector, -12.05, -77.05, p_channel => 'FAX');
    DBMS_OUTPUT.PUT_LINE('FALLO -20085 no se rechazo');
  EXCEPTION
    WHEN OTHERS THEN
      DBMS_OUTPUT.PUT_LINE(CASE WHEN SQLCODE = -20085 THEN 'OK  -20085 rechazado: ' ELSE 'FALLO -20085, salio otro error: ' END || SQLERRM);
  END;
  ROLLBACK;
  SELECT (SELECT COUNT(*) FROM complaint) || '/' || (SELECT COUNT(*) FROM status_history) || '/' || (SELECT COUNT(*) FROM audit_log)
    INTO v_after FROM dual;
  DBMS_OUTPUT.PUT_LINE('    denuncias/historial/auditoria ' || v_before || ' antes, ' || v_after || ' despues');
END;
/

-- -20014 (RN14): the status history cannot be updated nor deleted. It is a trigger, not a package:
-- the statements go straight to the table. If the trigger did not stop them, the ROLLBACK would undo them.
DECLARE
  v_history status_history.id%TYPE;
  v_before  VARCHAR2(100);
  v_after   VARCHAR2(100);
BEGIN
  SELECT (SELECT COUNT(*) FROM complaint) || '/' || (SELECT COUNT(*) FROM status_history) || '/' || (SELECT COUNT(*) FROM audit_log)
    INTO v_before FROM dual;
  SELECT MIN(h.id) INTO v_history FROM status_history h WHERE h.complaint_id =
         (SELECT MIN(id) FROM complaint WHERE police_station_id = 1 AND id <= 31700);
  BEGIN
    UPDATE status_history SET remarks = remarks WHERE id = v_history;
    DBMS_OUTPUT.PUT_LINE('FALLO -20014 el UPDATE no se rechazo');
  EXCEPTION
    WHEN OTHERS THEN
      DBMS_OUTPUT.PUT_LINE(CASE WHEN SQLCODE = -20014 THEN 'OK  -20014 rechazado (UPDATE): ' ELSE 'FALLO -20014, salio otro error: ' END || SQLERRM);
  END;
  ROLLBACK;
  BEGIN
    DELETE FROM status_history WHERE id = v_history;
    DBMS_OUTPUT.PUT_LINE('FALLO -20014 el DELETE no se rechazo');
  EXCEPTION
    WHEN OTHERS THEN
      DBMS_OUTPUT.PUT_LINE(CASE WHEN SQLCODE = -20014 THEN 'OK  -20014 rechazado (DELETE): ' ELSE 'FALLO -20014, salio otro error: ' END || SQLERRM);
  END;
  ROLLBACK;
  SELECT (SELECT COUNT(*) FROM complaint) || '/' || (SELECT COUNT(*) FROM status_history) || '/' || (SELECT COUNT(*) FROM audit_log)
    INTO v_after FROM dual;
  DBMS_OUTPUT.PUT_LINE('    denuncias/historial/auditoria ' || v_before || ' antes, ' || v_after || ' despues');
END;
/

ROLLBACK;
SET FEEDBACK ON
