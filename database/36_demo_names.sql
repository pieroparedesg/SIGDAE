-- 36_demo_names.sql
-- Run as SIGDAE, connected to FREEPDB1. DATA script: it creates no objects and drops nothing.
-- Idempotent: every statement sets fixed values (or inserts only what is missing), so it can be run again.
-- Purpose: make the demo accounts, units and visible texts match the approved prototype, and put in Spanish the
-- texts that were loaded in English. All names are simulated; none belongs to a real person.
--
--  1. Ranks and specialties that the prototype uses and the base lacked (inserts only).
--  2. Zones, divisions, police stations, sectors and neighborhood boards: Spanish names.
--     Station 1 is «Comisaria Alfonso Ugarte» and stations 2 to 4 are Monserrate, Brena and Condevilla.
--  3. The demo officers (same ids, same CIP, same cases and history; only name, rank and specialty change):
--       officer    1 commander of station 1   -> Raul Herrera Soto   (account comisario01)
--       officer  655 station desk             -> Carla Mendoza Rios   (account mesa01)
--       officer 1200 detective                -> Luis Quispe Huaman   (account detective01)
--       officer  110 detective                -> Marco Rios Paz
--       officer  219 detective                -> Rosa Diaz Leon
--       officer  328 detective                -> Jose Campos Vega
--       officer 6105 field officer, inactive  -> Pedro Salas Ruiz
--     All of them belong to station 1 (option A: every detective in Comisaria Alfonso Ugarte).
--     The accounts analista01 (Cap. Ana Torres Salas) and admin01 (Tec. Jorge Ramos Vidal) have no officer row.
--  4. The test complaints of the demonstration (31802 to 31805 and 31902): realistic Spanish address and
--     description; the test complainants (national id starting with 99) get realistic names. 31804 also loses the
--     damaged character of its description. Nothing is deleted.
-- Not done here on purpose: descriptions and addresses of the other 31 700 complaints and the catalog values are
-- translated on screen by the application (no mass UPDATE). The base names of COMMANDER, INVESTIGATION and the
-- seven statuses stay as they are (triggers protect them).
-- Accents are written with UNISTR so the script does not depend on the console character set.
SET ECHO ON

-- ============================================================================
-- 1. Ranks and specialties (inserts only when missing)
-- ============================================================================
INSERT INTO police_rank (name)
SELECT 'SUBOFFICER_1' FROM dual WHERE NOT EXISTS (SELECT 1 FROM police_rank WHERE name = 'SUBOFFICER_1');
INSERT INTO police_rank (name)
SELECT 'SUBOFFICER_2' FROM dual WHERE NOT EXISTS (SELECT 1 FROM police_rank WHERE name = 'SUBOFFICER_2');
INSERT INTO police_rank (name)
SELECT 'SERGEANT' FROM dual WHERE NOT EXISTS (SELECT 1 FROM police_rank WHERE name = 'SERGEANT');

INSERT INTO specialty (name)
SELECT 'STATION_DESK' FROM dual WHERE NOT EXISTS (SELECT 1 FROM specialty WHERE name = 'STATION_DESK');
INSERT INTO specialty (name)
SELECT 'STATION_COMMAND' FROM dual WHERE NOT EXISTS (SELECT 1 FROM specialty WHERE name = 'STATION_COMMAND');

-- ============================================================================
-- 2. Geography in Spanish
-- ============================================================================
UPDATE zone SET name = CASE name WHEN 'NORTH' THEN 'Norte' WHEN 'CENTER' THEN 'Centro'
                                 WHEN 'EAST' THEN 'Este' WHEN 'SOUTH' THEN 'Sur' END
 WHERE name IN ('NORTH', 'CENTER', 'EAST', 'SOUTH');

UPDATE police_division
   SET name = UNISTR('Divisi\00F3n Policial ') || SUBSTR(name, 8)
 WHERE name LIKE 'DIVPOL %';
UPDATE police_division
   SET headquarters = UNISTR('Sede de la Divisi\00F3n Policial ') || SUBSTR(headquarters, 21)
 WHERE headquarters LIKE 'HEADQUARTERS DIVPOL %';

UPDATE police_station
   SET name = UNISTR('Comisar\00EDa ') || SUBSTR(name, 16)
 WHERE name LIKE 'POLICE STATION %';
UPDATE police_station
   SET name = CASE id
                WHEN 1 THEN UNISTR('Comisar\00EDa Alfonso Ugarte')
                WHEN 2 THEN UNISTR('Comisar\00EDa Monserrate')
                WHEN 3 THEN UNISTR('Comisar\00EDa Bre\00F1a')
                WHEN 4 THEN UNISTR('Comisar\00EDa Condevilla')
              END
 WHERE id IN (1, 2, 3, 4);

UPDATE sector SET name = 'Sector ' || SUBSTR(name, 8) WHERE name LIKE 'SECTOR %';
UPDATE sector SET description = UNISTR('Cuadr\00EDcula ') || SUBSTR(description, 11) WHERE description LIKE 'Grid cell %';
UPDATE neighborhood_board SET name = 'Junta vecinal ' || SUBSTR(name, 7) WHERE name LIKE 'BOARD %';

-- ============================================================================
-- 3. Demo officers (all of station 1)
-- ============================================================================
UPDATE officer
   SET first_name = UNISTR('Ra\00FAl'), last_name = 'Herrera Soto',
       specialty_id = (SELECT id FROM specialty WHERE name = 'STATION_COMMAND')
 WHERE id = 1 AND police_station_id = 1;

UPDATE officer
   SET first_name = 'Carla', last_name = UNISTR('Mendoza R\00EDos'),
       police_rank_id = (SELECT id FROM police_rank WHERE name = 'SUBOFFICER'),
       specialty_id = (SELECT id FROM specialty WHERE name = 'STATION_DESK')
 WHERE id = 655 AND police_station_id = 1;

