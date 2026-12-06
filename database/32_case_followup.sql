-- 32_case_followup.sql
-- Run as SIGDAE, connected to FREEPDB1, after scripts 12, 13, 23, 28, 29 and 30.
-- Detective follow-up (my cases, progress notes, requests to archive or refer) and the commander's
-- decision on those requests. Adds one table (case_request) and one package (pkg_case_followup).
-- Flow (Entregable 1): the detective only ASKS; the commander authorizes. An approved archive calls
-- archive_early (RN13) and an approved referral calls refer_to_prosecutor (RN18).
-- Error codes (new): -20031 case not assigned to the officer as principal, -20032 case not open,
--   -20033 text too short or missing, -20034 text too long, -20035 archive needs UNDER_INVESTIGATION,
--   -20036 the case already has a pending request, -20037 referral needs INTERVENTION_SCHEDULED,
--   -20038 request already decided, -20039 only the station commander decides, -20040 prosecutor
--   office required. -20001 row not found (as in script 12).
-- Progress notes, requests and decisions also leave a row in status_history with the SAME status
-- (a note, not a transition); the immutable history stays the single timeline of the case.
SET ECHO ON

-- ============================================================================
-- Table, sequence, foreign keys and indexes (same conventions as scripts 02-05)
-- ============================================================================
CREATE SEQUENCE seq_case_request START WITH 1 INCREMENT BY 1 CACHE 100;

-- A request from the principal detective to archive a case early or to refer it to the prosecutor.
CREATE TABLE case_request (
  id                        NUMBER(10) DEFAULT seq_case_request.NEXTVAL NOT NULL,
  complaint_id              NUMBER(10) NOT NULL,
  requested_by              NUMBER(10) NOT NULL,     -- principal detective (officer.id)
  request_type              VARCHAR2(10) NOT NULL,   -- ARCHIVE (reason, RN13) or REFERRAL (report, RN18)
  reason                    VARCHAR2(500) NOT NULL,
  requested_at              TIMESTAMP(0) NOT NULL,
  status                    VARCHAR2(10) NOT NULL,   -- PENDING until the commander decides
  decided_by                NUMBER(10),              -- station commander (officer.id)
  decided_at                TIMESTAMP(0),
  decision_notes            VARCHAR2(300),           -- mandatory when REJECTED
  CONSTRAINT pk_case_request PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT ck_case_request_type
    CHECK (request_type IN ('ARCHIVE', 'REFERRAL')),
  CONSTRAINT ck_case_request_status
    CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
  CONSTRAINT ck_case_request_decision
    CHECK ((status = 'PENDING' AND decided_by IS NULL AND decided_at IS NULL)
        OR (status <> 'PENDING' AND decided_by IS NOT NULL AND decided_at IS NOT NULL)),
  CONSTRAINT ck_case_request_notes
    CHECK (status <> 'REJECTED' OR decision_notes IS NOT NULL),
  CONSTRAINT ck_case_request_reason
    CHECK (request_type = 'REFERRAL' OR LENGTH(reason) <= 300)   -- archive reason fits status_history.remarks
) TABLESPACE ts_sigdae_data;

ALTER TABLE case_request ADD CONSTRAINT fk_case_request_complaint
  FOREIGN KEY (complaint_id) REFERENCES complaint (id);
ALTER TABLE case_request ADD CONSTRAINT fk_case_request_requested_by
  FOREIGN KEY (requested_by) REFERENCES officer (id);
ALTER TABLE case_request ADD CONSTRAINT fk_case_request_decided_by
  FOREIGN KEY (decided_by) REFERENCES officer (id);

