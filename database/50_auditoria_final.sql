-- 50_auditoria_final.sql
-- Final audit of SIGDAE. READ ONLY: only SELECT inside one anonymous block. It creates no object and changes no row.
-- Run as SIGDAE, connected to FREEPDB1 (SQL Developer: "Run Script", F5; or SQL*Plus: @50_auditoria_final.sql).
-- Every check prints OK or FALLO and its figure. The last lines are the totals.
SET DEFINE OFF
SET FEEDBACK OFF
SET LINESIZE 200
SET SERVEROUTPUT ON SIZE UNLIMITED

DECLARE
  v_total  PLS_INTEGER := 0;
  v_green  PLS_INTEGER := 0;
  v_known  PLS_INTEGER := 0;
  v_n      NUMBER;
  v_m      NUMBER;
  v_text   VARCHAR2(4000);
  v_bad    VARCHAR2(12) := UNISTR('\FFFD');

  PROCEDURE say (p_text IN VARCHAR2) IS
  BEGIN
    DBMS_OUTPUT.PUT_LINE(SUBSTR(p_text, 1, 1500));
  END say;

  PROCEDURE section (p_title IN VARCHAR2) IS
  BEGIN
    say(' ');
    say('==== ' || p_title || ' ====');
  END section;

  -- p_known: text of a data problem that was already known; it only changes the printed note.
  PROCEDURE chk (p_label IN VARCHAR2, p_ok IN BOOLEAN, p_data IN VARCHAR2, p_known IN VARCHAR2 DEFAULT NULL) IS
  BEGIN
    v_total := v_total + 1;
    IF p_ok THEN
      v_green := v_green + 1;
      say('OK     ' || p_label || ' [' || p_data || ']');
    ELSE
      IF p_known IS NOT NULL THEN
        v_known := v_known + 1;
      END IF;
      say('FALLO  ' || p_label || ' [' || p_data || ']'
          || CASE WHEN p_known IS NOT NULL THEN ' (observacion conocida: ' || p_known || ')' END);
    END IF;
  END chk;

  PROCEDURE none (p_label IN VARCHAR2, p_violations IN NUMBER) IS
  BEGIN
    chk(p_label, p_violations = 0, p_violations || ' violaciones');
  END none;
