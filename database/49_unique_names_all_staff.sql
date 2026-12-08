-- 49_unique_names_all_staff.sql
-- Run as SIGDAE, connected to FREEPDB1. DATA script: it creates no objects and drops nothing.
-- Purpose: realistic names. Every officer still named by script 08 or 47 gets a new first name and two
-- surnames: "Pedro Castro" becomes for example "Joaquin Acevedo Zapata". Afterwards no two officers share first
-- name + both surnames, and a first name + first surname is held by 2 officers at most.
-- Lists: 40 men and 40 women first names, 120 first surnames, 140 second surnames.
-- Assignment in hierarchy and id order with coprime steps, deterministic: the 109 commanders get 109 different
-- first surnames and consecutive officers do not repeat name or surname. A woman keeps a woman's first name.
--
-- TEST BY DEFAULT: with c_apply = FALSE it updates, verifies and ROLLS BACK. Set c_apply := TRUE to commit.
-- Never touches CIP, rank, station, specialty, supervisor, status or cases (only first_name and last_name),
-- the demonstration officers 1, 110, 219, 328, 655, 1200, 6105, nor names typed by hand (a name that is not
-- the one script 08 or script 47 gave to that officer). Run it after script 47 was applied.
-- Idempotent: a second run finds nothing to change.
--
-- HOW TO UNDO: run this same file with c_undo := TRUE (and c_apply := TRUE to commit). It gives back the name
-- of scripts 08/47, computed from the id and the station, so run it before moving officers between stations
-- (it stops if the result is not consistent). A Data Pump export of table OFFICER before applying is the
-- other way back.
SET SERVEROUTPUT ON SIZE UNLIMITED
SET DEFINE OFF
SET ECHO ON

