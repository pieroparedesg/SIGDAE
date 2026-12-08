-- 49_unique_names_all_staff.sql
-- Run as SIGDAE, connected to FREEPDB1. DATA script: it creates no objects and drops nothing.
-- Purpose: no two officers of the whole staff share first and last name (script 47 only did it inside a station).
-- Each officer named by script 08 or 47 gets a SECOND SURNAME: "Castro" becomes "Castro Acevedo".
--
-- Why 140 second surnames: script 08 only produced 20 first/last pairs, and after script 47 each of them is
-- still held by one officer in each of the 109 stations, so 40 surnames cannot make them unique.
--
-- TEST BY DEFAULT: with c_apply = FALSE it updates, verifies and ROLLS BACK. Set c_apply := TRUE to commit.
-- Never touches CIP, rank, station, specialty, supervisor, status or cases (only last_name is written),
-- the demonstration officers 1, 110, 219, 328, 655, 1200, 6105, nor names typed by hand (a name that is not
-- the one script 08 or script 47 gave to that officer).
-- Idempotent: a second run finds nothing to change. Run it after script 47 was applied.
--
-- HOW TO UNDO: run this same file with c_undo := TRUE (and c_apply := TRUE to commit). It removes the second
-- surname only from the officers whose name is "script 08/47 name + one surname of the list below".
-- A Data Pump export of table OFFICER before applying is the other way back.
SET SERVEROUTPUT ON SIZE UNLIMITED
SET DEFINE OFF
SET ECHO ON

