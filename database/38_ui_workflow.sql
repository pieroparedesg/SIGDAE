-- 38_ui_workflow.sql
-- Run as SIGDAE, connected to FREEPDB1, after scripts 12, 13, 31, 36 and 37.
-- WRITE package pkg_ui_workflow (first part: station desk) and one additive column. Idempotent.
-- It changes no existing package, trigger or grant: every procedure validates the actor and the state first and then
-- calls the existing packages or inserts a row, exactly as the existing procedures do. No COMMIT: the caller decides.
--
-- Creates:
--   * column complaint.demand_channel VARCHAR2(20) (nullable) with CHECK ck_complaint_channel (D6)
--   * package pkg_ui_workflow with
--       register_complaint_at  (D7) registers a complaint with the point marked on the map. It checks that the chosen
--                              sector belongs to the officer's station and that the point falls inside that sector
--                              (the existing register_complaint only deduces the sector from the point), then calls
--                              pkg_complaint_workflow.register_complaint unchanged and stores the channel.
--       correct_complaint      (D10) a station desk officer corrects an OBSERVED complaint of his own station: the
--                              address changes and a REGISTERED history row 'Corrected: <clarification>' is inserted,
--                              so the complaint stops being OBSERVED (definition in script 37).
-- Who gets what:
--   GRANT EXECUTE ON pkg_ui_workflow TO role_station_desk
--
-- New error codes (existing codes reach -20073):
--   -20080  the complaint is not observed (nothing to correct, or it was already corrected)
--   -20081  only a station desk officer of the complaint's own station can correct it
--   -20082  the clarification (5 to 280 characters) or the address (up to 150) is not valid
--   -20083  the marked point is outside the chosen sector (or on its border and assigned to another sector)
--   -20084  the sector does not exist or does not belong to the officer's station
--   -20085  the demand channel is not one of IN_PERSON, PHONE, MESSAGING, SOCIAL_MEDIA
-- Rules kept: RN04 (identity protection is unchanged), RN07 (only the commander validates or observes: correcting
-- is a desk action), RN08 (an observation keeps the complaint REGISTERED), RN14 (history rows are only inserted).
SET ECHO ON

-- ============================================================================
-- D6: demand channel (additive, idempotent)
-- ============================================================================
DECLARE
  v_n NUMBER;
BEGIN
  SELECT COUNT(*) INTO v_n FROM user_tab_columns WHERE table_name = 'COMPLAINT' AND column_name = 'DEMAND_CHANNEL';
  IF v_n = 0 THEN
    EXECUTE IMMEDIATE 'ALTER TABLE complaint ADD (demand_channel VARCHAR2(20))';
  END IF;
  SELECT COUNT(*) INTO v_n FROM user_constraints WHERE table_name = 'COMPLAINT' AND constraint_name = 'CK_COMPLAINT_CHANNEL';
  IF v_n = 0 THEN
    EXECUTE IMMEDIATE 'ALTER TABLE complaint ADD CONSTRAINT ck_complaint_channel
                         CHECK (demand_channel IS NULL OR demand_channel IN (''IN_PERSON'', ''PHONE'', ''MESSAGING'', ''SOCIAL_MEDIA''))';
  END IF;
END;
/

CREATE OR REPLACE PACKAGE pkg_ui_workflow AS
  FUNCTION register_complaint_at (
    p_modality_id        IN NUMBER,
    p_complainant_id     IN NUMBER,
    p_officer_id         IN NUMBER,
    p_occurred_at        IN TIMESTAMP,
    p_description        IN VARCHAR2,
    p_incident_address   IN VARCHAR2,
    p_identity_protected IN CHAR,
    p_sector_id          IN NUMBER,
    p_latitude           IN NUMBER,
    p_longitude          IN NUMBER,
    p_demanded_amount    IN NUMBER   DEFAULT NULL,
    p_currency_id        IN NUMBER   DEFAULT NULL,
    p_payment_frequency  IN VARCHAR2 DEFAULT NULL,
    p_channel            IN VARCHAR2 DEFAULT NULL) RETURN NUMBER;

  PROCEDURE correct_complaint (p_complaint_id IN NUMBER, p_officer_id IN NUMBER,
                               p_address IN VARCHAR2, p_clarification IN VARCHAR2);
