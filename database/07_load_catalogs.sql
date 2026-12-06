-- 07_load_catalogs.sql
-- Run as SIGDAE. Catalog data with explicit ids (the sequences are realigned at the end of script 10).
SET ECHO ON

INSERT INTO currency (id, code, symbol) VALUES (1, 'PEN', 'S/');
INSERT INTO currency (id, code, symbol) VALUES (2, 'USD', '$');
INSERT INTO currency (id, code, symbol) VALUES (3, 'EUR', UNISTR('\20AC'));

INSERT INTO extortion_modality (id, name) VALUES (1, 'BUSINESS_PROTECTION_FEE');
INSERT INTO extortion_modality (id, name) VALUES (2, 'PHONE_EXTORTION');
INSERT INTO extortion_modality (id, name) VALUES (3, 'BUS_STOP_COLLECTION');
INSERT INTO extortion_modality (id, name) VALUES (4, 'LOAN_SHARK_COLLECTION');
INSERT INTO extortion_modality (id, name) VALUES (5, 'PROPERTY_DAMAGE_ATTACK');

INSERT INTO complaint_status (id, name) VALUES (1, 'REGISTERED');
INSERT INTO complaint_status (id, name) VALUES (2, 'VALIDATED_BY_STATION');
INSERT INTO complaint_status (id, name) VALUES (3, 'UNDER_INVESTIGATION');
INSERT INTO complaint_status (id, name) VALUES (4, 'INTERVENTION_SCHEDULED');
INSERT INTO complaint_status (id, name) VALUES (5, 'REFERRED_TO_PROSECUTOR');
INSERT INTO complaint_status (id, name) VALUES (6, 'RESOLVED');
INSERT INTO complaint_status (id, name) VALUES (7, 'ARCHIVED');

INSERT INTO police_rank (id, name) VALUES (1, 'SUBOFFICER');
INSERT INTO police_rank (id, name) VALUES (2, 'LIEUTENANT');
INSERT INTO police_rank (id, name) VALUES (3, 'CAPTAIN');
INSERT INTO police_rank (id, name) VALUES (4, 'COMMANDER');

INSERT INTO specialty (id, name) VALUES (1, 'INVESTIGATION');
INSERT INTO specialty (id, name) VALUES (2, 'PATROL');
INSERT INTO specialty (id, name) VALUES (3, 'INTELLIGENCE');
INSERT INTO specialty (id, name) VALUES (4, 'TRAFFIC');
INSERT INTO specialty (id, name) VALUES (5, 'COMMUNITY_POLICING');
INSERT INTO specialty (id, name) VALUES (6, 'FORENSICS');
INSERT INTO specialty (id, name) VALUES (7, 'ADMINISTRATION');
INSERT INTO specialty (id, name) VALUES (8, 'ANTI_EXTORTION');

INSERT INTO prosecutor_office (id, name)
SELECT LEVEL, 'PROSECUTOR_OFFICE_' || LPAD(LEVEL, 2, '0')
  FROM dual CONNECT BY LEVEL <= 10;

COMMIT;