DECLARE
  c_apply     CONSTANT BOOLEAN := FALSE;   -- <== TRUE to commit
  c_undo      CONSTANT BOOLEAN := FALSE;   -- <== TRUE to remove the second surname again

  c_old_first CONSTANT VARCHAR2(4000) :=
       'Luis,Carlos,Jorge,Marco,Pedro,Juan,Miguel,Diego,Victor,Hugo,Rosa,Maria,Ana,Elena,Julia,Carmen,Lucia,'
    || 'Sofia,Paola,Karen';
  c_old_last  CONSTANT VARCHAR2(4000) :=
       'Quispe,Flores,Rojas,Mamani,Torres,Garcia,Ramos,Vargas,Castro,Mendoza,Huaman,Chavez,Salazar,Paredes,'
    || 'Diaz,Silva,Cruz,Leon,Soto,Rios';
  c_47_first  CONSTANT VARCHAR2(4000) :=
       'Alberto,Alejandro,Alfredo,Arturo,Bruno,Cecilia,Claudia,Daniela,Eduardo,Enrique,Ernesto,Fabiola,'
    || 'Fernando,Gabriela,Gisela,Gloria,Gustavo,Irene,Javier,Laura,Leonardo,Liliana,Manuel,Marcela,Mariana,'
    || 'Mauricio,Natalia,Orlando,Patricia,Rafael,Renato,Ricardo,Roberto,Sandra,Silvia,Susana,Teresa,Vanessa,'
    || 'Walter,Yolanda';
  c_47_last   CONSTANT VARCHAR2(4000) :=
       'Aguilar,Alvarado,Arias,Benites,Bravo,Cabrera,Campos,Carrasco,Castillo,Delgado,Espinoza,Figueroa,'
    || 'Fuentes,Guerrero,Herrera,Ibarra,Lozano,Medina,Miranda,Molina,Montoya,Morales,Navarro,Ortega,Pacheco,'
    || 'Palacios,Ponce,Reyes,Rivera,Romero,Rosales,Salinas,Santos,Serrano,Solano,Tapia,Valencia,Velarde,'
    || 'Villegas,Zapata';
  c_second    CONSTANT VARCHAR2(4000) :=
       'Acevedo,Acosta,Aguirre,Alarcon,Alvarez,Amaya,Andrade,Angulo,Apaza,Aquino,Aranda,Araujo,Arce,Arevalo,'
    || 'Armas,Arroyo,Asto,Avalos,Avila,Ayala,Baca,Baldeon,Barboza,Barreto,Barrios,Bautista,Becerra,Bellido,'
    || 'Beltran,Bernal,Blanco,Bolivar,Briceno,Bustamante,Caceres,Calderon,Calle,Camacho,Camargo,Cano,'
    || 'Cardenas,Carranza,Carrion,Casas,Castaneda,Cavero,Ccori,Cerna,Cespedes,Chambi,Chang,Chipana,Cisneros,'
    || 'Collantes,Condori,Contreras,Cordova,Cornejo,Coronado,Correa,Cortez,Cotrina,Cueva,Cusi,Davila,'
    || 'Davalos,Escobar,Esquivel,Estrada,Farfan,Felix,Fernandez,Franco,Gallegos,Galvez,Gamarra,Gamboa,Garay,'
    || 'Gil,Giron,Godoy,Gomez,Gonzales,Guevara,Gutierrez,Guzman,Hidalgo,Huanca,Huarcaya,Hurtado,Iglesias,'
    || 'Inga,Jara,Jimenez,Juarez,Lara,Larrea,Laura,Lazo,Linares,Lino,Llanos,Lopez,Loayza,Luna,Maldonado,'
    || 'Manrique,Marin,Marquez,Martinez,Matos,Maza,Mejia,Melendez,Mercado,Merino,Mesa,Meza,Mora,Moreno,'
    || 'Moscoso,Moya,Munoz,Murillo,Nieto,Nolasco,Nunez,Obando,Ocampo,Ochoa,Olivares,Olivera,Orellana,'
    || 'Orihuela,Orozco,Osorio,Oviedo,Padilla,Paucar,Peralta';

  TYPE t_txt  IS TABLE OF VARCHAR2(130) INDEX BY PLS_INTEGER;
  TYPE t_num  IS TABLE OF NUMBER INDEX BY PLS_INTEGER;
  TYPE t_set  IS TABLE OF PLS_INTEGER INDEX BY VARCHAR2(200);
  TYPE t_row  IS RECORD (id NUMBER, station NUMBER, f officer.first_name%TYPE, l officer.last_name%TYPE);
  TYPE t_rows IS TABLE OF t_row INDEX BY PLS_INTEGER;

  staff    t_rows;
  old_f    t_txt;
  old_l    t_txt;
  second_s t_txt;
  is_second t_set;
  pool_k   t_set;      -- name of script 47 -> position in its list of 1 600
  base_l   t_txt;      -- last name without a second surname of the list
  has_2    t_num;      -- 1 if the current last name already ends with one of them
  rank_47  t_num;      -- turn in which script 47 renamed this officer inside its station
  kind     t_txt;      -- DEMO, HAND, TODO (script name without second surname) or DONE

  used     t_set;
  upd_id   t_num;
  upd_l    t_txt;
  v_upd    PLS_INTEGER := 0;
  v_station NUMBER := -1;
  v_rank   PLS_INTEGER;
  v_off    PLS_INTEGER;
  v_j      PLS_INTEGER;
  v_k      PLS_INTEGER;
  v_pos    PLS_INTEGER;
  v_key    VARCHAR2(200);
  v_cand   VARCHAR2(200);
  v_found  BOOLEAN;
  v_demo   PLS_INTEGER := 0;
  v_hand   PLS_INTEGER := 0;
  v_todo   PLS_INTEGER := 0;
  v_done   PLS_INTEGER := 0;

  v_total_b  PLS_INTEGER;
  v_total_a  PLS_INTEGER;
  v_cip_b    NUMBER;
  v_cip_a    NUMBER;
  v_rest_b   NUMBER;
  v_rest_a   NUMBER;
  v_active_b PLS_INTEGER;
  v_active_a PLS_INTEGER;
  v_cases_b  NUMBER;
  v_cases_a  NUMBER;
  v_busy_b   PLS_INTEGER;
  v_busy_a   PLS_INTEGER;
  v_demo_b   VARCHAR2(2000);
  v_demo_a   VARCHAR2(2000);
  v_groups   PLS_INTEGER;

  PROCEDURE split_list (p_list IN VARCHAR2, p_out IN OUT NOCOPY t_txt) IS
    v_n PLS_INTEGER := REGEXP_COUNT(p_list, ',') + 1;
  BEGIN
    FOR i IN 1 .. v_n LOOP
      p_out(i - 1) := REGEXP_SUBSTR(p_list, '[^,]+', 1, i);
    END LOOP;
  END split_list;

  FUNCTION repeated_groups RETURN PLS_INTEGER IS
    v_n PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_n
      FROM (SELECT 1 FROM officer
             GROUP BY UPPER(first_name), UPPER(last_name)
            HAVING COUNT(*) > 1);
    RETURN v_n;
  END repeated_groups;

  PROCEDURE snapshot (p_total OUT PLS_INTEGER, p_cip OUT NUMBER, p_rest OUT NUMBER, p_active OUT PLS_INTEGER,
                      p_busy OUT PLS_INTEGER, p_cases OUT NUMBER, p_demo OUT VARCHAR2) IS
  BEGIN
    SELECT COUNT(*), SUM(ORA_HASH(id || '|' || cip)),
           SUM(ORA_HASH(id || '|' || police_rank_id || '|' || police_station_id || '|' || specialty_id
                        || '|' || NVL(supervisor_id, 0) || '|' || status || '|' || first_name)),
           COUNT(CASE WHEN status = 'ACTIVE' THEN 1 END)
      INTO p_total, p_cip, p_rest, p_active
      FROM officer;
    SELECT COUNT(*), NVL(SUM(ORA_HASH(officer_id || '|' || active_cases)), 0) INTO p_busy, p_cases
      FROM v_detective_workload;
    SELECT LISTAGG(id || ':' || first_name || ' ' || last_name, ';') WITHIN GROUP (ORDER BY id) INTO p_demo
      FROM officer WHERE id IN (1, 110, 219, 328, 655, 1200, 6105);
  END snapshot;

  PROCEDURE fail (p_text IN VARCHAR2) IS
  BEGIN
    ROLLBACK;
    RAISE_APPLICATION_ERROR(-20999, p_text || ' (rolled back, nothing changed)');
  END fail;
