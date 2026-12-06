-- 23_security_grants.sql
-- Run as sigdae (owner of the objects).
-- Least privilege: roles only execute packages and read views, never touch tables.

-- Duty officer
GRANT EXECUTE ON pkg_complaint_workflow TO role_station_desk;
GRANT EXECUTE ON pkg_complaint_mgmt     TO role_station_desk;
GRANT EXECUTE ON pkg_crime_map          TO role_station_desk;
GRANT SELECT  ON v_complaint_summary    TO role_station_desk;
GRANT SELECT  ON v_complaint_timeline   TO role_station_desk;

-- Investigators
GRANT EXECUTE ON pkg_complaint_workflow TO role_investigator;
GRANT EXECUTE ON pkg_intervention_proc  TO role_investigator;
GRANT EXECUTE ON pkg_crime_map          TO role_investigator;
GRANT SELECT  ON v_complaint_summary    TO role_investigator;
GRANT SELECT  ON v_complaint_timeline   TO role_investigator;
GRANT SELECT  ON v_detective_workload   TO role_investigator;

-- Analysts (read only)
GRANT EXECUTE ON pkg_crime_map          TO role_analyst;
GRANT SELECT  ON v_crime_map_sector     TO role_analyst;
GRANT SELECT  ON v_detective_workload   TO role_analyst;
GRANT SELECT  ON v_complaint_summary    TO role_analyst;

-- Data administrators
GRANT EXECUTE ON pkg_catalog_mgmt       TO role_data_admin;
GRANT EXECUTE ON pkg_geography_mgmt     TO role_data_admin;
GRANT EXECUTE ON pkg_personnel_mgmt     TO role_data_admin;
