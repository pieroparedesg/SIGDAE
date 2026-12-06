-- 11_verify_load.sql
-- Run as SIGDAE. Volumes and consistency checks. Queries 1 to 4 of the second block must return 0.
SET ECHO ON
SELECT 'complaint' AS table_name, COUNT(*) AS total FROM complaint
UNION ALL SELECT 'alert', COUNT(*) FROM alert
UNION ALL SELECT 'status_history', COUNT(*) FROM status_history
UNION ALL SELECT 'evidence', COUNT(*) FROM evidence
UNION ALL SELECT 'intervention', COUNT(*) FROM intervention;

-- 1. Complaints whose status differs from the last history entry
SELECT COUNT(*) AS status_mismatch FROM complaint c
 WHERE c.complaint_status_id <>
       (SELECT h.complaint_status_id FROM status_history h
         WHERE h.complaint_id = c.id
           AND h.id = (SELECT MAX(h2.id) FROM status_history h2
                        WHERE h2.complaint_id = c.id));

-- 2. Principal detectives above the active case limit
SELECT COUNT(*) AS officers_over_limit FROM (
  SELECT a.officer_id
    FROM assignment a
    JOIN complaint c ON c.id = a.complaint_id
    JOIN complaint_status s ON s.id = c.complaint_status_id
   WHERE a.assignment_role = 'PRIMARY'
     AND s.name NOT IN ('RESOLVED', 'ARCHIVED')
   GROUP BY a.officer_id
  HAVING COUNT(*) > 10);

-- 3. Invalid sector geometries
SELECT COUNT(*) AS invalid_geometries FROM sector s
 WHERE SDO_GEOM.VALIDATE_GEOMETRY_WITH_CONTEXT(s.boundary, 0.005) <> 'TRUE';

-- 4. Complaints located outside their sector
SELECT COUNT(*) AS outside_sector FROM complaint c
  JOIN sector s ON s.id = c.sector_id
 WHERE SDO_GEOM.RELATE(s.boundary, 'ANYINTERACT', c.location, 0.005) <> 'TRUE';

-- 5. Real size of the schema by tablespace
SELECT tablespace_name, ROUND(SUM(bytes) / 1048576, 1) AS size_mb
  FROM user_segments GROUP BY tablespace_name;