END pkg_ui_workflow;
/

CREATE OR REPLACE PACKAGE BODY pkg_ui_workflow AS

  -- Observed = REGISTERED with more than one history row whose last row is not a correction (see script 37).
  FUNCTION is_observed (p_complaint_id IN NUMBER) RETURN BOOLEAN IS
    v_rows NUMBER;
    v_last status_history.remarks%TYPE;
  BEGIN
    SELECT COUNT(*) INTO v_rows FROM status_history WHERE complaint_id = p_complaint_id;
    IF v_rows <= 1 THEN
      RETURN FALSE;
    END IF;
    SELECT remarks INTO v_last FROM status_history
     WHERE id = (SELECT MAX(id) FROM status_history WHERE complaint_id = p_complaint_id);
    RETURN NVL(v_last, ' ') NOT LIKE 'Corrected: %';
  END is_observed;

  FUNCTION register_complaint_at (
    p_modality_id        IN NUMBER,
    p_complainant_id     IN NUMBER,
    p_officer_id         IN NUMBER,
    p_occurred_at        IN TIMESTAMP,
    p_description        IN VARCHAR2,
    p_incident_address   IN VARCHAR2,
    p_identity_protected IN CHAR,
    p_sector_id          IN NUMBER,
    p_latitude           IN NUMBER,
    p_longitude          IN NUMBER,
    p_demanded_amount    IN NUMBER   DEFAULT NULL,
    p_currency_id        IN NUMBER   DEFAULT NULL,
    p_payment_frequency  IN VARCHAR2 DEFAULT NULL,
    p_channel            IN VARCHAR2 DEFAULT NULL) RETURN NUMBER IS
    v_officer_station police_station.id%TYPE;
    v_sector_station  police_station.id%TYPE;
    v_inside          NUMBER;
    v_id              complaint.id%TYPE;
    v_sector_of       complaint.sector_id%TYPE;
  BEGIN
    SAVEPOINT sp_register_at;
    BEGIN
      SELECT police_station_id INTO v_officer_station FROM officer WHERE id = p_officer_id;
    EXCEPTION
      WHEN NO_DATA_FOUND THEN
        RAISE_APPLICATION_ERROR(-20001, 'officer not found: ' || p_officer_id);
    END;
    BEGIN
      SELECT police_station_id INTO v_sector_station FROM sector WHERE id = p_sector_id;
    EXCEPTION
      WHEN NO_DATA_FOUND THEN
        RAISE_APPLICATION_ERROR(-20084, 'The sector does not exist');
    END;
    IF v_sector_station <> v_officer_station THEN
      RAISE_APPLICATION_ERROR(-20084, 'The sector does not belong to the officer''s station');
    END IF;
    IF p_channel IS NOT NULL AND p_channel NOT IN ('IN_PERSON', 'PHONE', 'MESSAGING', 'SOCIAL_MEDIA') THEN
      RAISE_APPLICATION_ERROR(-20085, 'The demand channel is not valid');
    END IF;
    SELECT COUNT(*) INTO v_inside
      FROM sector
     WHERE id = p_sector_id
       AND SDO_ANYINTERACT(boundary,
             SDO_GEOMETRY(2001, 4326, SDO_POINT_TYPE(p_longitude, p_latitude, NULL), NULL, NULL)) = 'TRUE';
    IF v_inside = 0 THEN
      RAISE_APPLICATION_ERROR(-20083, 'The point is outside the chosen sector');
    END IF;
    v_id := pkg_complaint_workflow.register_complaint(
              p_modality_id        => p_modality_id,
              p_complainant_id     => p_complainant_id,
              p_officer_id         => p_officer_id,
              p_occurred_at        => p_occurred_at,
              p_description        => p_description,
              p_incident_address   => p_incident_address,
              p_identity_protected => p_identity_protected,
              p_latitude           => p_latitude,
              p_longitude          => p_longitude,
              p_demanded_amount    => p_demanded_amount,
              p_currency_id        => p_currency_id,
              p_payment_frequency  => p_payment_frequency,
              p_establishment_id   => NULL);
    -- A point on the border of two sectors may have been assigned to the other one by get_sector_for_point.
    SELECT sector_id INTO v_sector_of FROM complaint WHERE id = v_id;
    IF v_sector_of <> p_sector_id THEN
      RAISE_APPLICATION_ERROR(-20083, 'The point belongs to another sector (it is on a border)');
    END IF;
    IF p_channel IS NOT NULL THEN
      UPDATE complaint SET demand_channel = p_channel WHERE id = v_id;
    END IF;
    RETURN v_id;
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_register_at;
      RAISE;
  END register_complaint_at;

  PROCEDURE correct_complaint (p_complaint_id IN NUMBER, p_officer_id IN NUMBER,
                               p_address IN VARCHAR2, p_clarification IN VARCHAR2) IS
    v_station         police_station.id%TYPE;
    v_status          complaint_status.name%TYPE;
    v_officer_station police_station.id%TYPE;
    v_desk            NUMBER;
    v_registered_id   complaint_status.id%TYPE;
    v_clarification   VARCHAR2(4000) := TRIM(p_clarification);
    v_address         VARCHAR2(4000) := TRIM(p_address);
  BEGIN
    SAVEPOINT sp_correct;
    BEGIN
      SELECT c.police_station_id, s.name INTO v_station, v_status
        FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
       WHERE c.id = p_complaint_id;
    EXCEPTION
      WHEN NO_DATA_FOUND THEN
        RAISE_APPLICATION_ERROR(-20001, 'complaint not found: ' || p_complaint_id);
    END;
    BEGIN
      SELECT police_station_id INTO v_officer_station FROM officer WHERE id = p_officer_id;
    EXCEPTION
      WHEN NO_DATA_FOUND THEN
        RAISE_APPLICATION_ERROR(-20001, 'officer not found: ' || p_officer_id);
    END;
    SELECT COUNT(*) INTO v_desk
      FROM officer o JOIN specialty sp ON sp.id = o.specialty_id
     WHERE o.id = p_officer_id AND sp.name = 'STATION_DESK';
    IF v_desk = 0 OR v_officer_station <> v_station THEN
      RAISE_APPLICATION_ERROR(-20081,
        'Only a station desk officer of the complaint''s own station can correct it');
    END IF;
    IF v_status <> 'REGISTERED' OR NOT is_observed(p_complaint_id) THEN
      RAISE_APPLICATION_ERROR(-20080, 'The complaint is not observed: there is nothing to correct');
    END IF;
    IF v_clarification IS NULL OR LENGTH(v_clarification) < 5 OR LENGTH(v_clarification) > 280 THEN
      RAISE_APPLICATION_ERROR(-20082, 'The clarification must have between 5 and 280 characters');
    END IF;
    IF v_address IS NOT NULL AND LENGTH(v_address) > 150 THEN
      RAISE_APPLICATION_ERROR(-20082, 'The address can have up to 150 characters');
    END IF;
    SELECT id INTO v_registered_id FROM complaint_status WHERE name = 'REGISTERED';
    INSERT INTO status_history (complaint_id, complaint_status_id, officer_id, changed_at, remarks)
    VALUES (p_complaint_id, v_registered_id, p_officer_id, SYSTIMESTAMP, 'Corrected: ' || v_clarification);
    IF v_address IS NOT NULL THEN
      UPDATE complaint SET incident_address = v_address WHERE id = p_complaint_id;
    END IF;
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_correct;
      RAISE;
  END correct_complaint;

