-- 47_unique_officer_names.sql (version liviana)
-- Run as SIGDAE, connected to FREEPDB1. DATA script: it creates no objects and drops nothing.
-- Purpose: no two officers of the same police station share first and last name.
-- TEST BY DEFAULT: with c_apply = FALSE it updates, verifies and ROLLS BACK. Set c_apply := TRUE to commit.
-- Never touches CIP, rank, station, specialty, supervisor, status or cases (only first_name, last_name),
-- the demonstration officers 1, 110, 219, 328, 655, 1200, 6105, nor names typed by hand.
-- Idempotent: a second run finds nothing to rename.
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

  TYPE t_txt IS TABLE OF VARCHAR2(60) INDEX BY PLS_INTEGER;
  TYPE t_num IS TABLE OF NUMBER INDEX BY PLS_INTEGER;
  TYPE t_set IS TABLE OF PLS_INTEGER INDEX BY VARCHAR2(200);

  pool_f t_txt;
  pool_l t_txt;
  used   t_set;
  v_seen t_set;
  tgt    t_num;
  upd_id t_num;
  upd_f  t_txt;
  upd_l  t_txt;
  tgt_n  PLS_INTEGER;
  v_off  PLS_INTEGER;
  v_k    PLS_INTEGER;
  v_i    PLS_INTEGER;
  v_j    PLS_INTEGER;
  v_key  VARCHAR2(200);

  v_total_before PLS_INTEGER;
  v_total_after  PLS_INTEGER;
  v_cip_before   NUMBER;
  v_cip_after    NUMBER;
  v_demo_before  VARCHAR2(2000);
  v_demo_after   VARCHAR2(2000);
  v_groups       PLS_INTEGER;
  v_renamed      PLS_INTEGER := 0;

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

  -- 1 600 combinations, same formula as before
  FOR k IN 0 .. 1599 LOOP
    pool_f(k) := REGEXP_SUBSTR(c_new_first, '[^,]+', 1, MOD(k, 40) + 1);
    pool_l(k) := REGEXP_SUBSTR(c_new_last,  '[^,]+', 1, MOD(TRUNC(k / 40) + MOD(k, 40), 40) + 1);
  END LOOP;

  -- each station is processed once, in memory
  FOR s IN (SELECT id FROM police_station ORDER BY id) LOOP
    used.DELETE;
    v_seen.DELETE;
    tgt.DELETE;
    tgt_n := 0;

    -- hand typed and demonstration names (seeded = 0) come first, so they are the ones that stay
    FOR o IN (SELECT id, UPPER(first_name) AS f, UPPER(last_name) AS l,
                     CASE WHEN id NOT IN (1, 110, 219, 328, 655, 1200, 6105)
                           AND first_name = REGEXP_SUBSTR(c_old_first, '[^,]+', 1, MOD(id, 20) + 1)
                           AND last_name  = REGEXP_SUBSTR(c_old_last,  '[^,]+', 1, MOD(id * 7, 20) + 1)
                          THEN 1 ELSE 0 END AS seeded
                FROM officer
               WHERE police_station_id = s.id
               ORDER BY seeded, id) LOOP
      v_key := o.f || '|' || o.l;
      used(v_key) := 1;
      IF v_seen.EXISTS(v_key) THEN
        IF o.seeded = 1 THEN
          tgt_n := tgt_n + 1;
          tgt(tgt_n) := o.id;
        END IF;
      ELSE
        v_seen(v_key) := 1;
      END IF;
    END LOOP;

    IF tgt_n > 0 THEN
      v_off := MOD((s.id - 1) * 101, 1600);   -- each station starts at a different point of the list
      v_j := 0;
      v_i := 0;
      WHILE v_i < tgt_n AND v_j < 1600 LOOP
        v_k := MOD(v_off + v_j, 1600);
        v_key := UPPER(pool_f(v_k)) || '|' || UPPER(pool_l(v_k));
        IF NOT used.EXISTS(v_key) THEN
          v_i := v_i + 1;
          v_renamed := v_renamed + 1;
          upd_id(v_renamed) := tgt(v_i);
          upd_f(v_renamed)  := pool_f(v_k);
          upd_l(v_renamed)  := pool_l(v_k);
        END IF;
        v_j := v_j + 1;
      END LOOP;
    END IF;
  END LOOP;

  IF v_renamed > 0 THEN
    FORALL i IN 1 .. v_renamed
      UPDATE officer SET first_name = upd_f(i), last_name = upd_l(i) WHERE id = upd_id(i);
  END IF;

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