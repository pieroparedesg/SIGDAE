-- 13_triggers.sql
-- Run as SIGDAE after the packages. Six triggers that protect the business rules.
-- Error codes: -20011 RN11, -20012 RN12, -20013 RN13, -20014 RN14, -20015 RN19,
--              -20016 RN02, -20017 RN09, -20018 RN15.
SET ECHO ON

CREATE OR REPLACE TRIGGER trg_complaint_location
BEFORE INSERT OR UPDATE OF latitude, longitude ON complaint
FOR EACH ROW
BEGIN
  :NEW.location := SDO_GEOMETRY(2001, 4326,
                     SDO_POINT_TYPE(:NEW.longitude, :NEW.latitude, NULL), NULL, NULL);
END trg_complaint_location;
/

CREATE OR REPLACE TRIGGER trg_complaint_state_flow
BEFORE INSERT OR UPDATE OF complaint_status_id ON complaint
FOR EACH ROW
DECLARE
  v_old_status complaint_status.name%TYPE;
  v_new_status complaint_status.name%TYPE;
BEGIN
  SELECT name INTO v_new_status
    FROM complaint_status WHERE id = :NEW.complaint_status_id;
  IF INSERTING THEN
    IF v_new_status <> 'REGISTERED' THEN
      RAISE_APPLICATION_ERROR(-20016,
        'A new complaint must start in REGISTERED status (RN02)');
    END IF;
  ELSIF :NEW.complaint_status_id <> :OLD.complaint_status_id THEN
    SELECT name INTO v_old_status
      FROM complaint_status WHERE id = :OLD.complaint_status_id;
    IF v_old_status IN ('RESOLVED', 'ARCHIVED') THEN
      RAISE_APPLICATION_ERROR(-20015,
        'A closed complaint cannot change status (RN19)');
    ELSIF NOT pkg_complaint_rules.is_valid_transition(v_old_status,
                                                       v_new_status) THEN
      RAISE_APPLICATION_ERROR(-20012,
        'Invalid status transition ' || v_old_status || ' to '
        || v_new_status || ' (RN12)');
    END IF;
  END IF;
END trg_complaint_state_flow;
/

-- RN13: archiving from UNDER_INVESTIGATION needs a reason. The history row is inserted
-- before the complaint changes, so the complaint still holds the previous status here.
CREATE OR REPLACE TRIGGER trg_status_history_rules
BEFORE INSERT ON status_history
FOR EACH ROW
DECLARE
  v_current_status complaint_status.name%TYPE;
  v_new_status     complaint_status.name%TYPE;
BEGIN
  SELECT s.name INTO v_current_status
    FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
   WHERE c.id = :NEW.complaint_id;
  SELECT name INTO v_new_status
    FROM complaint_status WHERE id = :NEW.complaint_status_id;
  IF v_new_status = 'ARCHIVED' AND v_current_status = 'UNDER_INVESTIGATION'
     AND TRIM(:NEW.remarks) IS NULL THEN
    RAISE_APPLICATION_ERROR(-20013,
      'Early archive requires a reason (RN13)');
  END IF;
END trg_status_history_rules;
/

CREATE OR REPLACE TRIGGER trg_status_history_immutable
BEFORE UPDATE OR DELETE ON status_history
FOR EACH ROW
BEGIN
  RAISE_APPLICATION_ERROR(-20014,
    'The status history cannot be modified or deleted (RN14)');
END trg_status_history_immutable;
/

CREATE OR REPLACE TRIGGER trg_assignment_case_limit
FOR INSERT OR UPDATE OF officer_id, assignment_role ON assignment
COMPOUND TRIGGER
  TYPE t_officer_ids IS TABLE OF assignment.officer_id%TYPE
    INDEX BY PLS_INTEGER;
  g_officer_ids t_officer_ids;

  BEFORE EACH ROW IS
    v_status complaint_status.name%TYPE;
  BEGIN
    IF INSERTING THEN
      SELECT s.name INTO v_status
        FROM complaint c
        JOIN complaint_status s ON s.id = c.complaint_status_id
       WHERE c.id = :NEW.complaint_id;
      IF (:NEW.assignment_role = 'PRIMARY'
          AND v_status <> 'VALIDATED_BY_STATION')
         OR (:NEW.assignment_role = 'SUPPORT'
          AND v_status NOT IN ('VALIDATED_BY_STATION', 'UNDER_INVESTIGATION'))
      THEN
        RAISE_APPLICATION_ERROR(-20017,
          'Only validated complaints can be assigned (RN09)');
      END IF;
    END IF;
    IF :NEW.assignment_role = 'PRIMARY' THEN
      g_officer_ids(g_officer_ids.COUNT + 1) := :NEW.officer_id;
    END IF;
  END BEFORE EACH ROW;

  AFTER STATEMENT IS
    v_total PLS_INTEGER;
  BEGIN
    FOR i IN 1 .. g_officer_ids.COUNT LOOP
      SELECT COUNT(*) INTO v_total
        FROM assignment a
        JOIN complaint c ON c.id = a.complaint_id
        JOIN complaint_status s ON s.id = c.complaint_status_id
       WHERE a.officer_id = g_officer_ids(i)
         AND a.assignment_role = 'PRIMARY'
         AND s.name NOT IN ('RESOLVED', 'ARCHIVED');
      IF v_total > pkg_complaint_rules.max_active_cases THEN
        RAISE_APPLICATION_ERROR(-20011,
          'Officer exceeds the active case limit (RN11)');
      END IF;
    END LOOP;
  END AFTER STATEMENT;
END trg_assignment_case_limit;
/

CREATE OR REPLACE TRIGGER trg_intervention_rules
BEFORE INSERT ON intervention
FOR EACH ROW
DECLARE
  v_status complaint_status.name%TYPE;
BEGIN
  SELECT s.name INTO v_status
    FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
   WHERE c.id = :NEW.complaint_id;
  IF v_status <> 'INTERVENTION_SCHEDULED' THEN
    RAISE_APPLICATION_ERROR(-20018,
      'An intervention needs a complaint in INTERVENTION_SCHEDULED status (RN15)');
  END IF;
END trg_intervention_rules;
/
SHOW ERRORS
