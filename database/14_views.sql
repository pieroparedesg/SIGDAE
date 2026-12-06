-- 14_views.sql
-- Run as SIGDAE after the packages. Four views for the crime map and the follow-up of cases.
SET ECHO ON

CREATE OR REPLACE VIEW v_crime_map_sector AS
SELECT s.id AS sector_id, s.name AS sector_name, m.name AS modality,
       TRUNC(c.registered_at, 'MM') AS month_start, COUNT(*) AS total_complaints
  FROM complaint c
  JOIN sector s ON s.id = c.sector_id
  JOIN extortion_modality m ON m.id = c.extortion_modality_id
 GROUP BY s.id, s.name, m.name, TRUNC(c.registered_at, 'MM');

CREATE OR REPLACE VIEW v_detective_workload AS
SELECT o.id AS officer_id, o.cip, o.first_name, o.last_name,
       COUNT(*) AS active_cases,
       pkg_complaint_rules.max_active_cases AS case_limit
  FROM assignment a
  JOIN officer o ON o.id = a.officer_id
  JOIN complaint c ON c.id = a.complaint_id
  JOIN complaint_status s ON s.id = c.complaint_status_id
 WHERE a.assignment_role = 'PRIMARY'
   AND s.name NOT IN ('RESOLVED', 'ARCHIVED')
 GROUP BY o.id, o.cip, o.first_name, o.last_name;

CREATE OR REPLACE VIEW v_complaint_timeline AS
SELECT h.complaint_id, h.id AS history_id, s.name AS status, o.cip AS officer_cip,
       h.changed_at, h.remarks
  FROM status_history h
  JOIN complaint_status s ON s.id = h.complaint_status_id
  JOIN officer o ON o.id = h.officer_id;

-- RN04: the complainant is hidden when the identity is protected.
CREATE OR REPLACE VIEW v_complaint_summary AS
SELECT c.id AS complaint_id, c.registered_at, c.occurred_at, st.name AS status,
       sc.name AS sector_name, m.name AS modality,
       CASE WHEN cp.id IS NULL THEN 'ANONYMOUS'
            WHEN c.identity_protected = 'Y' THEN 'PROTECTED'
            ELSE cp.first_name || ' ' || cp.last_name END AS complainant_name,
       c.demanded_amount, cu.code AS currency_code, c.incident_address
  FROM complaint c
  JOIN complaint_status st ON st.id = c.complaint_status_id
  JOIN sector sc ON sc.id = c.sector_id
  JOIN extortion_modality m ON m.id = c.extortion_modality_id
  LEFT JOIN complainant cp ON cp.id = c.complainant_id
  LEFT JOIN currency cu ON cu.id = c.currency_id;
