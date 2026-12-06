-- 08_load_geography_personnel.sql
-- Run as SIGDAE. Geography as a 20 x 20 grid over Lima (WGS 84) and 13 000 officers.
-- Ids are explicit and follow fixed formulas used by the next scripts:
--   sector n (1..400): station = MOD(n-1, 109) + 1, grid cell = column MOD(n-1, 20), row TRUNC((n-1) / 20)
--   board n (1..2000): sector = TRUNC((n-1) / 5) + 1
--   officer n (1..13000): station = MOD(n-1, 109) + 1; officers 1..109 are the COMMANDER of station n
SET ECHO ON
EXEC DBMS_RANDOM.SEED(2026);

INSERT INTO zone (id, name)
SELECT LEVEL, CASE LEVEL WHEN 1 THEN 'NORTH' WHEN 2 THEN 'CENTER' WHEN 3 THEN 'EAST' ELSE 'SOUTH' END
  FROM dual CONNECT BY LEVEL <= 4;

INSERT INTO police_division (id, zone_id, name, headquarters)
SELECT LEVEL, MOD(LEVEL - 1, 4) + 1, 'DIVPOL ' || LPAD(LEVEL, 2, '0'),
       'HEADQUARTERS DIVPOL ' || LPAD(LEVEL, 2, '0')
  FROM dual CONNECT BY LEVEL <= 11;

INSERT INTO police_station (id, police_division_id, name, address, phone)
SELECT LEVEL, MOD(LEVEL - 1, 11) + 1, 'POLICE STATION ' || LPAD(LEVEL, 3, '0'),
       'Av. Principal ' || (100 + LEVEL * 7),
       '01-4' || LPAD(TRUNC(DBMS_RANDOM.VALUE(0, 999999)), 6, '0')
  FROM dual CONNECT BY LEVEL <= 109;

INSERT INTO sector (id, police_station_id, name, description, boundary)
SELECT g.n + 1, MOD(g.n, 109) + 1, 'SECTOR ' || LPAD(g.n + 1, 3, '0'),
       'Grid cell ' || MOD(g.n, 20) || ',' || TRUNC(g.n / 20),
       SDO_GEOMETRY(2003, 4326, NULL, SDO_ELEM_INFO_ARRAY(1, 1003, 3),
         SDO_ORDINATE_ARRAY(
           -77.20 + MOD(g.n, 20) * 0.015,
           -12.20 + TRUNC(g.n / 20) * 0.0175,
           -77.20 + (MOD(g.n, 20) + 1) * 0.015,
           -12.20 + (TRUNC(g.n / 20) + 1) * 0.0175))
  FROM (SELECT LEVEL - 1 AS n FROM dual CONNECT BY LEVEL <= 400) g;

INSERT INTO neighborhood_board (id, sector_id, name, president, phone, registered_on)
SELECT LEVEL, TRUNC((LEVEL - 1) / 5) + 1, 'BOARD ' || LPAD(LEVEL, 4, '0'),
       REGEXP_SUBSTR('Luis,Carlos,Jorge,Marco,Pedro,Rosa,Maria,Ana,Elena,Julia', '[^,]+', 1, MOD(LEVEL, 10) + 1)
         || ' ' ||
       REGEXP_SUBSTR('Quispe,Flores,Rojas,Mamani,Torres,Garcia,Ramos,Vargas,Castro,Mendoza', '[^,]+', 1, MOD(LEVEL * 7, 10) + 1),
       CASE WHEN MOD(LEVEL, 9) = 0 THEN NULL
            ELSE '9' || LPAD(TRUNC(DBMS_RANDOM.VALUE(0, 99999999)), 8, '0') END,
       DATE '2018-01-01' + MOD(LEVEL * 37, 2000)
  FROM dual CONNECT BY LEVEL <= 2000;

INSERT INTO communication_channel (id, neighborhood_board_id, channel_type, contact)
SELECT LEVEL, TRUNC((LEVEL - 1) / 2) + 1,
       CASE WHEN MOD(LEVEL, 2) = 0 THEN 'PHONE' ELSE 'MESSAGING' END,
       '9' || LPAD(TRUNC(DBMS_RANDOM.VALUE(0, 99999999)), 8, '0')
  FROM dual CONNECT BY LEVEL <= 4000;

-- 13 000 officers: 109 commanders, 541 lieutenants/captains and 12 350 subofficers.
-- Officers 110..3108 are the investigation pool; officers 12000 and above never receive cases in the load.
INSERT INTO officer (id, police_station_id, police_rank_id, specialty_id, supervisor_id,
                     cip, first_name, last_name, status)
SELECT LEVEL, MOD(LEVEL - 1, 109) + 1,
       CASE WHEN LEVEL <= 109 THEN 4 WHEN LEVEL <= 650 THEN 2 + MOD(LEVEL, 2) ELSE 1 END,
       CASE WHEN LEVEL <= 109 THEN 7 WHEN LEVEL BETWEEN 110 AND 3109 THEN 1 ELSE MOD(LEVEL, 7) + 2 END,
       CASE WHEN LEVEL <= 109 THEN NULL ELSE MOD(LEVEL - 1, 109) + 1 END,
       LPAD(LEVEL, 8, '0'),
       REGEXP_SUBSTR('Luis,Carlos,Jorge,Marco,Pedro,Juan,Miguel,Diego,Victor,Hugo,Rosa,Maria,Ana,Elena,Julia,Carmen,Lucia,Sofia,Paola,Karen',
                     '[^,]+', 1, MOD(LEVEL, 20) + 1),
       REGEXP_SUBSTR('Quispe,Flores,Rojas,Mamani,Torres,Garcia,Ramos,Vargas,Castro,Mendoza,Huaman,Chavez,Salazar,Paredes,Diaz,Silva,Cruz,Leon,Soto,Rios',
                     '[^,]+', 1, MOD(LEVEL * 7, 20) + 1),
       CASE WHEN LEVEL > 3109 AND MOD(LEVEL, 33) = 0 THEN 'INACTIVE' ELSE 'ACTIVE' END
  FROM dual CONNECT BY LEVEL <= 13000;

COMMIT;
