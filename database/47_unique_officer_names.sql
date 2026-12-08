-- 47_unique_officer_names.sql
-- Run as SIGDAE, connected to FREEPDB1. DATA script: it creates no objects and drops nothing.
-- Purpose: no two officers of the same police station share first and last name.
-- Cause: script 08 builds the names from MOD(id, 20), so only 20 combinations exist.
--
-- TEST BY DEFAULT: with c_apply = FALSE the block updates, verifies and then ROLLS BACK. Nothing changes.
-- To apply: set c_apply := TRUE (one line below) and run again.
--
-- What it never touches:
--   * CIP, rank, station, specialty, supervisor, status, cases (only first_name and last_name change);
--   * the demonstration officers 1, 110, 219, 328, 655, 1200 and 6105 (script 36);
--   * any officer whose name is not exactly the one script 08 gave to that id (names typed by hand stay).
-- In each station one officer keeps every original name; the others receive a combination from a list of
-- 40 first names x 40 last names (none of them used by script 08) that nobody in the station has.
-- Idempotent: a second run finds nothing to rename.
--
-- Undo after applying: the old name is a function of the id, so
--   UPDATE officer
--      SET first_name = REGEXP_SUBSTR('<c_old_first>', '[^,]+', 1, MOD(id, 20) + 1),
--          last_name  = REGEXP_SUBSTR('<c_old_last>',  '[^,]+', 1, MOD(id * 7, 20) + 1)
--    WHERE first_name IN (<new first names>) AND last_name IN (<new last names>);
-- (or import the .dmp taken before applying).
SET SERVEROUTPUT ON SIZE UNLIMITED
SET DEFINE OFF
SET ECHO ON

DECLARE
  c_apply     CONSTANT BOOLEAN := FALSE;   -- <== TRUE to commit

  c_old_first CONSTANT VARCHAR2(400) :=
    'Luis,Carlos,Jorge,Marco,Pedro,Juan,Miguel,Diego,Victor,Hugo,Rosa,Maria,Ana,Elena,Julia,Carmen,Lucia,Sofia,Paola,Karen';
  c_old_last  CONSTANT VARCHAR2(400) :=
    'Quispe,Flores,Rojas,Mamani,Torres,Garcia,Ramos,Vargas,Castro,Mendoza,Huaman,Chavez,Salazar,Paredes,Diaz,Silva,Cruz,Leon,Soto,Rios';
  c_new_first CONSTANT VARCHAR2(600) :=
    'Alberto,Alejandro,Alfredo,Arturo,Bruno,Cecilia,Claudia,Daniela,Eduardo,Enrique,Ernesto,Fabiola,Fernando,Gabriela,Gisela,Gloria,Gustavo,Irene,Javier,Laura,Leonardo,Liliana,Manuel,Marcela,Mariana,Mauricio,Natalia,Orlando,Patricia,Rafael,Renato,Ricardo,Roberto,Sandra,Silvia,Susana,Teresa,Vanessa,Walter,Yolanda';
  c_new_last  CONSTANT VARCHAR2(600) :=
    'Aguilar,Alvarado,Arias,Benites,Bravo,Cabrera,Campos,Carrasco,Castillo,Delgado,Espinoza,Figueroa,Fuentes,Guerrero,Herrera,Ibarra,Lozano,Medina,Miranda,Molina,Montoya,Morales,Navarro,Ortega,Pacheco,Palacios,Ponce,Reyes,Rivera,Romero,Rosales,Salinas,Santos,Serrano,Solano,Tapia,Valencia,Velarde,Villegas,Zapata';

  v_total_before PLS_INTEGER;
  v_total_after  PLS_INTEGER;
  v_cip_before   NUMBER;
  v_cip_after    NUMBER;
  v_demo_before  VARCHAR2(2000);
  v_demo_after   VARCHAR2(2000);
  v_groups       PLS_INTEGER;
  v_renamed      PLS_INTEGER;

  FUNCTION repeated_groups RETURN PLS_INTEGER IS
    v_n PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_n
      FROM (SELECT 1 FROM officer
             GROUP BY police_station_id, UPPER(first_name), UPPER(last_name)
            HAVING COUNT(*) > 1);
    RETURN v_n;
  END repeated_groups;

  FUNCTION demo_names RETURN VARCHAR2 IS
    v_s VARCHAR2(2000);
  BEGIN
    SELECT LISTAGG(id || ':' || first_name || ' ' || last_name, ';') WITHIN GROUP (ORDER BY id) INTO v_s
      FROM officer WHERE id IN (1, 110, 219, 328, 655, 1200, 6105);
    RETURN v_s;
  END demo_names;

  PROCEDURE fail (p_text IN VARCHAR2) IS
  BEGIN
    ROLLBACK;
    RAISE_APPLICATION_ERROR(-20999, p_text || ' (rolled back, nothing changed)');
  END fail;
