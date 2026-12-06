-- 01_tablespaces_and_user.sql
-- Run as SYSTEM connected to the pluggable database FREEPDB1 (not CDB$ROOT).
-- Creates the two tablespaces, the SIGDAE user and its privileges.
SET ECHO ON
SET SERVEROUTPUT ON
SELECT sys_context('USERENV', 'CON_NAME') AS container FROM dual;

-- The server has no db_create_file_dest, so the datafiles go in the same folder
-- as the existing SYSTEM datafile of this pluggable database.
DECLARE
  v_dir VARCHAR2(400);
BEGIN
  SELECT SUBSTR(file_name, 1, INSTR(file_name, '/', -1))
    INTO v_dir FROM dba_data_files
   WHERE tablespace_name = 'SYSTEM' AND ROWNUM = 1;
  DBMS_OUTPUT.PUT_LINE('Datafile folder: ' || v_dir);
  EXECUTE IMMEDIATE 'CREATE TABLESPACE ts_sigdae_data DATAFILE ''' || v_dir
    || 'ts_sigdae_data01.dbf'' SIZE 256M AUTOEXTEND ON NEXT 64M MAXSIZE 2G '
    || 'EXTENT MANAGEMENT LOCAL SEGMENT SPACE MANAGEMENT AUTO';
  EXECUTE IMMEDIATE 'CREATE TABLESPACE ts_sigdae_idx DATAFILE ''' || v_dir
    || 'ts_sigdae_idx01.dbf'' SIZE 128M AUTOEXTEND ON NEXT 32M MAXSIZE 1G '
    || 'EXTENT MANAGEMENT LOCAL SEGMENT SPACE MANAGEMENT AUTO';
END;
/

-- Change the password before using the schema outside a classroom.
CREATE USER sigdae IDENTIFIED BY "Sigdae#2026"
  DEFAULT TABLESPACE ts_sigdae_data
  TEMPORARY TABLESPACE temp
  QUOTA UNLIMITED ON ts_sigdae_data
  QUOTA UNLIMITED ON ts_sigdae_idx;

GRANT CREATE SESSION, CREATE TABLE, CREATE SEQUENCE, CREATE VIEW,
      CREATE PROCEDURE, CREATE TRIGGER, CREATE TYPE TO sigdae;

-- Evidence for the report
SELECT tablespace_name, status, contents FROM dba_tablespaces
 WHERE tablespace_name LIKE 'TS\_SIGDAE%' ESCAPE '\';
SELECT username, default_tablespace, account_status FROM dba_users
 WHERE username = 'SIGDAE';