END pkg_ui_workflow;
/
SHOW ERRORS

GRANT EXECUTE ON pkg_ui_workflow TO role_station_desk;

-- ============================================================================
-- Tests. They run as SIGDAE and END WITH ROLLBACK: nothing is kept.
-- Expected: every line prints OK.
-- ============================================================================
SET SERVEROUTPUT ON
DECLARE
  v_obs        NUMBER;
  v_plain      NUMBER;
  v_before     NUMBER;
  v_after      NUMBER;
  v_id         NUMBER;
  v_ch         VARCHAR2(20);
  v_lat_a      NUMBER; v_lon_a NUMBER;
  v_lat_b      NUMBER; v_lon_b NUMBER;
  v_sector_a   NUMBER;           -- a sector of station 1 (chosen below)
  v_sector_b   NUMBER;           -- a sector of another station (chosen below)
  v_occ        TIMESTAMP := CAST(SYSTIMESTAMP AS TIMESTAMP) - INTERVAL '1' HOUR;   -- same basis as registered_at

  PROCEDURE show (p_test IN VARCHAR2, p_got IN NUMBER, p_expected IN NUMBER) IS
  BEGIN
    DBMS_OUTPUT.PUT_LINE(CASE WHEN p_got = p_expected THEN 'OK    ' ELSE 'FAIL  ' END || p_test
                         || ' (code ' || p_got || ', expected ' || p_expected || ')');
  END show;

  FUNCTION observed_total RETURN NUMBER IS
    c SYS_REFCURSOR; v_status VARCHAR2(40); v_total NUMBER; v_sort NUMBER; v_r NUMBER := -1;
  BEGIN
    c := pkg_ui_query.count_by_status_v2(1);
    LOOP
      FETCH c INTO v_status, v_total, v_sort;
      EXIT WHEN c%NOTFOUND;
      IF v_status = 'OBSERVED' THEN v_r := v_total; END IF;
    END LOOP;
    CLOSE c;
    RETURN v_r;
  END observed_total;
