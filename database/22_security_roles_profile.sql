-- 22_security_roles_profile.sql
-- Run as SYSTEM, connected to the same container as the sigdae user (FREEPDB1).
-- Creates the password/session profile and one role per business actor.

-- Security profile: password and session policy
CREATE PROFILE profile_sigdae_staff LIMIT
  FAILED_LOGIN_ATTEMPTS 5
  PASSWORD_LOCK_TIME 1
  PASSWORD_LIFE_TIME 90
  PASSWORD_REUSE_TIME 365
  PASSWORD_REUSE_MAX 5
  IDLE_TIME 30
  SESSIONS_PER_USER 3;

-- Roles by business actor
CREATE ROLE role_station_desk;   -- duty officer: registers and validates complaints
CREATE ROLE role_investigator;   -- detectives: assignments and interventions
CREATE ROLE role_analyst;        -- crime map and reports, read only
CREATE ROLE role_data_admin;     -- maintains catalogs, personnel and geography

GRANT CREATE SESSION TO role_station_desk, role_investigator,
                        role_analyst, role_data_admin;
