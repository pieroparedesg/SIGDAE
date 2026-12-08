-- 46_analyst_privacy.sql
-- Run as SIGDAE (owner of the objects), connected to FREEPDB1, after scripts 23 and 34.
-- Removes from role_analyst every read path to personal data. It only revokes: no table, view, package or row changes.
-- Idempotent: a privilege that is already gone is skipped. If script 23 is run again, run this script again.
--
-- Audit of what role_analyst could read or execute (scripts 22, 23 and 34):
--   v_complaint_summary   SELECT   complainant name, incident address, demanded amount      -> REVOKE
--   pkg_crime_map         EXECUTE  complaints_near returns incident_address                 -> REVOKE
--   v_detective_workload  SELECT   CIP, first and last name of police officers (staff data) -> REVOKE
--   v_crime_map_sector    SELECT   counts per sector, modality and month                    -> kept
--   pkg_crime_analytics   EXECUTE  no complainant, description or address                   -> kept
-- None of the revoked privileges is used by the analyst screens: the web application reads only
-- pkg_crime_analytics with the analyst account. The other roles keep their own grants.
SET SERVEROUTPUT ON
SET ECHO ON

-- ============================================================================
-- Part 0. What role_analyst has before (read only)
-- ============================================================================
SELECT grantee, table_name, privilege
  FROM user_tab_privs_made
 WHERE grantee IN ('ROLE_ANALYST', 'U_ANALYST01', 'PUBLIC')
 ORDER BY grantee, table_name;

-- ============================================================================
-- Part 1. Revoke
-- ============================================================================
DECLARE
  PROCEDURE revoke_if_granted (p_privilege IN VARCHAR2, p_object IN VARCHAR2) IS
    v_total PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_total
      FROM user_tab_privs_made
     WHERE grantee = 'ROLE_ANALYST' AND table_name = p_object AND privilege = p_privilege;
    IF v_total = 0 THEN
      DBMS_OUTPUT.PUT_LINE('skipped (not granted): ' || p_privilege || ' ON ' || p_object);
    ELSE
      EXECUTE IMMEDIATE 'REVOKE ' || p_privilege || ' ON ' || p_object || ' FROM role_analyst';
      DBMS_OUTPUT.PUT_LINE('revoked: ' || p_privilege || ' ON ' || p_object);
    END IF;
  END revoke_if_granted;
BEGIN
  revoke_if_granted('SELECT',  'V_COMPLAINT_SUMMARY');
  revoke_if_granted('EXECUTE', 'PKG_CRIME_MAP');
  revoke_if_granted('SELECT',  'V_DETECTIVE_WORKLOAD');
END;
/

-- ============================================================================
-- Part 2. Check against the data dictionary. It fails with ORA-20099 if something is left.
-- ============================================================================
DECLARE
  v_problems PLS_INTEGER := 0;

  PROCEDURE report (p_text IN VARCHAR2) IS
  BEGIN
    v_problems := v_problems + 1;
    DBMS_OUTPUT.PUT_LINE('PROBLEM: ' || p_text);
  END report;
