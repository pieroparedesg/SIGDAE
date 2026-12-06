-- 19_concurrency_demo.sql: RN11 under concurrency. Run as SIGDAE.
-- Part 1: preparation. Parts 2 and 3: run in two separate connections (two SQL Developer unshared worksheets).
-- assign_principal locks the officer row (SELECT ... FOR UPDATE) before inserting.
-- Since script 31 the actor of assign_principal must be the commander of the complaint's station, so each call
-- looks that commander up (the detective 111 stays the assigned officer).
SET SERVEROUTPUT ON

-- Part 1: active cases per detective, validated complaints without primary, raise detective 111 to 9 cases
-- Distribution of active cases per detective
SELECT activos, COUNT(*) AS detectives
  FROM (SELECT pkg_complaint_workflow.count_active_cases(officer_id) AS activos
          FROM (SELECT DISTINCT officer_id FROM assignment))
 GROUP BY activos
 ORDER BY activos;

-- Find a detective with 5 active cases (used in the tests: officer 111)
SELECT a.officer_id
  FROM assignment a
  JOIN complaint c ON c.id = a.complaint_id
  JOIN complaint_status s ON s.id = c.complaint_status_id
 WHERE a.assignment_role = 'PRIMARY'
   AND s.name NOT IN ('RESOLVED', 'ARCHIVED')
 GROUP BY a.officer_id
HAVING COUNT(*) = 5
 ORDER BY a.officer_id
 FETCH FIRST 1 ROWS ONLY;

-- Validated complaints without a principal detective
SELECT COUNT(*) AS validated_without_principal
  FROM complaint c
  JOIN complaint_status s ON s.id = c.complaint_status_id
 WHERE s.name = 'VALIDATED_BY_STATION'
   AND NOT EXISTS (SELECT 1 FROM assignment a
                    WHERE a.complaint_id = c.id
                      AND a.assignment_role = 'PRIMARY');

-- Raise detective 111 from 5 to 9 active cases using assign_principal
DECLARE
  v_actor officer.id%TYPE;
BEGIN
  FOR r IN (SELECT c.id FROM complaint c
              JOIN complaint_status s ON s.id = c.complaint_status_id
             WHERE s.name = 'VALIDATED_BY_STATION'
               AND NOT EXISTS (SELECT 1 FROM assignment a
                                WHERE a.complaint_id = c.id
                                  AND a.assignment_role = 'PRIMARY')
             ORDER BY c.id
             FETCH FIRST 4 ROWS ONLY) LOOP
    -- script 31: the actor is the commander of the complaint's station
    SELECT o.id INTO v_actor FROM officer o JOIN police_rank k ON k.id = o.police_rank_id
                                 JOIN complaint c ON c.police_station_id = o.police_station_id
     WHERE c.id = r.id AND k.name = 'COMMANDER';
    pkg_complaint_workflow.assign_principal(r.id, 111, v_actor);
  END LOOP;
  COMMIT;
  DBMS_OUTPUT.PUT_LINE('Detective 111 | active cases: ' ||
                       pkg_complaint_workflow.count_active_cases(111));
END;
/

-- Two validated complaints without a principal detective (used in the tests: 51 and 61)
SELECT c.id AS complaint_id
  FROM complaint c
  JOIN complaint_status s ON s.id = c.complaint_status_id
 WHERE s.name = 'VALIDATED_BY_STATION'
   AND NOT EXISTS (SELECT 1 FROM assignment a
                    WHERE a.complaint_id = c.id
                      AND a.assignment_role = 'PRIMARY')
 ORDER BY c.id
 FETCH FIRST 2 ROWS ONLY;

-- Part 2: session A (no COMMIT yet). The detective reaches 10 active cases.
DECLARE
  v_actor officer.id%TYPE;
BEGIN
  SELECT o.id INTO v_actor FROM officer o JOIN police_rank k ON k.id = o.police_rank_id
                               JOIN complaint c ON c.police_station_id = o.police_station_id
   WHERE c.id = 51 AND k.name = 'COMMANDER';
  pkg_complaint_workflow.assign_principal(51, 111, v_actor);
END;
/

SELECT pkg_complaint_workflow.count_active_cases(111) AS active_cases_111
  FROM dual;

-- Part 3: session B (waits on the lock held by session A)
DECLARE
  v_actor officer.id%TYPE;
BEGIN
  SELECT o.id INTO v_actor FROM officer o JOIN police_rank k ON k.id = o.police_rank_id
                               JOIN complaint c ON c.police_station_id = o.police_station_id
   WHERE c.id = 61 AND k.name = 'COMMANDER';
  pkg_complaint_workflow.assign_principal(61, 111, v_actor);
END;
/

-- Session A, after seeing session B waiting:
COMMIT;
-- Session B then fails with ORA-20011 (RN11).

-- Final state: detective 111 has 10 active cases and complaint 61 stays unassigned
SELECT pkg_complaint_workflow.count_active_cases(111) AS active_cases_111
  FROM dual;
SELECT officer_id, assignment_role
  FROM assignment
 WHERE complaint_id = 61;
