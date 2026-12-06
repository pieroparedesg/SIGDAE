-- 28_commissioner.sql
-- Run as SYSTEM, connected to FREEPDB1 (same container as the sigdae user).
-- Adds the station commander actor missing from scripts 22-24: role, grants and user.
-- No PASSWORD EXPIRE: the web application connects with this user directly.

-- Role (same pattern as script 22)
CREATE ROLE role_commissioner;   -- station commander: assigns principal, refers to prosecutor
GRANT CREATE SESSION TO role_commissioner;

-- Least privilege (same pattern as script 23): packages and views only, never tables.
-- Granted from SYSTEM, so every object is schema-qualified.
GRANT EXECUTE ON sigdae.pkg_complaint_workflow TO role_commissioner;
GRANT EXECUTE ON sigdae.pkg_complaint_mgmt     TO role_commissioner;
GRANT EXECUTE ON sigdae.pkg_crime_map          TO role_commissioner;
GRANT SELECT  ON sigdae.v_complaint_summary    TO role_commissioner;
GRANT SELECT  ON sigdae.v_complaint_timeline   TO role_commissioner;
GRANT SELECT  ON sigdae.v_detective_workload   TO role_commissioner;

-- User (same profile as the other staff)
CREATE USER u_commissioner01 IDENTIFIED BY "ClaveDev2026"
  PROFILE profile_sigdae_staff;
GRANT role_commissioner TO u_commissioner01;

-- Verification
SELECT u.username, u.profile, u.account_status, r.granted_role
  FROM dba_users u
  JOIN dba_role_privs r ON r.grantee = u.username
 WHERE u.username = 'U_COMMISSIONER01';

SELECT grantee, table_name, privilege
  FROM dba_tab_privs
 WHERE owner = 'SIGDAE' AND grantee = 'ROLE_COMMISSIONER'
 ORDER BY table_name;
