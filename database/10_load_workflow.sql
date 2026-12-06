-- 10_load_workflow.sql
-- Run as SIGDAE. Status history, assignments, referrals, interventions, participations and detainees.
-- State class of complaint c is m = MOD(c, 10):
--   0 REGISTERED, 1 VALIDATED, 2-3 UNDER_INVESTIGATION, 4 INTERVENTION_SCHEDULED, 5 REFERRED,
--   6-7 RESOLVED, 8 ARCHIVED early (from UNDER_INVESTIGATION), 9 ARCHIVED after the referral.
-- History step k of a complaint is dated registered_at + (k - 1) * 3 hours and ids are
-- (complaint - 1) * 6 + k, so the last step always has the highest id.
SET ECHO ON

-- Working table with the plan of each complaint (dropped at the end).
CREATE TABLE tmp_case_plan AS
SELECT c.id AS complaint_id, MOD(c.id, 10) AS m,
       CASE MOD(c.id, 10) WHEN 0 THEN 1 WHEN 1 THEN 2 WHEN 2 THEN 3 WHEN 3 THEN 3 WHEN 4 THEN 4
                          WHEN 5 THEN 5 WHEN 6 THEN 6 WHEN 7 THEN 6 WHEN 8 THEN 4 ELSE 6 END AS max_step,
       CASE WHEN MOD(c.id, 10) >= 2 THEN 110 + MOD(8 * TRUNC(c.id / 10) + MOD(c.id, 10) - 2, 2999) END AS principal_id,
       CASE WHEN MOD(c.id, 10) >= 2 THEN 110 + MOD(8 * TRUNC(c.id / 10) + MOD(c.id, 10) - 2 + 1500, 2999) END AS support_id,
       c.police_station_id AS commander_id,
       c.officer_id AS registrant_id, c.registered_at, c.sector_id
  FROM complaint c;

-- 1. Status history
INSERT INTO status_history (id, complaint_id, complaint_status_id, officer_id, changed_at, remarks)
SELECT (p.complaint_id - 1) * 6 + k.n, p.complaint_id,
       CASE WHEN p.m = 8 AND k.n = 4 THEN 7
            WHEN k.n = 6 THEN CASE WHEN p.m = 9 THEN 7 ELSE 6 END
            ELSE k.n END,
       CASE WHEN k.n = 1 THEN p.registrant_id
            WHEN k.n IN (2, 5) THEN p.commander_id
            ELSE p.principal_id END,
       p.registered_at + NUMTODSINTERVAL((k.n - 1) * 3, 'HOUR'),
       CASE WHEN p.m = 8 AND k.n = 4 THEN 'Archived early, insufficient evidence'
            ELSE 'Step ' || k.n || ' completed' END
  FROM tmp_case_plan p
  JOIN (SELECT LEVEL AS n FROM dual CONNECT BY LEVEL <= 6) k ON k.n <= p.max_step;

-- 2. Assignments (80 % of complaints have a principal detective and one support officer)
INSERT INTO assignment (officer_id, complaint_id, assignment_role, assigned_at)
SELECT p.principal_id, p.complaint_id, 'PRIMARY', p.registered_at + NUMTODSINTERVAL(5, 'HOUR')
  FROM tmp_case_plan p WHERE p.m >= 2
UNION ALL
SELECT p.support_id, p.complaint_id, 'SUPPORT', p.registered_at + NUMTODSINTERVAL(5, 'HOUR')
  FROM tmp_case_plan p WHERE p.m >= 2;

-- 3. Referrals to the prosecutor office (classes 5, 6, 7 and 9)
INSERT INTO referral (id, complaint_id, prosecutor_office_id, officer_id, referred_at, report)
SELECT p.complaint_id, p.complaint_id, MOD(p.complaint_id, 10) + 1, p.commander_id,
       p.registered_at + NUMTODSINTERVAL(12, 'HOUR'),
       'Report of the principal detective for complaint ' || p.complaint_id
  FROM tmp_case_plan p WHERE p.m IN (5, 6, 7, 9);