BEGIN
  -- One sector of station 1 and one of another station (the lowest ids of each).
  SELECT MIN(id) INTO v_sector_a FROM sector WHERE police_station_id = 1;
  SELECT MIN(id) INTO v_sector_b FROM sector WHERE police_station_id <> 1;
  -- Center of each sector from its minimum bounding rectangle: SDO_MIN_MBR_ORDINATE and SDO_MAX_MBR_ORDINATE give
  -- the lowest and highest longitude (dimension 1) and latitude (dimension 2) whether the boundary is stored as an
  -- optimized rectangle (script 08) or as a polygon, so the center never falls on the border. (A varray subscript
  -- such as SDO_ORDINATES(n) is not allowed inside a SELECT.)
  SELECT (SDO_GEOM.SDO_MIN_MBR_ORDINATE(boundary, 1) + SDO_GEOM.SDO_MAX_MBR_ORDINATE(boundary, 1)) / 2,
         (SDO_GEOM.SDO_MIN_MBR_ORDINATE(boundary, 2) + SDO_GEOM.SDO_MAX_MBR_ORDINATE(boundary, 2)) / 2
    INTO v_lon_a, v_lat_a FROM sector WHERE id = v_sector_a;
  SELECT (SDO_GEOM.SDO_MIN_MBR_ORDINATE(boundary, 1) + SDO_GEOM.SDO_MAX_MBR_ORDINATE(boundary, 1)) / 2,
         (SDO_GEOM.SDO_MIN_MBR_ORDINATE(boundary, 2) + SDO_GEOM.SDO_MAX_MBR_ORDINATE(boundary, 2)) / 2
    INTO v_lon_b, v_lat_b FROM sector WHERE id = v_sector_b;
  DBMS_OUTPUT.PUT_LINE('sector A ' || v_sector_a || ' (' || v_lat_a || ', ' || v_lon_a || '), sector B ' || v_sector_b
                       || ' (' || v_lat_b || ', ' || v_lon_b || ')');

  -- an observed and a never observed REGISTERED complaint of station 1
  SELECT MIN(c.id) INTO v_obs
    FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
   WHERE c.police_station_id = 1 AND s.name = 'REGISTERED'
     AND (SELECT COUNT(*) FROM status_history h WHERE h.complaint_id = c.id) > 1
     AND NOT EXISTS (SELECT 1 FROM status_history h2 WHERE h2.complaint_id = c.id
                        AND h2.id = (SELECT MAX(h3.id) FROM status_history h3 WHERE h3.complaint_id = c.id)
                        AND h2.remarks LIKE 'Corrected: %');
  SELECT MIN(c.id) INTO v_plain
    FROM complaint c JOIN complaint_status s ON s.id = c.complaint_status_id
   WHERE c.police_station_id = 1 AND s.name = 'REGISTERED'
     AND (SELECT COUNT(*) FROM status_history h WHERE h.complaint_id = c.id) = 1;
  DBMS_OUTPUT.PUT_LINE('observed complaint: ' || v_obs || ', not observed: ' || v_plain);

  -- register_complaint_at
  v_id := pkg_ui_workflow.register_complaint_at(1, NULL, 655, v_occ, 'Prueba del registro con mapa', 'Jr. Cusco 100, Cercado de Lima',
                                                'N', v_sector_a, v_lat_a, v_lon_a, NULL, NULL, NULL, 'PHONE');
  SELECT sector_id, demand_channel INTO v_after, v_ch FROM complaint WHERE id = v_id;
  show('register_complaint_at: sector kept', v_after, v_sector_a);
  show('register_complaint_at: channel stored', CASE WHEN v_ch = 'PHONE' THEN 1 ELSE 0 END, 1);

  BEGIN
    v_id := pkg_ui_workflow.register_complaint_at(1, NULL, 655, v_occ, 'Otra prueba', 'Jr. Cusco 101', 'N',
                                                  v_sector_b, v_lat_b, v_lon_b);
    show('sector of another station', 0, -20084);
  EXCEPTION WHEN OTHERS THEN show('sector of another station', SQLCODE, -20084);
  END;
  BEGIN
    v_id := pkg_ui_workflow.register_complaint_at(1, NULL, 655, v_occ, 'Otra prueba', 'Jr. Cusco 102', 'N',
                                                  v_sector_a, v_lat_b, v_lon_b);
    show('point outside the chosen sector', 0, -20083);
  EXCEPTION WHEN OTHERS THEN show('point outside the chosen sector', SQLCODE, -20083);
  END;
  BEGIN
    v_id := pkg_ui_workflow.register_complaint_at(1, NULL, 655, v_occ, 'Otra prueba', 'Jr. Cusco 103', 'N',
                                                  v_sector_a, v_lat_a, v_lon_a, NULL, NULL, NULL, 'FAX');
    show('invalid channel', 0, -20085);
  EXCEPTION WHEN OTHERS THEN show('invalid channel', SQLCODE, -20085);
  END;

  -- correct_complaint
  v_before := observed_total;
  pkg_ui_workflow.correct_complaint(v_obs, 655, 'Jr. Ayacucho 340, Cercado de Lima', 'Se agregó la dirección exacta y la fecha.');
  v_after := observed_total;
  show('correct: the observed total drops by one', v_before - v_after, 1);
  BEGIN
    pkg_ui_workflow.correct_complaint(v_obs, 655, NULL, 'Segunda corrección');
    show('correct again (no longer observed)', 0, -20080);
  EXCEPTION WHEN OTHERS THEN show('correct again (no longer observed)', SQLCODE, -20080);
  END;
  BEGIN
    pkg_ui_workflow.correct_complaint(v_plain, 655, NULL, 'No estaba observada');
    show('correct a complaint that was never observed', 0, -20080);
  EXCEPTION WHEN OTHERS THEN show('correct a complaint that was never observed', SQLCODE, -20080);
  END;
  BEGIN
    pkg_ui_workflow.correct_complaint(v_obs, 1, NULL, 'El comisario no corrige');
    show('commander cannot correct', 0, -20081);
  EXCEPTION WHEN OTHERS THEN show('commander cannot correct', SQLCODE, -20081);
  END;
END;
/
ROLLBACK;
