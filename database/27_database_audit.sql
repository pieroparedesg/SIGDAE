-- 27_database_audit.sql
-- Database auditing with unified audit policies.
-- Part 1 runs as SYSTEM (use SYS as SYSDBA if ORA-01031 appears).

-- Who connects to the database
CREATE AUDIT POLICY pol_sigdae_logon
  ACTIONS LOGON;

-- Structural and security changes
CREATE AUDIT POLICY pol_sigdae_ddl
  ACTIONS CREATE USER, ALTER USER, DROP USER,
          CREATE ROLE, DROP ROLE, GRANT, REVOKE,
          CREATE TABLE, ALTER TABLE, DROP TABLE, TRUNCATE TABLE;

-- Access to the identities of complainants
CREATE AUDIT POLICY pol_sigdae_sensitive
  ACTIONS SELECT ON sigdae.complainant,
          UPDATE ON sigdae.complainant,
          DELETE ON sigdae.complainant;

AUDIT POLICY pol_sigdae_logon;
AUDIT POLICY pol_sigdae_ddl;
AUDIT POLICY pol_sigdae_sensitive;

-- Part 2 runs as sigdae: generates activity that the policies must record
SELECT COUNT(*) FROM complainant;
CREATE TABLE audit_test (id NUMBER);
DROP TABLE audit_test PURGE;

-- Part 3 runs as SYSTEM: reads the audit trail
SELECT TO_CHAR(event_timestamp, 'HH24:MI:SS') AS event_time,
       dbusername, action_name, object_name, unified_audit_policies
  FROM unified_audit_trail
 WHERE dbusername = 'SIGDAE'
   AND unified_audit_policies LIKE '%POL_SIGDAE%'
 ORDER BY event_timestamp DESC
 FETCH FIRST 10 ROWS ONLY;
