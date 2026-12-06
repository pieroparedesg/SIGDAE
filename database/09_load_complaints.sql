-- 09_load_complaints.sql
-- Run as SIGDAE. 31 700 complaints over three years (2023-11-01 to 2026-10-31) with alerts and evidence.
-- Complaint n: sector = MOD(n * 13, 400) + 1 (uniform), station = that sector's station,
-- final state class = MOD(n, 10) (see script 10), point inside the grid cell of its sector (RN06).
SET ECHO ON
EXEC DBMS_RANDOM.SEED(2027);

INSERT INTO complainant (id, first_name, last_name, national_id, phone)
SELECT LEVEL,
       REGEXP_SUBSTR('Luis,Carlos,Jorge,Marco,Pedro,Juan,Miguel,Diego,Victor,Hugo,Rosa,Maria,Ana,Elena,Julia,Carmen,Lucia,Sofia,Paola,Karen',
                     '[^,]+', 1, MOD(LEVEL * 3, 20) + 1),
       REGEXP_SUBSTR('Quispe,Flores,Rojas,Mamani,Torres,Garcia,Ramos,Vargas,Castro,Mendoza,Huaman,Chavez,Salazar,Paredes,Diaz,Silva,Cruz,Leon,Soto,Rios',
                     '[^,]+', 1, MOD(LEVEL * 11, 20) + 1),
       TO_CHAR(20000000 + LEVEL * 3),
       '9' || LPAD(TRUNC(DBMS_RANDOM.VALUE(0, 99999999)), 8, '0')
  FROM dual CONNECT BY LEVEL <= 25000;

INSERT INTO affected_establishment (id, name, establishment_type, address)
SELECT LEVEL, 'ESTABLISHMENT ' || LPAD(LEVEL, 5, '0'),
       CASE MOD(LEVEL, 5) WHEN 0 THEN 'BUS_STOP' WHEN 1 THEN 'OTHER' ELSE 'SHOP' END,
       'Jr. Comercio ' || (100 + MOD(LEVEL * 13, 900))
  FROM dual CONNECT BY LEVEL <= 12000;

INSERT INTO extortionist (id, alias, description)
SELECT LEVEL, 'ALIAS_' || LPAD(LEVEL, 4, '0'),
       CASE WHEN MOD(LEVEL, 2) = 0 THEN NULL ELSE 'Known member of a local group, profile ' || LEVEL END
  FROM dual CONNECT BY LEVEL <= 6000;

INSERT INTO complaint (id, sector_id, police_station_id, extortion_modality_id, complainant_id,
                       officer_id, complaint_status_id, currency_id, affected_establishment_id,
                       registered_at, occurred_at, description, incident_address, identity_protected,
                       latitude, longitude, demanded_amount, payment_frequency, location)