UPDATE officer
   SET first_name = 'Luis', last_name = UNISTR('Quispe Huam\00E1n'),
       police_rank_id = (SELECT id FROM police_rank WHERE name = 'SUBOFFICER_1')
 WHERE id = 1200 AND police_station_id = 1;

UPDATE officer
   SET first_name = 'Marco', last_name = UNISTR('R\00EDos Paz'),
       police_rank_id = (SELECT id FROM police_rank WHERE name = 'SERGEANT')
 WHERE id = 110 AND police_station_id = 1;

UPDATE officer
   SET first_name = 'Rosa', last_name = UNISTR('D\00EDaz Le\00F3n'),
       police_rank_id = (SELECT id FROM police_rank WHERE name = 'SUBOFFICER')
 WHERE id = 219 AND police_station_id = 1;

UPDATE officer
   SET first_name = UNISTR('Jos\00E9'), last_name = 'Campos Vega',
       police_rank_id = (SELECT id FROM police_rank WHERE name = 'SUBOFFICER_2')
 WHERE id = 328 AND police_station_id = 1;

UPDATE officer
   SET first_name = 'Pedro', last_name = 'Salas Ruiz',
       police_rank_id = (SELECT id FROM police_rank WHERE name = 'SUBOFFICER_2'),
       specialty_id = (SELECT id FROM specialty WHERE name = 'PATROL'),
       status = 'INACTIVE'
 WHERE id = 6105 AND police_station_id = 1;

-- ============================================================================
-- 4. Test complaints of the demonstration: realistic data (nothing is deleted)
-- ============================================================================
UPDATE complaint
   SET incident_address = 'Jr. Ayacucho 340, Cercado de Lima',
       description = UNISTR('El encargado de una bodega denuncia que un grupo le exige un pago semanal a cambio de "protecci\00F3n" y amenaza con da\00F1ar el local.')
 WHERE id = 31802;
UPDATE complaint
   SET incident_address = UNISTR('Av. Brasil 1250, Bre\00F1a'),
       description = UNISTR('Una persona que no se identific\00F3 llam\00F3 al local y exigi\00F3 un dep\00F3sito bajo amenaza de da\00F1ar el negocio.')
 WHERE id = 31803;
UPDATE complaint
   SET incident_address = UNISTR('Av. Per\00FA 2310, San Mart\00EDn de Porres'),
       description = 'Un grupo cobra a los conductores de la ruta 45 un pago diario por usar el paradero y amenaza a quienes se niegan.'
 WHERE id = 31804;
UPDATE complaint
   SET incident_address = 'Av. Alfonso Ugarte 1180, Cercado de Lima',
       description = UNISTR('El due\00F1o de una ferreter\00EDa denuncia cobros mensuales bajo amenaza, con sujetos que vigilan el local.')
 WHERE id = 31805;
UPDATE complaint
   SET incident_address = 'Jr. Huallaga 640, Cercado de Lima',
       description = UNISTR('La administradora de un restaurante denuncia llamadas y mensajes que exigen un pago mensual para no da\00F1ar el negocio.')
 WHERE id = 31902;

-- Only complainants created by the tests (national id 99xxxxxx); seeded complainants are never renamed.
UPDATE complainant
   SET first_name = 'Julio', last_name = 'Paredes Quispe'
 WHERE national_id LIKE '99%'
   AND id = (SELECT complainant_id FROM complaint WHERE id = 31804);
UPDATE complainant
   SET first_name = 'Marta', last_name = UNISTR('Villanueva C\00E1rdenas')
 WHERE national_id LIKE '99%'
   AND id = (SELECT complainant_id FROM complaint WHERE id = 31802);
UPDATE complainant
   SET first_name = 'Teresa', last_name = UNISTR('Huam\00E1n R\00EDos')
 WHERE national_id LIKE '99%'
   AND id = (SELECT complainant_id FROM complaint WHERE id = 31902);

COMMIT;

-- ============================================================================
-- Verification (read-only). Expected: 7 officers with the new names and station 1; stations 1 to 4 named;
-- no name left in English in zone, police_division, police_station, sector or neighborhood_board; 5 test complaints.
-- ============================================================================
SELECT o.id, o.cip, o.first_name || ' ' || o.last_name AS officer, r.name AS rank, sp.name AS specialty,
       o.status, ps.name AS station
  FROM officer o
  JOIN police_rank r ON r.id = o.police_rank_id
  JOIN specialty sp ON sp.id = o.specialty_id
  JOIN police_station ps ON ps.id = o.police_station_id
 WHERE o.id IN (1, 110, 219, 328, 655, 1200, 6105)
 ORDER BY o.id;

SELECT id, name FROM police_station WHERE id <= 5 ORDER BY id;

SELECT 'zone' AS tabla, COUNT(*) AS en_ingles FROM zone WHERE name IN ('NORTH', 'CENTER', 'EAST', 'SOUTH')
UNION ALL SELECT 'police_division', COUNT(*) FROM police_division WHERE name LIKE 'DIVPOL %' OR headquarters LIKE 'HEADQUARTERS%'
UNION ALL SELECT 'police_station', COUNT(*) FROM police_station WHERE name LIKE 'POLICE STATION %'
UNION ALL SELECT 'sector', COUNT(*) FROM sector WHERE name LIKE 'SECTOR %' OR description LIKE 'Grid cell %'
UNION ALL SELECT 'neighborhood_board', COUNT(*) FROM neighborhood_board WHERE name LIKE 'BOARD %';

SELECT id, incident_address, SUBSTR(description, 1, 70) AS description
  FROM complaint WHERE id IN (31802, 31803, 31804, 31805, 31902) ORDER BY id;