BEGIN
  split_list(c_old_first, old_f);
  split_list(c_old_last, old_l);
  split_list(c_second, second_s);
  FOR k IN 0 .. second_s.COUNT - 1 LOOP
    is_second(UPPER(second_s(k))) := 1;
  END LOOP;
  -- the 1 600 names of script 47, same formula
  FOR k IN 0 .. 1599 LOOP
    pool_k(REGEXP_SUBSTR(c_47_first, '[^,]+', 1, MOD(k, 40) + 1) || '|' ||
           REGEXP_SUBSTR(c_47_last,  '[^,]+', 1, MOD(TRUNC(k / 40) + MOD(k, 40), 40) + 1)) := k;
  END LOOP;

  snapshot(v_total_b, v_cip_b, v_rest_b, v_active_b, v_busy_b, v_cases_b, v_demo_b);
  DBMS_OUTPUT.PUT_LINE('Before: ' || v_total_b || ' officers, ' || repeated_groups || ' repeated names in the whole staff');

  SELECT id, police_station_id, first_name, last_name BULK COLLECT INTO staff
    FROM officer ORDER BY police_station_id, id;

  -- 1) base last name, and the turn script 47 gave each officer: in every station it kept the first officer of
  --    each name of script 08 and renamed the others in id order. This depends only on ids, not on current names.
  FOR i IN 1 .. staff.COUNT LOOP
    base_l(i) := staff(i).l;
    has_2(i) := 0;
    v_pos := INSTR(staff(i).l, ' ', -1);
    IF v_pos > 1 THEN
      IF is_second.EXISTS(UPPER(SUBSTR(staff(i).l, v_pos + 1))) THEN
        base_l(i) := SUBSTR(staff(i).l, 1, v_pos - 1);
        has_2(i) := 1;
      END IF;
    END IF;

    IF staff(i).station <> v_station THEN
      v_station := staff(i).station;
      v_rank := 0;
      used.DELETE;
    END IF;
    IF staff(i).id <= 13000 AND staff(i).id NOT IN (1, 110, 219, 328, 655, 1200, 6105) THEN
      v_key := old_f(MOD(staff(i).id, 20)) || '|' || old_l(MOD(staff(i).id * 7, 20));
      IF used.EXISTS(v_key) THEN
        rank_47(i) := v_rank;
        v_rank := v_rank + 1;
      ELSE
        used(v_key) := 1;
      END IF;
    END IF;
  END LOOP;

  -- 2) classify; every name that will not change is reserved first
  used.DELETE;
  FOR i IN 1 .. staff.COUNT LOOP
    kind(i) := 'HAND';
    IF staff(i).id IN (1, 110, 219, 328, 655, 1200, 6105) THEN
      kind(i) := 'DEMO';
    ELSIF staff(i).id <= 13000 THEN
      v_found := staff(i).f = old_f(MOD(staff(i).id, 20)) AND base_l(i) = old_l(MOD(staff(i).id * 7, 20));
      v_key := staff(i).f || '|' || base_l(i);
      IF NOT v_found AND rank_47.EXISTS(i) AND pool_k.EXISTS(v_key) THEN
        -- same place of the list, with room for officers moved to another station after script 47
        v_off := MOD((staff(i).station - 1) * 101, 1600);
        v_found := MOD(pool_k(v_key) - v_off - rank_47(i) + 3205, 1600) <= 10;
      END IF;
      IF v_found THEN
        kind(i) := CASE WHEN has_2(i) = 1 THEN 'DONE' ELSE 'TODO' END;
      END IF;
    END IF;

    CASE kind(i)
      WHEN 'DEMO' THEN v_demo := v_demo + 1;
      WHEN 'HAND' THEN v_hand := v_hand + 1;
      WHEN 'TODO' THEN v_todo := v_todo + 1;
      ELSE v_done := v_done + 1;
    END CASE;
    IF kind(i) <> 'TODO' THEN
      used(UPPER(staff(i).f) || '|' || UPPER(staff(i).l)) := 1;
    END IF;
  END LOOP;
  DBMS_OUTPUT.PUT_LINE('Demonstration: ' || v_demo || ' | typed by hand (not touched): ' || v_hand ||
                       ' | without second surname: ' || v_todo || ' | already with it: ' || v_done);

  -- 3) new last names, in memory and deterministic (station, id)
  FOR i IN 1 .. staff.COUNT LOOP
    IF c_undo THEN
      IF kind(i) = 'DONE' THEN
        v_upd := v_upd + 1;
        upd_id(v_upd) := staff(i).id;
        upd_l(v_upd) := base_l(i);
      END IF;
    ELSIF kind(i) = 'TODO' THEN
      v_found := FALSE;
      v_off := MOD(staff(i).id * 37, second_s.COUNT);
      v_j := 0;
      WHILE NOT v_found AND v_j < second_s.COUNT LOOP
        v_k := MOD(v_off + v_j, second_s.COUNT);
        v_cand := staff(i).l || ' ' || second_s(v_k);
        v_key := UPPER(staff(i).f) || '|' || UPPER(v_cand);
        IF NOT used.EXISTS(v_key) THEN
          v_found := TRUE;
          used(v_key) := 1;
          v_upd := v_upd + 1;
          upd_id(v_upd) := staff(i).id;
          upd_l(v_upd) := v_cand;
        END IF;
        v_j := v_j + 1;
      END LOOP;
      IF NOT v_found THEN
        fail('No free second surname for officer ' || staff(i).id || '. Apply script 47 first (c_apply TRUE)');
      END IF;
    END IF;
  END LOOP;

  IF v_upd > 0 THEN
    FORALL i IN 1 .. v_upd
      UPDATE officer SET last_name = upd_l(i) WHERE id = upd_id(i);
  END IF;

  -- Verification
  v_groups := repeated_groups;
  snapshot(v_total_a, v_cip_a, v_rest_a, v_active_a, v_busy_a, v_cases_a, v_demo_a);
  DBMS_OUTPUT.PUT_LINE('Changed: ' || v_upd);
  DBMS_OUTPUT.PUT_LINE('Repeated names in the whole staff after: ' || v_groups);

  IF NOT c_undo AND v_groups > 0 THEN
    FOR r IN (SELECT MIN(id) AS a, MAX(id) AS b, MIN(first_name || ' ' || last_name) AS n, COUNT(*) AS c
                FROM officer GROUP BY UPPER(first_name), UPPER(last_name)
              HAVING COUNT(*) > 1 FETCH FIRST 20 ROWS ONLY) LOOP
      DBMS_OUTPUT.PUT_LINE('  ' || r.n || ' x ' || r.c || ' (ids ' || r.a || ' .. ' || r.b || ')');
    END LOOP;
    fail('There are still repeated names: ' || v_groups);
  END IF;
  IF v_total_a <> v_total_b OR v_cip_a <> v_cip_b THEN
    fail('The number of officers or their CIP changed');
  END IF;
  IF v_rest_a <> v_rest_b THEN
    fail('Something other than the last name changed');
  END IF;
  IF v_demo_a <> v_demo_b THEN
    fail('A demonstration officer changed');
  END IF;
  IF v_active_a <> v_active_b OR v_busy_a <> v_busy_b OR v_cases_a <> v_cases_b THEN
    fail('The active officers or the officers with cases changed');
  END IF;
  DBMS_OUTPUT.PUT_LINE('Verification OK: ' || v_total_a || ' officers, same CIP, ' || v_active_a || ' active, ' ||
                       v_busy_a || ' with active cases, demonstration officers intact');

  IF c_apply THEN
    COMMIT;
    DBMS_OUTPUT.PUT_LINE('APPLIED (committed).');
  ELSE
    ROLLBACK;
    DBMS_OUTPUT.PUT_LINE('TEST ONLY: rolled back, nothing changed. Set c_apply := TRUE to apply.');
  END IF;
END;
/