-- 4. Interventions (classes 4 to 7 and 9). Class 4 is still pending.
INSERT INTO intervention (id, complaint_id, sector_id, scheduled_at, intervention_type, outcome)
SELECT p.complaint_id, p.complaint_id, p.sector_id,
       p.registered_at + NUMTODSINTERVAL(11, 'HOUR'),
       CASE WHEN MOD(p.complaint_id, 3) = 0 THEN 'PATROL' ELSE 'INTERVENTION' END,
       CASE WHEN p.m = 4 THEN 'PENDING'
            WHEN MOD(p.complaint_id, 2) = 0 THEN 'WITH_FINDINGS' ELSE 'NO_FINDINGS' END
  FROM tmp_case_plan p WHERE p.m IN (4, 5, 6, 7, 9);

-- 5. Participation: chief, one support officer and one patrol officer per intervention
INSERT INTO participation (officer_id, intervention_id, duty)
SELECT p.principal_id, p.complaint_id, 'CHIEF' FROM tmp_case_plan p WHERE p.m IN (4, 5, 6, 7, 9)
UNION ALL
SELECT p.support_id, p.complaint_id, 'TEAM_MEMBER' FROM tmp_case_plan p WHERE p.m IN (4, 5, 6, 7, 9)
UNION ALL
SELECT 3110 + MOD(p.complaint_id * 3, 9000), p.complaint_id, 'TEAM_MEMBER'
  FROM tmp_case_plan p WHERE p.m IN (4, 5, 6, 7, 9);

-- 6. Detainees only where the intervention had findings (RN17)
INSERT INTO detainee (id, intervention_id, first_name, last_name, national_id)
SELECT i.id, i.id,
       REGEXP_SUBSTR('Luis,Carlos,Jorge,Marco,Pedro,Juan,Miguel,Diego,Victor,Hugo', '[^,]+', 1, MOD(i.id, 10) + 1),
       REGEXP_SUBSTR('Quispe,Flores,Rojas,Mamani,Torres,Garcia,Ramos,Vargas,Castro,Mendoza', '[^,]+', 1, MOD(i.id * 3, 10) + 1),
       TO_CHAR(30000000 + i.id)
  FROM intervention i WHERE i.outcome = 'WITH_FINDINGS';

-- 7. Half of the evidence of an intervention with findings is linked to it (RN17)
UPDATE evidence e
   SET e.intervention_id = e.complaint_id
 WHERE MOD(e.id, 2) = 0
   AND EXISTS (SELECT 1 FROM intervention i
                WHERE i.id = e.complaint_id AND i.outcome = 'WITH_FINDINGS');

DROP TABLE tmp_case_plan PURGE;
COMMIT;

-- 8. Realign every sequence so that the next generated id follows the loaded ids.
DECLARE
  v_max NUMBER;
BEGIN
  FOR t IN (SELECT column_value AS table_name FROM TABLE(SYS.ODCIVARCHAR2LIST(
              'zone',
              'police_division',
              'police_station',
              'sector',
              'neighborhood_board',
              'police_rank',
              'specialty',
              'officer',
              'extortion_modality',
              'complainant',
              'complaint',
              'alert',
              'evidence',
              'complaint_status',
              'status_history',
              'prosecutor_office',
              'referral',
              'intervention',
              'detainee',
              'currency',
              'affected_establishment',
              'extortionist',
              'communication_channel'))) LOOP
    EXECUTE IMMEDIATE 'SELECT NVL(MAX(id), 0) + 1 FROM ' || t.table_name INTO v_max;
    EXECUTE IMMEDIATE 'ALTER SEQUENCE seq_' || t.table_name || ' RESTART START WITH ' || v_max;
  END LOOP;
END;
/
