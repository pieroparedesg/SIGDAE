-- 30_inbox_index.sql
-- Run as SIGDAE, connected to FREEPDB1, after script 29.
-- Composite index for pkg_complaint_query: complaints of a station by status, newest first.
-- count_by_status can be answered from the index alone; the status filter of list_inbox
-- narrows by (station, status) and reads the rows already ordered by registered_at.
-- Requires the tablespace created in script 01.

CREATE INDEX idx_complaint_station_status
  ON complaint (police_station_id, complaint_status_id, registered_at)
  TABLESPACE ts_sigdae_idx;

-- Fresh statistics for the optimizer
BEGIN
  DBMS_STATS.GATHER_INDEX_STATS(ownname => 'SIGDAE', indname => 'IDX_COMPLAINT_STATION_STATUS');
END;
/

SELECT index_name, tablespace_name, status FROM user_indexes
 WHERE index_name = 'IDX_COMPLAINT_STATION_STATUS';