SELECT v.n, v.sector_id, MOD(v.sector_id - 1, 109) + 1,
       CASE WHEN v.m < 4 THEN 1 WHEN v.m < 6 THEN 2 WHEN v.m = 6 THEN 3 WHEN v.m < 9 THEN 4 ELSE 5 END,
       CASE WHEN MOD(v.n, 5) = 0 THEN NULL ELSE MOD(v.n * 7, 25000) + 1 END,
       (MOD(v.sector_id - 1, 109) + 1) + 109 * MOD(v.n, 118),
       CASE v.m WHEN 0 THEN 1 WHEN 1 THEN 2 WHEN 2 THEN 3 WHEN 3 THEN 3 WHEN 4 THEN 4
                WHEN 5 THEN 5 WHEN 6 THEN 6 WHEN 7 THEN 6 ELSE 7 END,
       CASE WHEN MOD(v.n, 5) < 3 THEN (CASE WHEN MOD(v.n, 20) < 14 THEN 1 WHEN MOD(v.n, 20) < 19 THEN 2 ELSE 3 END) END,
       CASE WHEN MOD(v.n, 5) IN (1, 2) THEN MOD(v.n * 11, 12000) + 1 END,
       v.registered_at,
       v.registered_at - NUMTODSINTERVAL(v.hours_before, 'HOUR'),
       'Extortion demand reported by the victim, case ' || v.n,
       'Av. Example ' || (100 + MOD(v.n, 900)) || ', block ' || MOD(v.n, 30),
       CASE WHEN MOD(v.n, 5) <> 0 AND MOD(v.n, 7) = 0 THEN 'Y' ELSE 'N' END,
       v.lat, v.lon,
       CASE WHEN MOD(v.n, 5) < 3 THEN ROUND(100 + v.amount_factor * 19900, 2) END,
       CASE WHEN MOD(v.n, 5) < 3 THEN CASE MOD(v.n, 4) WHEN 0 THEN 'WEEKLY' WHEN 1 THEN 'MONTHLY'
                                                        WHEN 2 THEN 'DAILY' ELSE 'ONE_TIME' END END,
       SDO_GEOMETRY(2001, 4326, SDO_POINT_TYPE(v.lon, v.lat, NULL), NULL, NULL)
  FROM (SELECT b.n, b.m, b.sector_id, b.registered_at, b.hours_before, b.amount_factor,
               ROUND(-12.20 + TRUNC((b.sector_id - 1) / 20) * 0.0175 + 0.0175 * b.fy, 6) AS lat,
               ROUND(-77.20 + MOD(b.sector_id - 1, 20) * 0.015 + 0.015 * b.fx, 6) AS lon,
               ROWNUM AS rn
          FROM (SELECT n, MOD(n, 10) AS m, MOD(n * 13, 400) + 1 AS sector_id,
                       TIMESTAMP '2023-11-01 00:00:00' + NUMTODSINTERVAL(n * 2984.2, 'SECOND') AS registered_at,
                       DBMS_RANDOM.VALUE(0.5, 48) AS hours_before,
                       DBMS_RANDOM.VALUE(0, 1) AS amount_factor,
                       DBMS_RANDOM.VALUE(0.05, 0.95) AS fx,
                       DBMS_RANDOM.VALUE(0.05, 0.95) AS fy,
                       ROWNUM AS r0
                  FROM (SELECT LEVEL AS n FROM dual CONNECT BY LEVEL <= 31700)) b) v;

-- Each complaint mentions one extortionist, and one in four mentions a second one.
INSERT INTO complaint_extortionist (complaint_id, extortionist_id)
SELECT c.id, MOD(c.id * 17, 6000) + 1 FROM complaint c
UNION ALL
SELECT c.id, MOD(c.id * 17 + 1, 6000) + 1 FROM complaint c WHERE MOD(c.id, 4) = 0;

-- Five alerts per complaint, sent by the neighborhood boards of the same sector.
INSERT INTO alert (id, complaint_id, neighborhood_board_id, created_at, message)
SELECT (c.id - 1) * 5 + k.n, c.id, (c.sector_id - 1) * 5 + k.n,
       c.registered_at + NUMTODSINTERVAL(DBMS_RANDOM.VALUE(0, 72), 'HOUR'),
       'Suspicious call reported near ' || c.incident_address
  FROM complaint c
 CROSS JOIN (SELECT LEVEL AS n FROM dual CONNECT BY LEVEL <= 5) k;

-- Two digital evidence files per complaint (linked to interventions in script 10).
INSERT INTO evidence (id, complaint_id, officer_id, intervention_id, evidence_type, uploaded_at, file_path)
SELECT (c.id - 1) * 2 + k.n, c.id, c.officer_id, NULL,
       CASE MOD((c.id - 1) * 2 + k.n, 4) WHEN 0 THEN 'PHOTO' WHEN 1 THEN 'VIDEO'
                                         WHEN 2 THEN 'AUDIO' ELSE 'DOCUMENT' END,
       c.registered_at + NUMTODSINTERVAL(1 + DBMS_RANDOM.VALUE(0, 12), 'HOUR'),
       '/evidence/' || c.id || '/file_' || k.n || '.dat'
  FROM complaint c
 CROSS JOIN (SELECT LEVEL AS n FROM dual CONNECT BY LEVEL <= 2) k;

COMMIT;
