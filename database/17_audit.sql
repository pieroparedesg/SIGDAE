-- 17_audit.sql: audit table, sequence, trigger and test. Run as SIGDAE after scripts 12 to 14.
SET ECHO ON

CREATE SEQUENCE seq_audit_log START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE audit_log (
  id          NUMBER(12) DEFAULT seq_audit_log.NEXTVAL NOT NULL,
  table_name  VARCHAR2(30)  NOT NULL,
  operation   VARCHAR2(10)  NOT NULL,
  record_id   NUMBER(10)    NOT NULL,
  column_name VARCHAR2(30),
  old_value   VARCHAR2(200),
  new_value   VARCHAR2(200),
  db_user     VARCHAR2(30)  DEFAULT USER NOT NULL,
  changed_at  TIMESTAMP     DEFAULT SYSTIMESTAMP NOT NULL,
  CONSTRAINT pk_audit_log PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT ck_audit_log_operation
    CHECK (operation IN ('INSERT', 'UPDATE', 'DELETE'))
) TABLESPACE ts_sigdae_data;

CREATE INDEX idx_audit_log_table_record
  ON audit_log (table_name, record_id) TABLESPACE ts_sigdae_idx;

CREATE OR REPLACE TRIGGER trg_complaint_audit
AFTER INSERT OR UPDATE OR DELETE ON complaint
FOR EACH ROW
BEGIN
  IF INSERTING THEN
    INSERT INTO audit_log (table_name, operation, record_id)
    VALUES ('COMPLAINT', 'INSERT', :NEW.id);
  ELSIF DELETING THEN
    INSERT INTO audit_log (table_name, operation, record_id)
    VALUES ('COMPLAINT', 'DELETE', :OLD.id);
  ELSE
    IF :OLD.complaint_status_id <> :NEW.complaint_status_id THEN
      INSERT INTO audit_log (table_name, operation, record_id,
                             column_name, old_value, new_value)
      VALUES ('COMPLAINT', 'UPDATE', :OLD.id, 'COMPLAINT_STATUS_ID',
              :OLD.complaint_status_id, :NEW.complaint_status_id);
    END IF;
    IF :OLD.officer_id <> :NEW.officer_id THEN
      INSERT INTO audit_log (table_name, operation, record_id,
                             column_name, old_value, new_value)
      VALUES ('COMPLAINT', 'UPDATE', :OLD.id, 'OFFICER_ID',
              :OLD.officer_id, :NEW.officer_id);
    END IF;
    IF NVL(:OLD.demanded_amount, -1) <> NVL(:NEW.demanded_amount, -1) THEN
      INSERT INTO audit_log (table_name, operation, record_id,
                             column_name, old_value, new_value)
      VALUES ('COMPLAINT', 'UPDATE', :OLD.id, 'DEMANDED_AMOUNT',
              :OLD.demanded_amount, :NEW.demanded_amount);
    END IF;
  END IF;
END trg_complaint_audit;
/

-- Test: change an amount and read the audit trail
UPDATE complaint
   SET demanded_amount = demanded_amount + 500
 WHERE id = (SELECT MIN(id) FROM complaint WHERE demanded_amount IS NOT NULL);
COMMIT;

SELECT operation || ' | complaint ' || record_id || ' | ' || column_name
       || ' | ' || old_value || ' -> ' || new_value
       || ' | ' || db_user || ' | ' || TO_CHAR(changed_at, 'HH24:MI:SS') AS auditoria
  FROM audit_log
 ORDER BY id;
