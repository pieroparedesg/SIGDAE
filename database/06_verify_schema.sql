-- 06_verify_schema.sql
-- Run as SIGDAE. Expected: 26 tables, 23 sequences, 26 PK, 37 FK, 9 UNIQUE, 14 CHECK, 72 indexes.
SET ECHO ON
SELECT 'TABLES' AS item, COUNT(*) AS total FROM user_tables
 WHERE table_name NOT LIKE 'MDRT%'
UNION ALL
SELECT 'SEQUENCES', COUNT(*) FROM user_sequences
 WHERE sequence_name LIKE 'SEQ\_%' ESCAPE '\'
UNION ALL
SELECT 'PRIMARY KEYS', COUNT(*) FROM user_constraints
 WHERE constraint_type = 'P' AND table_name NOT LIKE 'MDRT%'
UNION ALL
SELECT 'FOREIGN KEYS', COUNT(*) FROM user_constraints
 WHERE constraint_type = 'R'
UNION ALL
SELECT 'UNIQUE', COUNT(*) FROM user_constraints
 WHERE constraint_type = 'U'
UNION ALL
SELECT 'CHECK', COUNT(*) FROM user_constraints
 WHERE constraint_type = 'C' AND constraint_name LIKE 'CK\_%' ESCAPE '\'
UNION ALL
SELECT 'INDEXES', COUNT(*) FROM user_indexes
 WHERE table_name NOT LIKE 'MDRT%';

-- Invalid objects (the list must be empty)
SELECT object_name, object_type FROM user_objects WHERE status = 'INVALID';
