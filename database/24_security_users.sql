-- 24_security_users.sql
-- Run as SYSTEM. Sample users, one per role. Replace each <password> before running.
-- PASSWORD EXPIRE forces every user to choose a new password at first login.

CREATE USER u_desk01 IDENTIFIED BY "<password>"
  PROFILE profile_sigdae_staff PASSWORD EXPIRE;
CREATE USER u_detective01 IDENTIFIED BY "<password>"
  PROFILE profile_sigdae_staff PASSWORD EXPIRE;
CREATE USER u_analyst01 IDENTIFIED BY "<password>"
  PROFILE profile_sigdae_staff PASSWORD EXPIRE;
CREATE USER u_dataadmin01 IDENTIFIED BY "<password>"
  PROFILE profile_sigdae_staff PASSWORD EXPIRE;

GRANT role_station_desk TO u_desk01;
GRANT role_investigator TO u_detective01;
GRANT role_analyst      TO u_analyst01;
GRANT role_data_admin   TO u_dataadmin01;

-- Verification (run as SYSTEM)
SELECT u.username, u.profile, r.granted_role
  FROM dba_users u
  JOIN dba_role_privs r ON r.grantee = u.username
 WHERE u.username LIKE 'U\_%' ESCAPE '\'
 ORDER BY u.username;

SELECT grantee, table_name, privilege
  FROM dba_tab_privs
 WHERE owner = 'SIGDAE'
   AND grantee LIKE 'ROLE\_%' ESCAPE '\'
 ORDER BY grantee, table_name;