CREATE INDEX idx_case_request_complaint_id ON case_request (complaint_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_case_request_requested_by ON case_request (requested_by) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_case_request_decided_by ON case_request (decided_by) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_case_request_status ON case_request (status, requested_at) TABLESPACE ts_sigdae_idx;

-- A complaint has at most one pending request at a time (same idea as uq_assignment_primary, RN10).
CREATE UNIQUE INDEX uq_case_request_pending ON case_request
  (CASE WHEN status = 'PENDING' THEN complaint_id END)
  TABLESPACE ts_sigdae_idx;

COMMENT ON TABLE case_request IS 'Detective requests to archive or refer a case; decided by the station commander';

-- ============================================================================
-- Package
-- ============================================================================
CREATE OR REPLACE PACKAGE pkg_case_followup AS
  -- ---- Detective ----------------------------------------------------------
  -- Cases where the officer is the PRINCIPAL detective, newest assignment first. p_status NULL = all,
  -- 'ACTIVE' = not RESOLVED/ARCHIVED, or a catalog status name.
  -- Columns: complaint_id, registered_at, status, modality, sector_name, complainant_name (RN04),
  --   demanded_amount, currency_code, incident_address, assigned_at, pending_request, total_rows.
  FUNCTION list_my_cases (p_officer_id IN officer.id%TYPE,
                          p_status     IN VARCHAR2 DEFAULT NULL,
                          p_offset     IN NUMBER   DEFAULT 0,
                          p_limit      IN NUMBER   DEFAULT 25) RETURN SYS_REFCURSOR;
  -- Totals of my cases: 'ACTIVE' first, then EVERY catalog status (0 when none). Columns: status, total.
  FUNCTION count_my_cases (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;
  -- Active cases and the limit (RN11). Columns: active_cases, case_limit.
  FUNCTION workload (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;
  -- 'OWN' (the officer is the principal), 'OTHER' (case of someone else) or 'NONE'.
  FUNCTION case_scope (p_officer_id IN officer.id%TYPE,
                       p_complaint_id IN complaint.id%TYPE) RETURN VARCHAR2;
  -- Same columns as pkg_complaint_query.get_detail / get_timeline; no rows unless the scope is 'OWN'.
  FUNCTION get_case_detail (p_officer_id IN officer.id%TYPE,
                            p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR;
  FUNCTION get_case_timeline (p_officer_id IN officer.id%TYPE,
                              p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR;
  -- Progress note on an open case (UNDER_INVESTIGATION or INTERVENTION_SCHEDULED).
  PROCEDURE record_progress (p_officer_id IN officer.id%TYPE,
                             p_complaint_id IN complaint.id%TYPE, p_note IN VARCHAR2);
  -- Requests (status stays the same until the commander decides). RN13: archive only from
  -- UNDER_INVESTIGATION, with a reason. RN18: referral only from INTERVENTION_SCHEDULED, with a report.
  PROCEDURE request_archive (p_officer_id IN officer.id%TYPE,
                             p_complaint_id IN complaint.id%TYPE, p_reason IN VARCHAR2);
  PROCEDURE request_referral (p_officer_id IN officer.id%TYPE,
                              p_complaint_id IN complaint.id%TYPE, p_report IN VARCHAR2);

  -- ---- Requests of a case (detective and commander) -------------------------
  -- All requests of a complaint of the officer's station (or of a case where the officer is the principal
  --   detective, the seed data assigns detectives to cases of other stations), newest first. Columns: id, request_type,
  --   reason, requested_at, requested_by_name, status, decided_by_name, decided_at, decision_notes.
  FUNCTION list_case_requests (p_officer_id IN officer.id%TYPE,
                               p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR;

  -- ---- Station commander ----------------------------------------------------
  -- Pending requests of the commander's station, oldest first. Columns: request_id, complaint_id,
  --   request_type, reason, requested_at, requested_by_name, case_status, modality, sector_name.
  FUNCTION list_pending_requests (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR;
  FUNCTION list_prosecutor_offices RETURN SYS_REFCURSOR;                     -- id, name
  -- 'OWN' (request of the officer's station), 'OTHER' or 'NONE'.
  FUNCTION request_scope (p_officer_id IN officer.id%TYPE,
                          p_request_id IN case_request.id%TYPE) RETURN VARCHAR2;
  -- Approve: ARCHIVE calls archive_early, REFERRAL calls refer_to_prosecutor (needs the office).
  PROCEDURE approve_request (p_officer_id IN officer.id%TYPE, p_request_id IN case_request.id%TYPE,
                             p_prosecutor_office_id IN prosecutor_office.id%TYPE DEFAULT NULL);
  -- Reject: the reason is mandatory. The case keeps its status.
  PROCEDURE reject_request (p_officer_id IN officer.id%TYPE, p_request_id IN case_request.id%TYPE,
                            p_notes IN VARCHAR2);
END pkg_case_followup;
/

CREATE OR REPLACE PACKAGE BODY pkg_case_followup AS

  -- ---- helpers ------------------------------------------------------------
  FUNCTION is_principal (p_officer_id IN officer.id%TYPE, p_complaint_id IN complaint.id%TYPE)
    RETURN BOOLEAN IS
    v_total PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_total FROM assignment
     WHERE officer_id = p_officer_id AND complaint_id = p_complaint_id AND assignment_role = 'PRIMARY';
    RETURN v_total = 1;
  END is_principal;

  FUNCTION is_commander (p_officer_id IN officer.id%TYPE, p_station_id IN police_station.id%TYPE)
    RETURN BOOLEAN IS
    v_total PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_total
      FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
     WHERE o.id = p_officer_id AND o.police_station_id = p_station_id AND r.name = 'COMMANDER';
    RETURN v_total = 1;
  END is_commander;

  FUNCTION station_of (p_officer_id IN officer.id%TYPE) RETURN officer.police_station_id%TYPE IS
    v_station officer.police_station_id%TYPE;
  BEGIN
    SELECT police_station_id INTO v_station FROM officer WHERE id = p_officer_id;
    RETURN v_station;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'officer not found: ' || p_officer_id);
  END station_of;

  FUNCTION status_of (p_complaint_id IN complaint.id%TYPE) RETURN complaint_status.name%TYPE IS
    v_status complaint_status.name%TYPE;
  BEGIN
    SELECT s.name INTO v_status
      FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
     WHERE c.id = p_complaint_id;
    RETURN v_status;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint not found: ' || p_complaint_id);
  END status_of;

  PROCEDURE require_principal (p_officer_id IN officer.id%TYPE, p_complaint_id IN complaint.id%TYPE) IS
  BEGIN
    IF NOT is_principal(p_officer_id, p_complaint_id) THEN
      RAISE_APPLICATION_ERROR(-20031, 'The case is not assigned to this officer as principal detective');
    END IF;
  END require_principal;

  -- Trimmed text with a minimum and a maximum length.
  FUNCTION clean_text (p_text IN VARCHAR2, p_min IN PLS_INTEGER, p_max IN PLS_INTEGER) RETURN VARCHAR2 IS
    v_text VARCHAR2(4000) := TRIM(p_text);
  BEGIN
    IF v_text IS NULL OR LENGTH(v_text) < p_min THEN
      RAISE_APPLICATION_ERROR(-20033, 'The text is required (minimum ' || p_min || ' characters)');
    ELSIF LENGTH(v_text) > p_max THEN
      RAISE_APPLICATION_ERROR(-20034, 'The text is too long (maximum ' || p_max || ' characters)');
    END IF;
    RETURN v_text;
  END clean_text;

  PROCEDURE require_no_pending (p_complaint_id IN complaint.id%TYPE) IS
    v_total PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_total FROM case_request WHERE complaint_id = p_complaint_id AND status = 'PENDING';
    IF v_total > 0 THEN
      RAISE_APPLICATION_ERROR(-20036, 'The case already has a pending request');
    END IF;
  END require_no_pending;

  -- ---- detective: reading ---------------------------------------------------
  FUNCTION list_my_cases (p_officer_id IN officer.id%TYPE,
                          p_status     IN VARCHAR2 DEFAULT NULL,
                          p_offset     IN NUMBER   DEFAULT 0,
                          p_limit      IN NUMBER   DEFAULT 25) RETURN SYS_REFCURSOR IS
    v_offset PLS_INTEGER := GREATEST(NVL(p_offset, 0), 0);
    v_limit  PLS_INTEGER := LEAST(GREATEST(NVL(p_limit, 25), 1), 100);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT x.*, COUNT(*) OVER () AS total_rows
        FROM (SELECT c.id AS complaint_id, c.registered_at, st.name AS status, m.name AS modality,
                     sc.name AS sector_name,
                     CASE WHEN cp.id IS NULL THEN 'ANONYMOUS'
                          WHEN c.identity_protected = 'Y' THEN 'PROTECTED'      -- RN04
                          ELSE cp.first_name || ' ' || cp.last_name END AS complainant_name,
                     c.demanded_amount, cu.code AS currency_code, c.incident_address, a.assigned_at,
                     (SELECT MAX(r.request_type) FROM case_request r
                       WHERE r.complaint_id = c.id AND r.status = 'PENDING') AS pending_request
                FROM assignment a
                JOIN complaint c ON c.id = a.complaint_id
                JOIN complaint_status st ON st.id = c.complaint_status_id
                JOIN extortion_modality m ON m.id = c.extortion_modality_id
                JOIN sector sc ON sc.id = c.sector_id
                LEFT JOIN complainant cp ON cp.id = c.complainant_id
                LEFT JOIN currency cu ON cu.id = c.currency_id
               WHERE a.officer_id = p_officer_id AND a.assignment_role = 'PRIMARY') x
       WHERE p_status IS NULL
          OR (p_status = 'ACTIVE' AND x.status NOT IN ('RESOLVED', 'ARCHIVED'))
          OR (p_status <> 'ACTIVE' AND x.status = p_status)
       ORDER BY x.assigned_at DESC, x.complaint_id DESC
      OFFSET v_offset ROWS FETCH NEXT v_limit ROWS ONLY;
    RETURN cur_result;
  END list_my_cases;

  FUNCTION count_my_cases (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT status, total FROM (
        SELECT 'ACTIVE' AS status, COUNT(*) AS total, 0 AS sort_key
          FROM assignment a
          JOIN complaint c ON c.id = a.complaint_id
          JOIN complaint_status st ON st.id = c.complaint_status_id
         WHERE a.officer_id = p_officer_id AND a.assignment_role = 'PRIMARY'
           AND st.name NOT IN ('RESOLVED', 'ARCHIVED')
        UNION ALL
        SELECT st.name, NVL(x.total, 0), st.id * 10
          FROM complaint_status st
          LEFT JOIN (SELECT c.complaint_status_id AS status_id, COUNT(*) AS total
                       FROM assignment a JOIN complaint c ON c.id = a.complaint_id
                      WHERE a.officer_id = p_officer_id AND a.assignment_role = 'PRIMARY'
                      GROUP BY c.complaint_status_id) x ON x.status_id = st.id)
       ORDER BY sort_key;
    RETURN cur_result;
  END count_my_cases;

  FUNCTION workload (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT pkg_complaint_workflow.count_active_cases(p_officer_id) AS active_cases,
             pkg_complaint_rules.max_active_cases AS case_limit
        FROM dual;
    RETURN cur_result;
  END workload;

  FUNCTION case_scope (p_officer_id IN officer.id%TYPE,
                       p_complaint_id IN complaint.id%TYPE) RETURN VARCHAR2 IS
    v_total PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_total FROM complaint WHERE id = p_complaint_id;
    IF v_total = 0 THEN
      RETURN 'NONE';
    END IF;
    RETURN CASE WHEN is_principal(p_officer_id, p_complaint_id) THEN 'OWN' ELSE 'OTHER' END;
  END case_scope;

  FUNCTION get_case_detail (p_officer_id IN officer.id%TYPE,
                            p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT c.id AS complaint_id, c.registered_at, c.occurred_at, st.name AS status,
             'N' AS observed,
             m.name AS modality, sc.name AS sector_name,
             CASE WHEN cp.id IS NULL THEN 'ANONYMOUS'
                  WHEN c.identity_protected = 'Y' THEN 'PROTECTED'          -- RN04
                  ELSE cp.first_name || ' ' || cp.last_name END AS complainant_name,
             c.demanded_amount, cu.code AS currency_code, c.payment_frequency,
             c.incident_address, c.description,
             ro.first_name || ' ' || ro.last_name AS registered_by,
             pr.id AS principal_id, pr.first_name || ' ' || pr.last_name AS principal_name
        FROM complaint c
        JOIN complaint_status st ON st.id = c.complaint_status_id
        JOIN extortion_modality m ON m.id = c.extortion_modality_id
        JOIN sector sc ON sc.id = c.sector_id
        JOIN officer ro ON ro.id = c.officer_id
        JOIN assignment a ON a.complaint_id = c.id AND a.assignment_role = 'PRIMARY'
                         AND a.officer_id = p_officer_id
        JOIN officer pr ON pr.id = a.officer_id
        LEFT JOIN complainant cp ON cp.id = c.complainant_id
        LEFT JOIN currency cu ON cu.id = c.currency_id
       WHERE c.id = p_complaint_id;
    RETURN cur_result;
  END get_case_detail;

  FUNCTION get_case_timeline (p_officer_id IN officer.id%TYPE,
                              p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT st.name AS status, o.first_name || ' ' || o.last_name AS officer_name,
             h.changed_at, h.remarks
        FROM status_history h
        JOIN complaint_status st ON st.id = h.complaint_status_id
        JOIN officer o ON o.id = h.officer_id
       WHERE h.complaint_id = p_complaint_id
         AND EXISTS (SELECT 1 FROM assignment a WHERE a.complaint_id = p_complaint_id
                        AND a.officer_id = p_officer_id AND a.assignment_role = 'PRIMARY')
       ORDER BY h.changed_at, h.id;
    RETURN cur_result;
  END get_case_timeline;

  -- ---- detective: acting ------------------------------------------------------
  PROCEDURE record_progress (p_officer_id IN officer.id%TYPE,
                             p_complaint_id IN complaint.id%TYPE, p_note IN VARCHAR2) IS
    v_status complaint_status.name%TYPE;
    v_note   VARCHAR2(4000);
  BEGIN
    SAVEPOINT sp_progress;
    require_principal(p_officer_id, p_complaint_id);
    v_status := status_of(p_complaint_id);
    IF v_status NOT IN ('UNDER_INVESTIGATION', 'INTERVENTION_SCHEDULED') THEN
      RAISE_APPLICATION_ERROR(-20032, 'Progress can only be recorded on an open case');
    END IF;
    v_note := clean_text(p_note, 5, 280);
    -- Same status: the trigger of the state flow only checks real transitions.
    pkg_complaint_workflow.change_status(p_complaint_id, v_status, p_officer_id, 'Progress: ' || v_note);
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_progress;
      RAISE;
  END record_progress;

  PROCEDURE request_archive (p_officer_id IN officer.id%TYPE,
                             p_complaint_id IN complaint.id%TYPE, p_reason IN VARCHAR2) IS
    v_status complaint_status.name%TYPE;
    v_reason VARCHAR2(4000);
  BEGIN
    SAVEPOINT sp_request;
    require_principal(p_officer_id, p_complaint_id);
    v_status := status_of(p_complaint_id);
    IF v_status <> 'UNDER_INVESTIGATION' THEN
      RAISE_APPLICATION_ERROR(-20035, 'An archive can only be requested for a case under investigation (RN13)');
    END IF;
    v_reason := clean_text(p_reason, 5, 270);
    require_no_pending(p_complaint_id);
    INSERT INTO case_request (complaint_id, requested_by, request_type, reason, requested_at, status)
    VALUES (p_complaint_id, p_officer_id, 'ARCHIVE', v_reason, SYSTIMESTAMP, 'PENDING');
    pkg_complaint_workflow.change_status(p_complaint_id, v_status, p_officer_id, 'Archive requested: ' || v_reason);
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_request;
      RAISE;
  END request_archive;

  PROCEDURE request_referral (p_officer_id IN officer.id%TYPE,
                              p_complaint_id IN complaint.id%TYPE, p_report IN VARCHAR2) IS
    v_status complaint_status.name%TYPE;
    v_report VARCHAR2(4000);
  BEGIN
    SAVEPOINT sp_request;
    require_principal(p_officer_id, p_complaint_id);
    v_status := status_of(p_complaint_id);
    IF v_status <> 'INTERVENTION_SCHEDULED' THEN
      RAISE_APPLICATION_ERROR(-20037, 'A referral can only be requested for a case with an intervention scheduled');
    END IF;
    v_report := clean_text(p_report, 10, 500);   -- RN18: the report of the principal detective
    require_no_pending(p_complaint_id);
    INSERT INTO case_request (complaint_id, requested_by, request_type, reason, requested_at, status)
    VALUES (p_complaint_id, p_officer_id, 'REFERRAL', v_report, SYSTIMESTAMP, 'PENDING');
    pkg_complaint_workflow.change_status(p_complaint_id, v_status, p_officer_id,
                                         'Referral requested: ' || SUBSTR(v_report, 1, 270));
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_request;
      RAISE;
  END request_referral;

  -- ---- requests of a case -----------------------------------------------------
  FUNCTION list_case_requests (p_officer_id IN officer.id%TYPE,
                               p_complaint_id IN complaint.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT r.id, r.request_type, r.reason, r.requested_at,
             rb.first_name || ' ' || rb.last_name AS requested_by_name, r.status,
             db.first_name || ' ' || db.last_name AS decided_by_name, r.decided_at, r.decision_notes
        FROM case_request r
        JOIN complaint c ON c.id = r.complaint_id
        JOIN officer rb ON rb.id = r.requested_by
        LEFT JOIN officer db ON db.id = r.decided_by
       WHERE r.complaint_id = p_complaint_id
         AND (c.police_station_id = v_station
              OR EXISTS (SELECT 1 FROM assignment a WHERE a.complaint_id = r.complaint_id
                            AND a.officer_id = p_officer_id AND a.assignment_role = 'PRIMARY'))
       ORDER BY r.requested_at DESC, r.id DESC;
    RETURN cur_result;
  END list_case_requests;

  -- ---- station commander --------------------------------------------------------
  FUNCTION list_pending_requests (p_officer_id IN officer.id%TYPE) RETURN SYS_REFCURSOR IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT r.id AS request_id, r.complaint_id, r.request_type, r.reason, r.requested_at,
             rb.first_name || ' ' || rb.last_name AS requested_by_name, st.name AS case_status,
             m.name AS modality, sc.name AS sector_name
        FROM case_request r
        JOIN complaint c ON c.id = r.complaint_id
        JOIN complaint_status st ON st.id = c.complaint_status_id
        JOIN extortion_modality m ON m.id = c.extortion_modality_id
        JOIN sector sc ON sc.id = c.sector_id
        JOIN officer rb ON rb.id = r.requested_by
       WHERE r.status = 'PENDING' AND c.police_station_id = v_station
       ORDER BY r.requested_at, r.id;
    RETURN cur_result;
  END list_pending_requests;

  FUNCTION list_prosecutor_offices RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR SELECT id, name FROM prosecutor_office ORDER BY name;
    RETURN cur_result;
  END list_prosecutor_offices;

  FUNCTION request_scope (p_officer_id IN officer.id%TYPE,
                          p_request_id IN case_request.id%TYPE) RETURN VARCHAR2 IS
    v_station officer.police_station_id%TYPE := station_of(p_officer_id);
    v_other   complaint.police_station_id%TYPE;
  BEGIN
    SELECT c.police_station_id INTO v_other
      FROM case_request r JOIN complaint c ON c.id = r.complaint_id
     WHERE r.id = p_request_id;
    RETURN CASE WHEN v_other = v_station THEN 'OWN' ELSE 'OTHER' END;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RETURN 'NONE';
  END request_scope;

  PROCEDURE approve_request (p_officer_id IN officer.id%TYPE, p_request_id IN case_request.id%TYPE,
                             p_prosecutor_office_id IN prosecutor_office.id%TYPE DEFAULT NULL) IS
    r         case_request%ROWTYPE;
    v_station complaint.police_station_id%TYPE;
  BEGIN
    SAVEPOINT sp_decide;
    -- Lock the request: two decisions cannot run at the same time on the same request.
    SELECT * INTO r FROM case_request WHERE id = p_request_id FOR UPDATE;
    IF r.status <> 'PENDING' THEN
      RAISE_APPLICATION_ERROR(-20038, 'The request was already decided');
    END IF;
    SELECT police_station_id INTO v_station FROM complaint WHERE id = r.complaint_id;
    IF NOT is_commander(p_officer_id, v_station) THEN
      RAISE_APPLICATION_ERROR(-20039, 'Only the station commander can decide a request');
    END IF;
    IF r.request_type = 'ARCHIVE' THEN
      pkg_complaint_workflow.archive_early(r.complaint_id, p_officer_id, r.reason);       -- RN13
    ELSE
      IF p_prosecutor_office_id IS NULL THEN
        RAISE_APPLICATION_ERROR(-20040, 'The prosecutor office is required to approve a referral');
      END IF;
      pkg_complaint_workflow.refer_to_prosecutor(r.complaint_id, p_prosecutor_office_id,
                                                 p_officer_id, r.reason);                  -- RN18
    END IF;
    UPDATE case_request
       SET status = 'APPROVED', decided_by = p_officer_id, decided_at = SYSTIMESTAMP
     WHERE id = r.id;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'request not found: ' || p_request_id);
    WHEN OTHERS THEN
      ROLLBACK TO sp_decide;
      RAISE;
  END approve_request;

  PROCEDURE reject_request (p_officer_id IN officer.id%TYPE, p_request_id IN case_request.id%TYPE,
                            p_notes IN VARCHAR2) IS
    r         case_request%ROWTYPE;
    v_station complaint.police_station_id%TYPE;
    v_notes   VARCHAR2(4000);
  BEGIN
    SAVEPOINT sp_decide;
    SELECT * INTO r FROM case_request WHERE id = p_request_id FOR UPDATE;
    IF r.status <> 'PENDING' THEN
      RAISE_APPLICATION_ERROR(-20038, 'The request was already decided');
    END IF;
    SELECT police_station_id INTO v_station FROM complaint WHERE id = r.complaint_id;
    IF NOT is_commander(p_officer_id, v_station) THEN
      RAISE_APPLICATION_ERROR(-20039, 'Only the station commander can decide a request');
    END IF;
    v_notes := clean_text(p_notes, 5, 250);   -- the reason of a rejection is mandatory
    UPDATE case_request
       SET status = 'REJECTED', decided_by = p_officer_id, decided_at = SYSTIMESTAMP, decision_notes = v_notes
     WHERE id = r.id;
    -- The case keeps its status: a note in the history tells the detective why.
    pkg_complaint_workflow.change_status(r.complaint_id, status_of(r.complaint_id), p_officer_id,
                                         'Request rejected: ' || v_notes);
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'request not found: ' || p_request_id);
    WHEN OTHERS THEN
      ROLLBACK TO sp_decide;
      RAISE;
  END reject_request;
END pkg_case_followup;
/

SHOW ERRORS

-- Least privilege (same pattern as script 23): execute only. The package itself checks who is the
-- principal detective and who is the station commander.
GRANT EXECUTE ON pkg_case_followup TO role_investigator;
GRANT EXECUTE ON pkg_case_followup TO role_commissioner;

-- Verification (as SIGDAE): counts and invalid objects. Expected after this script: 27 tables,
-- 24 sequences, 27 PK, 40 FK, 19 CHECK, 79 indexes (6 new: 1 PK, 4 plain, 1 unique).
SELECT table_name FROM user_tables WHERE table_name = 'CASE_REQUEST';
SELECT constraint_name, constraint_type FROM user_constraints
 WHERE table_name = 'CASE_REQUEST' AND constraint_name NOT LIKE 'SYS\_%' ESCAPE '\' ORDER BY constraint_type, constraint_name;
SELECT index_name, uniqueness, tablespace_name FROM user_indexes WHERE table_name = 'CASE_REQUEST' ORDER BY index_name;
SELECT object_name, object_type FROM user_objects WHERE status = 'INVALID';
SELECT grantee, privilege FROM user_tab_privs_made WHERE table_name = 'PKG_CASE_FOLLOWUP' ORDER BY grantee;