BEGIN
  -- a) only the two expected privileges, for the role, the sample user and PUBLIC
  --    INHERIT PRIVILEGES to PUBLIC is ignored: Oracle grants it by default on every user. It only controls
  --    whose privileges an invoker's rights program may use, and gives no access to any data.
  FOR r IN (SELECT grantee, table_name, privilege
              FROM user_tab_privs_made
             WHERE grantee IN ('ROLE_ANALYST', 'U_ANALYST01', 'PUBLIC')
               AND NOT (grantee = 'PUBLIC' AND privilege = 'INHERIT PRIVILEGES')
               AND NOT (grantee = 'ROLE_ANALYST' AND table_name = 'PKG_CRIME_ANALYTICS' AND privilege = 'EXECUTE')
               AND NOT (grantee = 'ROLE_ANALYST' AND table_name = 'V_CRIME_MAP_SECTOR' AND privilege = 'SELECT')) LOOP
    report('unexpected privilege ' || r.privilege || ' ON ' || r.table_name || ' TO ' || r.grantee);
  END LOOP;

  -- b) no readable table or view exposes a column with personal data
  FOR r IN (SELECT c.table_name, c.column_name
              FROM user_tab_privs_made p
              JOIN user_tab_columns c ON c.table_name = p.table_name
             WHERE p.grantee IN ('ROLE_ANALYST', 'U_ANALYST01', 'PUBLIC')
               AND REGEXP_LIKE(c.column_name,
                     'COMPLAINANT|ADDRESS|DESCRIPTION|FIRST_NAME|LAST_NAME|DNI|DOCUMENT|PHONE|EMAIL|CIP')) LOOP
    report(r.table_name || ' exposes the column ' || r.column_name);
  END LOOP;

  -- c) no executable package reads complainant, description or address (comments are ignored)
  FOR r IN (SELECT DISTINCT s.name, s.line
              FROM user_tab_privs_made p
              JOIN user_source s ON s.name = p.table_name AND s.type IN ('PACKAGE', 'PACKAGE BODY')
             WHERE p.grantee IN ('ROLE_ANALYST', 'U_ANALYST01', 'PUBLIC')
               AND REGEXP_LIKE(REGEXP_REPLACE(s.text, '--.*', ''), 'incident_address|complainant|description', 'i')) LOOP
    report(r.name || ' mentions personal data in line ' || r.line);
  END LOOP;

  IF v_problems > 0 THEN
    RAISE_APPLICATION_ERROR(-20099, v_problems || ' problem(s): role_analyst can still reach personal data');
  END IF;
  DBMS_OUTPUT.PUT_LINE('OK: role_analyst keeps only pkg_crime_analytics and v_crime_map_sector');
END;
/

-- ============================================================================
-- Part 3. Optional, run as SYSTEM: privileges that SIGDAE cannot see. Expected: only the role
-- ROLE_ANALYST for the user, CREATE SESSION for the role and no other object privilege on SIGDAE.
-- ============================================================================
-- SELECT grantee, granted_role FROM dba_role_privs WHERE grantee IN ('U_ANALYST01', 'ROLE_ANALYST');
-- SELECT grantee, privilege FROM dba_sys_privs WHERE grantee IN ('U_ANALYST01', 'ROLE_ANALYST', 'PUBLIC')
--    AND privilege LIKE '%ANY%';
-- SELECT grantee, owner, table_name, privilege FROM dba_tab_privs
--  WHERE owner = 'SIGDAE' AND grantee IN ('U_ANALYST01', 'ROLE_ANALYST', 'PUBLIC') ORDER BY grantee, table_name;

-- ============================================================================
-- Part 4. Manual test, by hand, in a connection of u_analyst01 (never as SIGDAE).
-- Statements 1 to 3 MUST FAIL for lack of privilege. Oracle hides what a user cannot reach, so the
-- message is ORA-00942 (table or view does not exist) or ORA-41900 (missing privilege) for the views,
-- and ORA-06550 with PLS-00201 (identifier must be declared) for the package.
-- ============================================================================
-- 1) SELECT complainant_name, incident_address FROM sigdae.v_complaint_summary FETCH FIRST 1 ROWS ONLY;
-- 2) SELECT first_name, last_name FROM sigdae.v_detective_workload FETCH FIRST 1 ROWS ONLY;
-- 3) DECLARE c SYS_REFCURSOR; BEGIN c := sigdae.pkg_crime_map.complaints_near(-12.05, -77.04, 500); END;
--    /
-- Control, MUST WORK (it is what the application uses):
-- 4) VAR c REFCURSOR
--    EXEC :c := sigdae.pkg_crime_analytics.summary_totals(NULL, NULL, NULL, NULL, NULL)
--    PRINT c