DECLARE
  c_apply     CONSTANT BOOLEAN := FALSE;   -- <== TRUE to commit
  c_undo      CONSTANT BOOLEAN := FALSE;   -- <== TRUE to give back the names of scripts 08/47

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
  c_47_women  CONSTANT VARCHAR2(4000) :=
       'Cecilia,Claudia,Daniela,Fabiola,Gabriela,Gisela,Gloria,Irene,Laura,Liliana,Marcela,Mariana,Natalia,'
    || 'Patricia,Sandra,Silvia,Susana,Teresa,Vanessa,Yolanda';
  c_men       CONSTANT VARCHAR2(4000) :=
       'Adrian,Alberto,Alejandro,Alonso,Alvaro,Andres,Angel,Antonio,Arturo,Augusto,Benjamin,Bruno,Carlos,'
    || 'Cesar,Christian,Daniel,David,Diego,Edgar,Eduardo,Enrique,Ernesto,Esteban,Fabian,Felipe,Fernando,'
    || 'Francisco,Gabriel,Gerardo,German,Gonzalo,Gustavo,Hector,Hernan,Hugo,Ivan,Javier,Jesus,Joaquin,Jorge';
  c_women     CONSTANT VARCHAR2(4000) :=
       'Adriana,Alejandra,Alessandra,Ana,Andrea,Angela,Beatriz,Brenda,Camila,Carla,Carmen,Carolina,Cecilia,'
    || 'Cinthya,Claudia,Daniela,Diana,Elena,Elizabeth,Erika,Estefany,Fabiola,Fiorella,Flor,Gabriela,Gisela,'
    || 'Giuliana,Gloria,Ingrid,Irene,Jackeline,Janet,Jessica,Karen,Karina,Katherine,Kelly,Leslie,Liliana,'
    || 'Lizbeth';
  c_first_sur CONSTANT VARCHAR2(4000) :=
       'Acevedo,Acosta,Aguilar,Aguirre,Alarcon,Alvarado,Alvarez,Apaza,Aquino,Arias,Arroyo,Avalos,Ayala,'
    || 'Barrientos,Bautista,Becerra,Benites,Bravo,Bustamante,Cabrera,Caceres,Calderon,Camacho,Campos,'
    || 'Cardenas,Carranza,Carrasco,Castillo,Castro,Cespedes,Chavez,Cisneros,Condori,Contreras,Cordova,'
    || 'Cornejo,Cruz,Cueva,Davila,Delgado,Diaz,Escobar,Espinoza,Estrada,Farfan,Fernandez,Figueroa,Flores,'
    || 'Fuentes,Gallegos,Galvez,Gamarra,Garcia,Gomez,Gonzales,Guerrero,Guevara,Gutierrez,Guzman,Hernandez,'
    || 'Herrera,Hidalgo,Huaman,Huanca,Hurtado,Ibarra,Jimenez,Juarez,Lazo,Leon,Linares,Lopez,Lozano,Luna,'
    || 'Maldonado,Mamani,Manrique,Martinez,Medina,Mejia,Melendez,Mendoza,Mercado,Meza,Miranda,Molina,'
    || 'Montoya,Morales,Moreno,Munoz,Navarro,Nunez,Ochoa,Olivares,Ortega,Ortiz,Pacheco,Palacios,Paredes,'
    || 'Peralta,Perez,Ponce,Quispe,Ramirez,Ramos,Reyes,Rios,Rivera,Rodriguez,Rojas,Romero,Salas,Salazar,'
    || 'Sanchez,Silva,Soto,Torres,Valdivia,Vargas,Vasquez';
  c_second    CONSTANT VARCHAR2(4000) :=
       'Alva,Amaya,Andrade,Angulo,Aranda,Araujo,Arce,Arevalo,Armas,Asto,Avila,Baca,Baldeon,Barboza,Barreto,'
    || 'Barrios,Bellido,Beltran,Bernal,Blanco,Briceno,Calle,Camargo,Cano,Carrion,Casas,Castaneda,Cavero,'
    || 'Cerna,Chambi,Chang,Chipana,Collantes,Coronado,Correa,Cortez,Cotrina,Cusi,Davalos,Esquivel,Felix,'
    || 'Franco,Gamboa,Garay,Gil,Giron,Godoy,Huarcaya,Iglesias,Inga,Jara,Lara,Larrea,Lino,Llanos,Loayza,'
    || 'Marin,Marquez,Matos,Maza,Merino,Mesa,Mora,Moscoso,Moya,Murillo,Nieto,Nolasco,Obando,Ocampo,Olivera,'
    || 'Orellana,Orihuela,Orozco,Osorio,Oviedo,Padilla,Pariona,Paucar,Pinedo,Pizarro,Portilla,Prado,Puma,'
    || 'Quintana,Quiroz,Reategui,Rengifo,Revilla,Robles,Roca,Rosales,Rubio,Ruiz,Saavedra,Saenz,Salcedo,'
    || 'Salinas,Samame,Sandoval,Santillan,Santos,Sarmiento,Segura,Serrano,Sifuentes,Solano,Solis,Sosa,Tapia,'
    || 'Tello,Tineo,Tinoco,Toledo,Trujillo,Ugarte,Urbina,Valencia,Valle,Vargas,Vasquez,Vega,Velarde,'
    || 'Velasquez,Ventura,Vera,Vidal,Vilca,Villalobos,Villanueva,Villar,Villegas,Yataco,Yauri,Yupanqui,'
    || 'Zamora,Zapata,Zarate,Zavala,Zegarra';

  TYPE t_txt  IS TABLE OF VARCHAR2(130) INDEX BY PLS_INTEGER;
  TYPE t_num  IS TABLE OF NUMBER INDEX BY PLS_INTEGER;
  TYPE t_set  IS TABLE OF PLS_INTEGER INDEX BY VARCHAR2(200);
  TYPE t_row  IS RECORD (id NUMBER, station NUMBER, f officer.first_name%TYPE, l officer.last_name%TYPE);
  TYPE t_rows IS TABLE OF t_row INDEX BY PLS_INTEGER;

  staff     t_rows;
  old_f     t_txt;
  old_l     t_txt;
  new_47_f  t_txt;
  new_47_l  t_txt;
  women_47  t_txt;
  men       t_txt;
  women     t_txt;
  sur1      t_txt;
  sur2      t_txt;
  is_woman  t_set;      -- first names of women in scripts 08 and 47
  is_first  t_set;
  in_women  t_set;      -- first names of women of this script
  is_sur1   t_set;
  pos_sur2  t_set;
  pool_k    t_set;      -- name of script 47 -> position in its list of 1 600
  rank_47   t_num;      -- turn in which script 47 renamed this officer inside its station
  kind      t_txt;      -- DEMO, HAND, TODO (name of script 08/47) or DONE (name given by this script)
  idx_of    t_num;      -- officer id -> position in staff
  by_rank   t_num;      -- officer ids in hierarchy and id order
  held      t_set;      -- first surnames of commanders that will not change
  given     t_num;      -- how many officers got each (first surname, sex)

  used     t_set;
  upd_id   t_num;
  upd_f    t_txt;
  upd_l    t_txt;
  v_upd    PLS_INTEGER := 0;
  v_station NUMBER := -1;
  v_rank   PLS_INTEGER;
  v_off    PLS_INTEGER;
  v_best   PLS_INTEGER;
  v_min    PLS_INTEGER;
  v_uses   PLS_INTEGER;
  pairs    t_set;
  v_j      PLS_INTEGER;
  v_k      PLS_INTEGER;
  v_pos    PLS_INTEGER;
  v_i      PLS_INTEGER;
  v_space  PLS_INTEGER;
  v_s1     PLS_INTEGER;
  v_sex    PLS_INTEGER;
  v_n      PLS_INTEGER;
  v_turn   PLS_INTEGER := 0;
  v_first  VARCHAR2(130);
  v_sur    VARCHAR2(130);
  v_max    PLS_INTEGER;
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
                        || '|' || NVL(supervisor_id, 0) || '|' || status)),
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
  split_list(c_47_first, new_47_f);
  split_list(c_47_last, new_47_l);
  split_list(c_47_women, women_47);
  split_list(c_men, men);
  split_list(c_women, women);
  split_list(c_first_sur, sur1);
  split_list(c_second, sur2);
  FOR k IN 10 .. 19 LOOP
    is_woman(old_f(k)) := 1;
  END LOOP;
  FOR k IN 0 .. women_47.COUNT - 1 LOOP
    is_woman(women_47(k)) := 1;
  END LOOP;
  FOR k IN 0 .. men.COUNT - 1 LOOP
    is_first(men(k)) := 1;
    is_first(women(k)) := 1;
    in_women(women(k)) := 1;
  END LOOP;
  FOR k IN 0 .. sur1.COUNT - 1 LOOP
    is_sur1(sur1(k)) := 1;
  END LOOP;
  FOR k IN 0 .. sur2.COUNT - 1 LOOP
    pos_sur2(sur2(k)) := k;
  END LOOP;
  -- the 1 600 names of script 47, same formula
  FOR k IN 0 .. 1599 LOOP
    pool_k(new_47_f(MOD(k, 40)) || '|' || new_47_l(MOD(TRUNC(k / 40) + MOD(k, 40), 40))) := k;
  END LOOP;

  snapshot(v_total_b, v_cip_b, v_rest_b, v_active_b, v_busy_b, v_cases_b, v_demo_b);
  DBMS_OUTPUT.PUT_LINE('Before: ' || v_total_b || ' officers, ' || repeated_groups || ' repeated names in the whole staff');

  SELECT id, police_station_id, first_name, last_name BULK COLLECT INTO staff
    FROM officer ORDER BY police_station_id, id;

  -- 1) the turn script 47 gave each officer: in every station it kept the first officer of each name of
  --    script 08 and renamed the others in id order. This depends only on ids, not on current names.
  FOR i IN 1 .. staff.COUNT LOOP
    idx_of(staff(i).id) := i;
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
      v_found := staff(i).f = old_f(MOD(staff(i).id, 20)) AND staff(i).l = old_l(MOD(staff(i).id * 7, 20));
      v_key := staff(i).f || '|' || staff(i).l;
      IF NOT v_found AND rank_47.EXISTS(i) AND pool_k.EXISTS(v_key) THEN
        -- same place of the list, with room for officers moved to another station after script 47
        v_off := MOD((staff(i).station - 1) * 101, 1600);
        v_found := MOD(pool_k(v_key) - v_off - rank_47(i) + 3205, 1600) <= 10;
      END IF;
      IF v_found THEN
        kind(i) := 'TODO';
      ELSE
        -- a name given by this script: name and surnames of its lists, the second surname that goes with the id and
        -- a first name of the same sex as the one of scripts 08/47
        IF rank_47.EXISTS(i) THEN
          v_first := new_47_f(MOD(MOD((staff(i).station - 1) * 101, 1600) + rank_47(i), 40));
        ELSE
          v_first := old_f(MOD(staff(i).id, 20));
        END IF;
        v_sex := CASE WHEN is_woman.EXISTS(v_first) THEN 1 ELSE 0 END;
        v_space := INSTR(staff(i).l, ' ');
        IF v_space > 1 AND is_first.EXISTS(staff(i).f)
           AND v_sex = (CASE WHEN in_women.EXISTS(staff(i).f) THEN 1 ELSE 0 END) THEN
          IF is_sur1.EXISTS(SUBSTR(staff(i).l, 1, v_space - 1)) AND pos_sur2.EXISTS(SUBSTR(staff(i).l, v_space + 1)) THEN
            IF MOD(pos_sur2(SUBSTR(staff(i).l, v_space + 1)) - MOD(MOD(staff(i).id * 7919, 9973), 140) + 140, 140) <= 2 THEN
              kind(i) := 'DONE';
            END IF;
          END IF;
        END IF;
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
                       ' | to rename: ' || v_todo || ' | already renamed by this script: ' || v_done);

  -- 3) new names, in memory and deterministic
  IF c_undo THEN
    FOR i IN 1 .. staff.COUNT LOOP
      IF kind(i) = 'DONE' THEN
        v_upd := v_upd + 1;
        upd_id(v_upd) := staff(i).id;
        IF rank_47.EXISTS(i) THEN
          v_k := MOD(MOD((staff(i).station - 1) * 101, 1600) + rank_47(i), 1600);
          upd_f(v_upd) := new_47_f(MOD(v_k, 40));
          upd_l(v_upd) := new_47_l(MOD(TRUNC(v_k / 40) + MOD(v_k, 40), 40));
        ELSE
          upd_f(v_upd) := old_f(MOD(staff(i).id, 20));
          upd_l(v_upd) := old_l(MOD(staff(i).id * 7, 20));
        END IF;
      END IF;
    END LOOP;
  ELSE
    SELECT o.id BULK COLLECT INTO by_rank
      FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
     ORDER BY CASE r.name WHEN 'COMMANDER' THEN 1 WHEN 'CAPTAIN' THEN 2 WHEN 'LIEUTENANT' THEN 3 WHEN 'SERGEANT' THEN 4
                          WHEN 'SUBOFFICER_1' THEN 5 WHEN 'SUBOFFICER_2' THEN 6 ELSE 7 END, o.id;
    -- commanders that keep their name (demonstration or typed by hand) reserve their first surname
    FOR r IN (SELECT o.id, o.last_name FROM officer o JOIN police_rank p ON p.id = o.police_rank_id
               WHERE p.name = 'COMMANDER') LOOP
      IF kind(idx_of(r.id)) <> 'TODO' THEN
        held(UPPER(REGEXP_SUBSTR(r.last_name, '[^ ]+'))) := 1;
      END IF;
    END LOOP;

    FOR n IN 1 .. by_rank.COUNT LOOP
      v_pos := idx_of(by_rank(n));
      IF kind(v_pos) = 'TODO' THEN
        v_s1 := MOD(v_turn * 47, 120);                    -- 47 and 120 are coprime
        IF v_turn < 120 THEN
          WHILE held.EXISTS(UPPER(sur1(v_s1))) LOOP
            v_turn := v_turn + 1;
            v_s1 := MOD(v_turn * 47, 120);
          END LOOP;
        END IF;
        v_turn := v_turn + 1;

        v_sex := CASE WHEN is_woman.EXISTS(staff(v_pos).f) THEN 1 ELSE 0 END;
        v_k := v_s1 * 2 + v_sex;
        v_n := CASE WHEN given.EXISTS(v_k) THEN given(v_k) ELSE 0 END;
        given(v_k) := v_n + 1;
        v_i := MOD(v_s1 * 7 + v_n * 11, 40);              -- 11 and 40 are coprime
        v_first := CASE WHEN v_sex = 1 THEN women(v_i) ELSE men(v_i) END;

        -- second surname: starts at a scrambled position of the id (so it does not move together with the first
        -- surname) and, of the three positions from there, takes the pair of surnames used least so far
        v_off := MOD(MOD(staff(v_pos).id * 7919, 9973), 140);
        v_best := -1;
        v_min := 100000;
        v_j := 0;
        WHILE v_j < 140 AND (v_j < 3 OR v_best < 0) LOOP
          v_sur := sur2(MOD(v_off + v_j, 140));
          v_cand := sur1(v_s1) || ' ' || v_sur;
          v_key := UPPER(v_first) || '|' || UPPER(v_cand);
          IF v_sur <> sur1(v_s1) AND NOT used.EXISTS(v_key) THEN
            v_uses := CASE WHEN pairs.EXISTS(v_cand) THEN pairs(v_cand) ELSE 0 END;
            IF v_uses < v_min THEN
              v_min := v_uses;
              v_best := v_j;
            END IF;
          END IF;
          v_j := v_j + 1;
        END LOOP;
        IF v_best < 0 THEN
          fail('No free second surname for officer ' || staff(v_pos).id);
        END IF;
        v_cand := sur1(v_s1) || ' ' || sur2(MOD(v_off + v_best, 140));
        pairs(v_cand) := v_min + 1;
        used(UPPER(v_first) || '|' || UPPER(v_cand)) := 1;
        v_upd := v_upd + 1;
        upd_id(v_upd) := staff(v_pos).id;
        upd_f(v_upd) := v_first;
        upd_l(v_upd) := v_cand;
      END IF;
    END LOOP;
  END IF;

  IF v_upd > 0 THEN
    FORALL i IN 1 .. v_upd
      UPDATE officer SET first_name = upd_f(i), last_name = upd_l(i) WHERE id = upd_id(i);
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
  SELECT MAX(COUNT(*)) INTO v_max FROM officer GROUP BY UPPER(first_name), UPPER(REGEXP_SUBSTR(last_name, '[^ ]+'));
  DBMS_OUTPUT.PUT_LINE('Most officers sharing first name + first surname: ' || v_max);
  IF c_undo THEN
    SELECT COUNT(*) INTO v_n FROM (SELECT 1 FROM officer GROUP BY police_station_id, UPPER(first_name), UPPER(last_name)
                                   HAVING COUNT(*) > 1);
    IF v_n > 0 THEN
      fail('Undo would leave repeated names inside a station: ' || v_n);
    END IF;
  END IF;
  IF v_total_a <> v_total_b OR v_cip_a <> v_cip_b THEN
    fail('The number of officers or their CIP changed');
  END IF;
  IF v_rest_a <> v_rest_b THEN
    fail('Something other than the names changed');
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