BEGIN
  SELECT COUNT(*), SUM(ORA_HASH(id || '|' || cip)) INTO v_total_before, v_cip_before FROM officer;
  v_demo_before := demo_names;
  DBMS_OUTPUT.PUT_LINE('Before: ' || v_total_before || ' officers, ' || repeated_groups ||
                       ' repeated names inside a station');

  MERGE INTO officer o
  USING (
    WITH marked AS (
      SELECT id, police_station_id, UPPER(first_name) AS f, UPPER(last_name) AS l,
             CASE WHEN id NOT IN (1, 110, 219, 328, 655, 1200, 6105)
                   AND first_name = REGEXP_SUBSTR(c_old_first, '[^,]+', 1, MOD(id, 20) + 1)
                   AND last_name  = REGEXP_SUBSTR(c_old_last,  '[^,]+', 1, MOD(id * 7, 20) + 1)
                  THEN 1 ELSE 0 END AS seeded
        FROM officer),
    ranked AS (   -- hand typed and demonstration names are ranked first, so they are the ones that stay
      SELECT id, police_station_id, seeded,
             ROW_NUMBER() OVER (PARTITION BY police_station_id, f, l ORDER BY seeded, id) AS pos
        FROM marked),
    targets AS (
      SELECT id, police_station_id, ROW_NUMBER() OVER (PARTITION BY police_station_id ORDER BY id) AS rn
        FROM ranked WHERE pos > 1 AND seeded = 1),
    pool AS (     -- 1 600 combinations; consecutive k change both the first and the last name
      SELECT k,
             REGEXP_SUBSTR(c_new_first, '[^,]+', 1, MOD(k, 40) + 1) AS first_name,
             REGEXP_SUBSTR(c_new_last,  '[^,]+', 1, MOD(TRUNC(k / 40) + MOD(k, 40), 40) + 1) AS last_name
        FROM (SELECT LEVEL - 1 AS k FROM dual CONNECT BY LEVEL <= 1600)),
    available AS (  -- each station starts at a different point of the list
      SELECT s.id AS station_id, p.first_name, p.last_name,
             ROW_NUMBER() OVER (PARTITION BY s.id ORDER BY MOD(p.k - MOD((s.id - 1) * 101, 1600) + 1600, 1600)) AS rn
        FROM police_station s CROSS JOIN pool p
       WHERE NOT EXISTS (SELECT 1 FROM officer x
                          WHERE x.police_station_id = s.id
                            AND UPPER(x.first_name) = UPPER(p.first_name)
                            AND UPPER(x.last_name) = UPPER(p.last_name)))
    SELECT t.id, a.first_name, a.last_name
      FROM targets t JOIN available a ON a.station_id = t.police_station_id AND a.rn = t.rn
  ) src
  ON (o.id = src.id)
  WHEN MATCHED THEN UPDATE SET o.first_name = src.first_name, o.last_name = src.last_name;
  v_renamed := SQL%ROWCOUNT;

  -- Verification
  v_groups := repeated_groups;
  SELECT COUNT(*), SUM(ORA_HASH(id || '|' || cip)) INTO v_total_after, v_cip_after FROM officer;
  v_demo_after := demo_names;
  DBMS_OUTPUT.PUT_LINE('Renamed: ' || v_renamed);
  DBMS_OUTPUT.PUT_LINE('Repeated names inside a station after: ' || v_groups);

  IF v_groups > 0 THEN
    FOR r IN (SELECT police_station_id AS st, first_name || ' ' || last_name AS n, COUNT(*) AS c
                FROM officer GROUP BY police_station_id, first_name, last_name
              HAVING COUNT(*) > 1 FETCH FIRST 20 ROWS ONLY) LOOP
      DBMS_OUTPUT.PUT_LINE('  station ' || r.st || ': ' || r.n || ' x ' || r.c);
    END LOOP;
    fail('There are still repeated names: ' || v_groups);
  END IF;
  IF v_total_after <> v_total_before OR v_cip_after <> v_cip_before THEN
    fail('The number of officers or their CIP changed');
  END IF;
  IF v_demo_after <> v_demo_before THEN
    fail('A demonstration officer changed');
  END IF;
  DBMS_OUTPUT.PUT_LINE('Verification OK: 0 repeated names, same officers, same CIP, demonstration officers intact');

  IF c_apply THEN
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('APPLIED (committed).');
  ELSE
    ROLLBACK;
    DBMS_OUTPUT.PUT_LINE('TEST ONLY: rolled back, nothing changed. Set c_apply := TRUE to apply.');
  END IF;
END;
/