BEGIN
  say('AUDITORIA FINAL SIGDAE (solo lectura) - ' || TO_CHAR(SYS_EXTRACT_UTC(SYSTIMESTAMP), 'YYYY-MM-DD HH24:MI') || ' UTC');
  say('Esquema ' || SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA') || ' en ' || SYS_CONTEXT('USERENV', 'CON_NAME'));

  -- =====================================================================================================
  section('1. OBJETOS');
  FOR r IN (SELECT object_type, COUNT(*) AS n FROM user_objects
             WHERE object_name NOT LIKE 'BIN$%' AND object_name NOT LIKE 'MDR%' AND secondary = 'N'
               AND object_type IN ('TABLE', 'VIEW', 'INDEX', 'SEQUENCE', 'TRIGGER', 'PACKAGE', 'PACKAGE BODY')
             GROUP BY object_type ORDER BY object_type) LOOP
    say('       ' || RPAD(r.object_type, 14) || r.n);
  END LOOP;
  SELECT COUNT(*), LISTAGG(object_type || ' ' || object_name, ', ') WITHIN GROUP (ORDER BY object_name)
    INTO v_n, v_text FROM user_objects WHERE status <> 'VALID';
  chk('Ningun objeto invalido', v_n = 0, v_n || ' invalidos ' || v_text);
  SELECT COUNT(*) INTO v_n FROM user_objects WHERE object_type = 'PACKAGE';
  SELECT COUNT(*) INTO v_m FROM user_objects WHERE object_type = 'PACKAGE BODY';
  chk('Paquetes del sistema (17 especificaciones y 17 cuerpos)', v_n = 17 AND v_m = 17, v_n || ' paquetes, ' || v_m || ' cuerpos');
  SELECT COUNT(*), COUNT(CASE WHEN status <> 'ENABLED' THEN 1 END) INTO v_n, v_m FROM user_triggers WHERE trigger_name NOT LIKE 'BIN$%';
  chk('Disparadores habilitados', v_m = 0, v_n || ' disparadores, ' || v_m || ' deshabilitados');

  -- =====================================================================================================
  section('2. INTEGRIDAD');
  SELECT COUNT(*), COUNT(CASE WHEN status <> 'ENABLED' OR validated <> 'VALIDATED' THEN 1 END) INTO v_n, v_m
    FROM user_constraints
   WHERE constraint_type IN ('P', 'U', 'R', 'C') AND table_name NOT LIKE 'BIN$%' AND table_name NOT LIKE 'MDR%';
  chk('Restricciones habilitadas y validadas', v_m = 0, v_n || ' restricciones, ' || v_m || ' sin habilitar o validar');

  FOR f IN (SELECT constraint_name, table_name, r_constraint_name FROM user_constraints
             WHERE constraint_type = 'R' AND table_name NOT LIKE 'BIN$%'
             ORDER BY table_name, constraint_name) LOOP
    DECLARE
      v_parent  user_constraints.table_name%TYPE;
      v_join    VARCHAR2(1000);
      v_present VARCHAR2(1000);
      v_orphans NUMBER;
    BEGIN
      SELECT table_name INTO v_parent FROM user_constraints WHERE constraint_name = f.r_constraint_name;
      SELECT LISTAGG('p.' || p.column_name || ' = h.' || c.column_name, ' AND ') WITHIN GROUP (ORDER BY c.position),
             LISTAGG('h.' || c.column_name || ' IS NOT NULL', ' AND ') WITHIN GROUP (ORDER BY c.position)
        INTO v_join, v_present
        FROM user_cons_columns c
        JOIN user_cons_columns p ON p.constraint_name = f.r_constraint_name AND p.position = c.position
       WHERE c.constraint_name = f.constraint_name;
      EXECUTE IMMEDIATE 'SELECT /*+ NO_QUERY_TRANSFORMATION */ COUNT(*) FROM ' || f.table_name || ' h WHERE ' || v_present
        || ' AND NOT EXISTS (SELECT 1 FROM ' || v_parent || ' p WHERE ' || v_join || ')' INTO v_orphans;
      chk('FK ' || f.constraint_name || ' (' || f.table_name || ' -> ' || v_parent || ') sin huerfanos', v_orphans = 0, v_orphans || ' huerfanos');
    END;
  END LOOP;

  SELECT COUNT(*), COUNT(DISTINCT cip) INTO v_n, v_m FROM officer;
  chk('CIP unicos', v_n = v_m, v_n || ' oficiales, ' || v_m || ' CIP distintos');
  SELECT COUNT(*) INTO v_n FROM (SELECT 1 FROM officer GROUP BY UPPER(TRIM(first_name)), UPPER(TRIM(last_name)) HAVING COUNT(*) > 1);
  chk('Nombres completos de oficiales unicos', v_n = 0, v_n || ' nombres repetidos');
  SELECT COUNT(*) INTO v_n FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
   WHERE o.supervisor_id IS NULL AND r.name <> 'COMMANDER';
  none('Oficial sin supervisor solo si es comandante', v_n);
  SELECT COUNT(*) INTO v_n FROM officer o JOIN officer s ON s.id = o.supervisor_id
   WHERE s.id = o.id OR s.police_station_id <> o.police_station_id OR s.status <> 'ACTIVE';
  none('Supervisor distinto del oficial, activo y de la misma comisaria', v_n);

  -- =====================================================================================================
  section('3. REGLAS DE NEGOCIO');
  -- RN04: the complainant of a protected complaint is never shown.
  SELECT COUNT(*), COUNT(CASE WHEN v.complainant_name <> 'PROTECTED' THEN 1 END) INTO v_n, v_m
    FROM complaint c JOIN v_complaint_summary v ON v.complaint_id = c.id
   WHERE c.identity_protected = 'Y' AND c.complainant_id IS NOT NULL;
  chk('RN04 identidad reservada oculta en v_complaint_summary', v_m = 0, v_n || ' reservadas, ' || v_m || ' visibles');

  -- RN07: only the station commander validates or observes.
  SELECT COUNT(*) INTO v_n
    FROM (SELECT h.complaint_id, h.officer_id, h.remarks, s.name AS status,
                 LAG(s.name) OVER (PARTITION BY h.complaint_id ORDER BY h.id) AS previous
            FROM status_history h JOIN complaint_status s ON s.id = h.complaint_status_id) x
    JOIN complaint c ON c.id = x.complaint_id
    JOIN officer o ON o.id = x.officer_id
    JOIN police_rank r ON r.id = o.police_rank_id
   WHERE ((x.status = 'VALIDATED_BY_STATION' AND x.previous = 'REGISTERED')
          OR (x.status = 'REGISTERED' AND x.previous = 'REGISTERED' AND NVL(x.remarks, ' ') NOT LIKE 'Corrected: %'))
     AND (r.name <> 'COMMANDER' OR o.police_station_id <> c.police_station_id);
  none('RN07 validar y observar solo por el comandante de la comisaria', v_n);

  -- RN08: an observed complaint stays REGISTERED and keeps the reason.
  SELECT COUNT(*) INTO v_n
    FROM (SELECT h.remarks, s.name AS status, ROW_NUMBER() OVER (PARTITION BY h.complaint_id ORDER BY h.id) AS pos,
                 LAG(s.name) OVER (PARTITION BY h.complaint_id ORDER BY h.id) AS previous
            FROM status_history h JOIN complaint_status s ON s.id = h.complaint_status_id)
   WHERE status = 'REGISTERED' AND pos > 1 AND (previous <> 'REGISTERED' OR TRIM(remarks) IS NULL);
  none('RN08 la observada sigue registrada y guarda el motivo', v_n);

  -- RN09: only validated complaints are assigned.
  SELECT COUNT(*) INTO v_n FROM assignment a
   WHERE NOT EXISTS (SELECT 1 FROM status_history h JOIN complaint_status s ON s.id = h.complaint_status_id
                      WHERE h.complaint_id = a.complaint_id AND s.name = 'VALIDATED_BY_STATION');
  none('RN09 solo se asignan denuncias validadas', v_n);

  -- RN11: at most 10 active cases (not RESOLVED nor ARCHIVED) per principal detective.
  SELECT NVL(MAX(n), 0), COUNT(CASE WHEN n > 10 THEN 1 END) INTO v_n, v_m
    FROM (SELECT a.officer_id, COUNT(*) AS n FROM assignment a
            JOIN complaint c ON c.id = a.complaint_id
            JOIN complaint_status s ON s.id = c.complaint_status_id
           WHERE a.assignment_role = 'PRIMARY' AND s.name NOT IN ('RESOLVED', 'ARCHIVED')
           GROUP BY a.officer_id);
  chk('RN11 tope de 10 casos activos por detective', v_m = 0 AND pkg_complaint_rules.max_active_cases = 10,
      'maximo actual ' || v_n || ', ' || v_m || ' sobre el tope, tope configurado ' || pkg_complaint_rules.max_active_cases);

  -- RN13: early archive needs a reason.
  SELECT COUNT(*), COUNT(CASE WHEN TRIM(remarks) IS NULL THEN 1 END) INTO v_n, v_m
    FROM (SELECT h.remarks, s.name AS status, LAG(s.name) OVER (PARTITION BY h.complaint_id ORDER BY h.id) AS previous
            FROM status_history h JOIN complaint_status s ON s.id = h.complaint_status_id)
   WHERE status = 'ARCHIVED' AND previous = 'UNDER_INVESTIGATION';
  chk('RN13 archivo anticipado siempre con motivo', v_m = 0, v_n || ' archivos anticipados, ' || v_m || ' sin motivo');

  -- RN14: the status history only admits inserts.
  SELECT COUNT(*) INTO v_n FROM user_triggers
   WHERE trigger_name = 'TRG_STATUS_HISTORY_IMMUTABLE' AND table_name = 'STATUS_HISTORY' AND status = 'ENABLED'
     AND triggering_event LIKE '%UPDATE%' AND triggering_event LIKE '%DELETE%';
  chk('RN14 disparador de inmutabilidad habilitado (UPDATE y DELETE)', v_n = 1, v_n || ' disparador');
  SELECT COUNT(*) INTO v_n FROM user_tab_privs_made WHERE table_name = 'STATUS_HISTORY';
  none('RN14 nadie mas tiene permisos directos sobre status_history', v_n);
  SELECT COUNT(*) INTO v_n
    FROM (SELECT changed_at, LAG(changed_at) OVER (PARTITION BY complaint_id ORDER BY id) AS previous FROM status_history)
   WHERE changed_at < previous;
  none('RN14 historial en orden cronologico (sin filas intercaladas despues)', v_n);

  -- RN18: referral with the report of the principal detective and authorized by the commander.
  SELECT COUNT(*), COUNT(CASE WHEN TRIM(f.report) IS NULL OR r.name <> 'COMMANDER' OR o.police_station_id <> c.police_station_id
                              OR NOT EXISTS (SELECT 1 FROM assignment a WHERE a.complaint_id = f.complaint_id AND a.assignment_role = 'PRIMARY')
                         THEN 1 END)
    INTO v_n, v_m
    FROM referral f JOIN complaint c ON c.id = f.complaint_id JOIN officer o ON o.id = f.officer_id
    JOIN police_rank r ON r.id = o.police_rank_id;
  chk('RN18 derivacion con informe, detective principal y comandante', v_m = 0, v_n || ' derivaciones, ' || v_m || ' incompletas');
  SELECT COUNT(*) INTO v_n FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
   WHERE s.name = 'REFERRED_TO_PROSECUTOR' AND NOT EXISTS (SELECT 1 FROM referral f WHERE f.complaint_id = c.id);
  none('RN18 toda denuncia derivada tiene su derivacion', v_n);

  -- Own error codes of pkg_ui_workflow (script 38): the stored data respects each rule.
  SELECT COUNT(*), COUNT(CASE WHEN previous_status IS NULL OR previous_status <> 'REGISTERED' OR pos < 3
                              OR NVL(previous_remarks, ' ') LIKE 'Corrected: %' THEN 1 END)
    INTO v_n, v_m
    FROM (SELECT h.remarks, ROW_NUMBER() OVER (PARTITION BY h.complaint_id ORDER BY h.id) AS pos,
                 LAG(s.name) OVER (PARTITION BY h.complaint_id ORDER BY h.id) AS previous_status,
                 LAG(h.remarks) OVER (PARTITION BY h.complaint_id ORDER BY h.id) AS previous_remarks
            FROM status_history h JOIN complaint_status s ON s.id = h.complaint_status_id)
   WHERE remarks LIKE 'Corrected: %';
  chk('-20080 solo se corrige una denuncia observada', v_m = 0, v_n || ' correcciones, ' || v_m || ' sin observacion previa');
  SELECT COUNT(*) INTO v_n
    FROM status_history h JOIN complaint c ON c.id = h.complaint_id
    JOIN officer o ON o.id = h.officer_id JOIN specialty sp ON sp.id = o.specialty_id
   WHERE h.remarks LIKE 'Corrected: %' AND (sp.name <> 'STATION_DESK' OR o.police_station_id <> c.police_station_id);
  none('-20081 corrige solo la mesa de la comisaria de la denuncia', v_n);
  SELECT COUNT(*) INTO v_n
    FROM status_history h JOIN complaint c ON c.id = h.complaint_id
   WHERE h.remarks LIKE 'Corrected: %'
     AND (LENGTH(h.remarks) - LENGTH('Corrected: ') NOT BETWEEN 5 AND 280 OR LENGTH(c.incident_address) > 150);
  none('-20082 aclaracion de 5 a 280 caracteres y direccion de hasta 150', v_n);
  SELECT COUNT(*), COUNT(CASE WHEN SDO_GEOM.RELATE(s.boundary, 'ANYINTERACT', c.location, 0.005) <> 'TRUE' THEN 1 END)
    INTO v_n, v_m
    FROM complaint c JOIN sector s ON s.id = c.sector_id;
  chk('-20083 el punto de cada denuncia cae en su sector', v_m = 0, v_n || ' denuncias, ' || v_m || ' fuera de su sector');
  SELECT COUNT(*) INTO v_n
    FROM complaint c JOIN sector s ON s.id = c.sector_id JOIN officer o ON o.id = c.officer_id
   WHERE s.police_station_id <> c.police_station_id OR o.police_station_id <> c.police_station_id;
  none('-20084 sector y registrador pertenecen a la comisaria de la denuncia', v_n);
  SELECT COUNT(demand_channel),
         COUNT(CASE WHEN demand_channel NOT IN ('IN_PERSON', 'PHONE', 'MESSAGING', 'SOCIAL_MEDIA') THEN 1 END)
    INTO v_n, v_m FROM complaint;
  chk('-20085 medio de la exigencia dentro de la lista', v_m = 0, v_n || ' con medio, ' || v_m || ' invalidos');

  -- =====================================================================================================
  section('4. ESTADOS E HISTORIAL');
  SELECT COUNT(*) INTO v_n FROM complaint c WHERE NOT EXISTS (SELECT 1 FROM status_history h WHERE h.complaint_id = c.id);
  none('Ninguna denuncia sin historial', v_n);
  SELECT COUNT(*) INTO v_n
    FROM (SELECT s.name AS status, ROW_NUMBER() OVER (PARTITION BY h.complaint_id ORDER BY h.id) AS pos
            FROM status_history h JOIN complaint_status s ON s.id = h.complaint_status_id)
   WHERE pos = 1 AND status <> 'REGISTERED';
  none('Todo historial empieza en REGISTERED', v_n);
  SELECT COUNT(*) INTO v_n
    FROM (SELECT s.name AS status, LAG(s.name) OVER (PARTITION BY h.complaint_id ORDER BY h.id) AS previous
            FROM status_history h JOIN complaint_status s ON s.id = h.complaint_status_id)
   WHERE previous IS NOT NULL AND previous <> status
     AND NOT ((previous = 'REGISTERED' AND status = 'VALIDATED_BY_STATION')
           OR (previous = 'VALIDATED_BY_STATION' AND status = 'UNDER_INVESTIGATION')
           OR (previous = 'UNDER_INVESTIGATION' AND status IN ('INTERVENTION_SCHEDULED', 'ARCHIVED'))
           OR (previous = 'INTERVENTION_SCHEDULED' AND status = 'REFERRED_TO_PROSECUTOR')
           OR (previous = 'REFERRED_TO_PROSECUTOR' AND status IN ('RESOLVED', 'ARCHIVED')));
  none('Todas las transiciones del historial son validas (RN12)', v_n);
  SELECT COUNT(*) INTO v_n FROM complaint c
    JOIN (SELECT complaint_id, MAX(complaint_status_id) KEEP (DENSE_RANK LAST ORDER BY id) AS last_status
            FROM status_history GROUP BY complaint_id) h ON h.complaint_id = c.id
   WHERE c.complaint_status_id <> h.last_status;
  none('El estado de la denuncia es el de su ultimo registro', v_n);
  SELECT COUNT(*) INTO v_n FROM status_history h JOIN complaint c ON c.id = h.complaint_id
    JOIN complaint_status s ON s.id = h.complaint_status_id
   WHERE s.name IN ('RESOLVED', 'ARCHIVED') AND h.changed_at < c.registered_at;
  none('Ninguna fecha de resolucion o archivo anterior al registro', v_n);
  SELECT COUNT(*) INTO v_n FROM status_history h JOIN complaint c ON c.id = h.complaint_id WHERE h.changed_at < c.registered_at;
  none('Ningun registro del historial anterior al registro de la denuncia', v_n);
  v_text := TO_CHAR(SYSTIMESTAMP, 'TZH:TZM');
  chk('El servidor de la base marca la hora en UTC', v_text = '+00:00', 'desfase ' || v_text);
  SELECT COUNT(*) INTO v_n
    FROM (SELECT registered_at AS t FROM complaint UNION ALL SELECT occurred_at FROM complaint
          UNION ALL SELECT changed_at FROM status_history UNION ALL SELECT assigned_at FROM assignment
          UNION ALL SELECT referred_at FROM referral UNION ALL SELECT requested_at FROM case_request
          UNION ALL SELECT decided_at FROM case_request UNION ALL SELECT created_at FROM alert
          UNION ALL SELECT uploaded_at FROM evidence)
   WHERE t > CAST(SYS_EXTRACT_UTC(SYSTIMESTAMP) AS TIMESTAMP) + INTERVAL '1' MINUTE;
  chk('Ningun registro con fecha futura respecto de la hora UTC', v_n = 0, v_n || ' fechas futuras');

  -- =====================================================================================================
  section('5. PERMISOS POR ROL');
  say('Matriz actual (USER_TAB_PRIVS_MADE):');
  FOR r IN (SELECT grantee, privilege, LISTAGG(LOWER(table_name), ', ') WITHIN GROUP (ORDER BY table_name) AS objects
              FROM user_tab_privs_made WHERE grantee LIKE 'ROLE\_%' ESCAPE '\'
             GROUP BY grantee, privilege ORDER BY grantee, privilege) LOOP
    say('       ' || RPAD(LOWER(r.grantee), 20) || RPAD(r.privilege, 9) || r.objects);
  END LOOP;
  FOR role_row IN (
    SELECT 'ROLE_STATION_DESK' AS name,
           'EXECUTE:PKG_COMPLAINT_MGMT,EXECUTE:PKG_COMPLAINT_QUERY,EXECUTE:PKG_COMPLAINT_WORKFLOW,EXECUTE:PKG_CRIME_MAP,'
        || 'EXECUTE:PKG_UI_QUERY,EXECUTE:PKG_UI_TRENDS,EXECUTE:PKG_UI_WORKFLOW,SELECT:V_COMPLAINT_SUMMARY,SELECT:V_COMPLAINT_TIMELINE' AS expected
      FROM dual UNION ALL
    SELECT 'ROLE_COMMISSIONER',
           'EXECUTE:PKG_CASE_FOLLOWUP,EXECUTE:PKG_COMPLAINT_MGMT,EXECUTE:PKG_COMPLAINT_QUERY,EXECUTE:PKG_COMPLAINT_WORKFLOW,'
        || 'EXECUTE:PKG_CRIME_MAP,EXECUTE:PKG_UI_INTERVENTION,EXECUTE:PKG_UI_QUERY,EXECUTE:PKG_UI_TRENDS,'
        || 'SELECT:V_COMPLAINT_SUMMARY,SELECT:V_COMPLAINT_TIMELINE,SELECT:V_DETECTIVE_WORKLOAD'
      FROM dual UNION ALL
    SELECT 'ROLE_INVESTIGATOR',
           'EXECUTE:PKG_CASE_FOLLOWUP,EXECUTE:PKG_COMPLAINT_QUERY,EXECUTE:PKG_COMPLAINT_WORKFLOW,EXECUTE:PKG_CRIME_MAP,'
        || 'EXECUTE:PKG_INTERVENTION_PROC,EXECUTE:PKG_UI_INTERVENTION,EXECUTE:PKG_UI_QUERY,EXECUTE:PKG_UI_TRENDS,'
        || 'SELECT:V_COMPLAINT_SUMMARY,SELECT:V_COMPLAINT_TIMELINE,SELECT:V_DETECTIVE_WORKLOAD'
      FROM dual UNION ALL
    SELECT 'ROLE_ANALYST', 'EXECUTE:PKG_CRIME_ANALYTICS,SELECT:V_CRIME_MAP_SECTOR' FROM dual UNION ALL
    SELECT 'ROLE_DATA_ADMIN',
           'EXECUTE:PKG_ADMIN_QUERY,EXECUTE:PKG_CATALOG_MGMT,EXECUTE:PKG_GEOGRAPHY_MGMT,EXECUTE:PKG_PERSONNEL_MGMT,EXECUTE:PKG_UI_GEOGRAPHY'
      FROM dual) LOOP
    DECLARE
      v_missing VARCHAR2(2000);
      v_extra   VARCHAR2(2000);
      v_have    PLS_INTEGER := 0;
    BEGIN
      FOR e IN (SELECT REGEXP_SUBSTR(role_row.expected, '[^,]+', 1, LEVEL) AS item FROM dual
               CONNECT BY LEVEL <= REGEXP_COUNT(role_row.expected, ',') + 1) LOOP
        SELECT COUNT(*) INTO v_n FROM user_tab_privs_made
         WHERE grantee = role_row.name AND privilege || ':' || table_name = e.item;
        IF v_n = 0 THEN
          v_missing := v_missing || ' ' || e.item;
        END IF;
      END LOOP;
      FOR p IN (SELECT privilege || ':' || table_name AS item FROM user_tab_privs_made WHERE grantee = role_row.name) LOOP
        v_have := v_have + 1;
        IF INSTR(',' || role_row.expected || ',', ',' || p.item || ',') = 0 THEN
          v_extra := v_extra || ' ' || p.item;
        END IF;
      END LOOP;
      chk(LOWER(role_row.name) || ' igual a la matriz esperada', v_missing IS NULL AND v_extra IS NULL,
          v_have || ' permisos; faltan:' || NVL(v_missing, ' ninguno') || '; sobran:' || NVL(v_extra, ' ninguno'));
    END;
  END LOOP;
  SELECT COUNT(*) INTO v_n FROM user_tab_privs_made WHERE grantee = 'ROLE_ANALYST' AND table_name = 'V_COMPLAINT_SUMMARY';
  none('role_analyst sin SELECT en v_complaint_summary', v_n);
  SELECT COUNT(*) INTO v_n FROM user_tab_privs_made WHERE grantee = 'ROLE_ANALYST' AND table_name = 'V_DETECTIVE_WORKLOAD';
  none('role_analyst sin SELECT en v_detective_workload', v_n);
  SELECT COUNT(*) INTO v_n FROM user_tab_privs_made WHERE grantee = 'ROLE_ANALYST' AND table_name = 'PKG_CRIME_MAP';
  none('role_analyst sin EXECUTE en pkg_crime_map', v_n);
  SELECT COUNT(*) INTO v_n FROM user_tab_privs_made p JOIN user_tables t ON t.table_name = p.table_name
   WHERE (p.grantee LIKE 'ROLE\_%' ESCAPE '\' OR p.grantee LIKE 'U\_%' ESCAPE '\' OR p.grantee = 'PUBLIC')
     AND t.table_name NOT LIKE 'MDR%';
  none('Ningun rol, usuario o PUBLIC tiene permisos sobre tablas (complainant y complaint incluidas)', v_n);
  SELECT COUNT(*) INTO v_n FROM user_col_privs_made;
  none('Sin permisos por columna', v_n);
  SELECT COUNT(*) INTO v_n FROM user_tab_privs_made WHERE grantee LIKE 'U\_%' ESCAPE '\' AND privilege <> 'INHERIT PRIVILEGES';
  none('Sin permisos directos a usuarios (todo por rol)', v_n);

  -- =====================================================================================================
  section('6. CALIDAD DE DATOS');
  v_n := 0;
  v_m := 0;
  v_text := NULL;
  FOR col IN (SELECT c.table_name, c.column_name FROM user_tab_columns c JOIN user_tables t ON t.table_name = c.table_name
               WHERE c.data_type IN ('VARCHAR2', 'CHAR') AND c.table_name NOT LIKE 'BIN$%' AND c.table_name NOT LIKE 'MDR%'
               ORDER BY c.table_name, c.column_id) LOOP
    DECLARE
      v_rows NUMBER;
    BEGIN
      EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM ' || col.table_name || ' WHERE INSTR(' || col.column_name || ', :1) > 0'
        INTO v_rows USING v_bad;
      IF v_rows > 0 THEN
        v_n := v_n + v_rows;
        say('       U+FFFD en ' || col.table_name || '.' || col.column_name || ': ' || v_rows || ' filas');
      END IF;
    END;
  END LOOP;
  SELECT COUNT(*), LISTAGG('historial ' || id || ' de la denuncia ' || complaint_id, ', ') WITHIN GROUP (ORDER BY id)
    INTO v_m, v_text FROM status_history WHERE complaint_id = 31803 AND INSTR(remarks, v_bad) > 0;
  chk('Textos sin el caracter de reemplazo U+FFFD', v_n = 0, v_n || ' filas ' || v_text,
      CASE WHEN v_n = v_m THEN 'observacion de la 31803, danada al insertar; el historial es inmutable (RN14)' END);

  -- 31802: an archive request was rejected and, within a minute, requested again and approved.
  SELECT COUNT(*) INTO v_n FROM case_request r JOIN case_request a ON a.complaint_id = r.complaint_id AND a.id > r.id
   WHERE r.complaint_id = 31802 AND r.status = 'REJECTED' AND a.status = 'APPROVED'
     AND a.requested_at - r.decided_at < INTERVAL '1' MINUTE;
  chk('Caso 31802 coherente', v_n = 0, 'archivo rechazado y vuelto a aprobar en menos de un minuto: ' || v_n,
      'rechazado porque faltaba un testigo y aprobado enseguida diciendo que no sera ubicado');
  FOR k IN (SELECT 31805 AS id FROM dual UNION ALL SELECT 31902 FROM dual) LOOP
    SELECT COUNT(*) INTO v_n FROM intervention i JOIN complaint c ON c.id = i.complaint_id
      JOIN complaint_status s ON s.id = c.complaint_status_id
     WHERE c.id = k.id AND i.outcome = 'PENDING' AND s.name = 'REFERRED_TO_PROSECUTOR';
    SELECT COUNT(*) INTO v_m FROM complaint WHERE id = k.id AND payment_frequency = 'WEEKLY' AND LOWER(description) LIKE '%mensual%';
    chk('Caso ' || k.id || ' coherente', v_n = 0 AND v_m = 0,
        'derivada con intervencion pendiente: ' || v_n || '; texto dice mensual y el campo semanal: ' || v_m,
        'dato de demostracion; el informe de derivacion dice que la intervencion ya se hizo');
  END LOOP;
  SELECT COUNT(*) INTO v_n FROM intervention i JOIN complaint c ON c.id = i.complaint_id
    JOIN complaint_status s ON s.id = c.complaint_status_id
   WHERE i.outcome = 'PENDING' AND s.name IN ('REFERRED_TO_PROSECUTOR', 'RESOLVED', 'ARCHIVED') AND c.id NOT IN (31805, 31902);
  chk('Ningun otro caso cerrado o derivado con intervencion pendiente', v_n = 0, v_n || ' casos');
  SELECT COUNT(*) INTO v_n FROM complaint c WHERE c.sector_id IS NULL OR NOT EXISTS (SELECT 1 FROM sector s WHERE s.id = c.sector_id);
  chk('Ninguna denuncia sin sector', v_n = 0, v_n || ' sin sector');
  SELECT COUNT(*), COUNT(CASE WHEN boundary IS NULL THEN 1 END) INTO v_m, v_n FROM sector;
  chk('Ningun sector sin poligono', v_n = 0, v_m || ' sectores, ' || v_n || ' sin poligono');

  -- =====================================================================================================
  section('7. RESUMEN PARA EL INFORME');
  say('       Hay 4 denuncias de prueba (32302, 32304, 32305 y 32306), todas archivadas.');
  say('       Total de denuncias esperado: 31.718.');
  SELECT COUNT(*) INTO v_n FROM complaint;
  chk('Total de denuncias igual al esperado', v_n = 31718, v_n || ' denuncias');
  SELECT COUNT(*), COUNT(CASE WHEN s.name = 'ARCHIVED' AND c.id IN (32302, 32304, 32305, 32306) THEN 1 END),
         LISTAGG(c.id || ' ' || s.name, ', ') WITHIN GROUP (ORDER BY c.id)
    INTO v_n, v_m, v_text
    FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
   WHERE c.description LIKE '%PRUEBA AUTOMATICA%';
  chk('Denuncias de prueba: las 4 indicadas y archivadas', v_n = 4 AND v_m = 4, v_n || ': ' || v_text);
  FOR r IN (SELECT 1 AS o, 'Oficiales' AS what, COUNT(*) AS n FROM officer
            UNION ALL SELECT 2, 'Comisarias', COUNT(*) FROM police_station
            UNION ALL SELECT 3, 'Sectores', COUNT(*) FROM sector
            UNION ALL SELECT 4, 'Intervenciones', COUNT(*) FROM intervention
            UNION ALL SELECT 5, 'Paquetes', COUNT(*) FROM user_objects WHERE object_type = 'PACKAGE'
            UNION ALL SELECT 6, 'Tablas', COUNT(*) FROM user_tables
                       WHERE table_name NOT LIKE 'BIN$%' AND table_name NOT LIKE 'MDR%' AND secondary = 'N'
            UNION ALL SELECT 7, 'Vistas', COUNT(*) FROM user_views
            UNION ALL SELECT 8, 'Indices', COUNT(*) FROM user_indexes
                       WHERE index_name NOT LIKE 'BIN$%' AND table_name NOT LIKE 'MDR%' AND index_type <> 'LOB'
            ORDER BY 1) LOOP
    say('       ' || RPAD(r.what, 16) || r.n);
  END LOOP;

  say(' ');
  say(v_total || ' comprobaciones, ' || v_green || ' en verde, ' || (v_total - v_green) || ' con observacion');
  say('De las observaciones, ' || v_known || ' son conocidas y ' || (v_total - v_green - v_known) || ' no estaban previstas.');
END;
/
SET FEEDBACK ON
