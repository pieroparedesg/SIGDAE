-- 12_packages_fix.sql (copy of 12_packages.sql)
-- Same as 12_packages.sql except register_complaint and observe_complaint: get_status_id is a private function
-- and cannot be called inside a SQL statement (PLS-00231), so its result is read into a local variable first.
-- 12_packages.sql
-- Run as SIGDAE after the load. Eight packages. Maintenance packages first, then business processes.
-- Procedures do not commit. The caller decides COMMIT or ROLLBACK.
-- Error codes: -20001 row not found, -20002 row still referenced.
SET ECHO ON

-- ============================================================================
-- Maintenance packages
-- ============================================================================
CREATE OR REPLACE PACKAGE pkg_geography_mgmt AS
  PROCEDURE add_zone (p_name IN zone.name%TYPE,
    p_id OUT zone.id%TYPE);
  PROCEDURE modify_zone (p_id IN zone.id%TYPE,
    p_name IN zone.name%TYPE);
  PROCEDURE remove_zone (p_id IN zone.id%TYPE);
  PROCEDURE add_police_division (p_zone_id IN police_division.zone_id%TYPE,
    p_name IN police_division.name%TYPE,
    p_headquarters IN police_division.headquarters%TYPE,
    p_id OUT police_division.id%TYPE);
  PROCEDURE modify_police_division (p_id IN police_division.id%TYPE,
    p_zone_id IN police_division.zone_id%TYPE,
    p_name IN police_division.name%TYPE,
    p_headquarters IN police_division.headquarters%TYPE);
  PROCEDURE remove_police_division (p_id IN police_division.id%TYPE);
  PROCEDURE add_police_station (p_police_division_id IN police_station.police_division_id%TYPE,
    p_name IN police_station.name%TYPE,
    p_address IN police_station.address%TYPE,
    p_phone IN police_station.phone%TYPE,
    p_id OUT police_station.id%TYPE);
  PROCEDURE modify_police_station (p_id IN police_station.id%TYPE,
    p_police_division_id IN police_station.police_division_id%TYPE,
    p_name IN police_station.name%TYPE,
    p_address IN police_station.address%TYPE,
    p_phone IN police_station.phone%TYPE);
  PROCEDURE remove_police_station (p_id IN police_station.id%TYPE);
  PROCEDURE add_sector (p_police_station_id IN sector.police_station_id%TYPE,
    p_name IN sector.name%TYPE,
    p_description IN sector.description%TYPE,
    p_boundary IN sector.boundary%TYPE,
    p_id OUT sector.id%TYPE);
  PROCEDURE modify_sector (p_id IN sector.id%TYPE,
    p_police_station_id IN sector.police_station_id%TYPE,
    p_name IN sector.name%TYPE,
    p_description IN sector.description%TYPE,
    p_boundary IN sector.boundary%TYPE);
  PROCEDURE remove_sector (p_id IN sector.id%TYPE);
  PROCEDURE add_neighborhood_board (p_sector_id IN neighborhood_board.sector_id%TYPE,
    p_name IN neighborhood_board.name%TYPE,
    p_president IN neighborhood_board.president%TYPE,
    p_phone IN neighborhood_board.phone%TYPE,
    p_registered_on IN neighborhood_board.registered_on%TYPE,
    p_id OUT neighborhood_board.id%TYPE);
  PROCEDURE modify_neighborhood_board (p_id IN neighborhood_board.id%TYPE,
    p_sector_id IN neighborhood_board.sector_id%TYPE,
    p_name IN neighborhood_board.name%TYPE,
    p_president IN neighborhood_board.president%TYPE,
    p_phone IN neighborhood_board.phone%TYPE,
    p_registered_on IN neighborhood_board.registered_on%TYPE);
  PROCEDURE remove_neighborhood_board (p_id IN neighborhood_board.id%TYPE);
  PROCEDURE add_channel (p_neighborhood_board_id IN communication_channel.neighborhood_board_id%TYPE,
    p_channel_type IN communication_channel.channel_type%TYPE,
    p_contact IN communication_channel.contact%TYPE,
    p_id OUT communication_channel.id%TYPE);
  PROCEDURE modify_channel (p_id IN communication_channel.id%TYPE,
    p_neighborhood_board_id IN communication_channel.neighborhood_board_id%TYPE,
    p_channel_type IN communication_channel.channel_type%TYPE,
    p_contact IN communication_channel.contact%TYPE);
  PROCEDURE remove_channel (p_id IN communication_channel.id%TYPE);
END pkg_geography_mgmt;
/

CREATE OR REPLACE PACKAGE BODY pkg_geography_mgmt AS
  e_child_found EXCEPTION;
  PRAGMA EXCEPTION_INIT(e_child_found, -2292);

  PROCEDURE add_zone (p_name IN zone.name%TYPE,
    p_id OUT zone.id%TYPE) IS
  BEGIN
    INSERT INTO zone (name)
    VALUES (p_name)
    RETURNING id INTO p_id;
  END add_zone;

  PROCEDURE modify_zone (p_id IN zone.id%TYPE,
    p_name IN zone.name%TYPE) IS
  BEGIN
    UPDATE zone
       SET name = p_name
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'zone not found: ' || p_id);
    END IF;
  END modify_zone;

  PROCEDURE remove_zone (p_id IN zone.id%TYPE) IS
  BEGIN
    DELETE FROM zone WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'zone not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'zone ' || p_id || ' is still referenced by other rows');
  END remove_zone;

  PROCEDURE add_police_division (p_zone_id IN police_division.zone_id%TYPE,
    p_name IN police_division.name%TYPE,
    p_headquarters IN police_division.headquarters%TYPE,
    p_id OUT police_division.id%TYPE) IS
  BEGIN
    INSERT INTO police_division (zone_id, name, headquarters)
    VALUES (p_zone_id, p_name, p_headquarters)
    RETURNING id INTO p_id;
  END add_police_division;

  PROCEDURE modify_police_division (p_id IN police_division.id%TYPE,
    p_zone_id IN police_division.zone_id%TYPE,
    p_name IN police_division.name%TYPE,
    p_headquarters IN police_division.headquarters%TYPE) IS
  BEGIN
    UPDATE police_division
       SET zone_id = p_zone_id,
           name = p_name,
           headquarters = p_headquarters
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'police_division not found: ' || p_id);
    END IF;
  END modify_police_division;

  PROCEDURE remove_police_division (p_id IN police_division.id%TYPE) IS
  BEGIN
    DELETE FROM police_division WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'police_division not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'police_division ' || p_id || ' is still referenced by other rows');
  END remove_police_division;

  PROCEDURE add_police_station (p_police_division_id IN police_station.police_division_id%TYPE,
    p_name IN police_station.name%TYPE,
    p_address IN police_station.address%TYPE,
    p_phone IN police_station.phone%TYPE,
    p_id OUT police_station.id%TYPE) IS
  BEGIN
    INSERT INTO police_station (police_division_id, name, address, phone)
    VALUES (p_police_division_id, p_name, p_address, p_phone)
    RETURNING id INTO p_id;
  END add_police_station;

  PROCEDURE modify_police_station (p_id IN police_station.id%TYPE,
    p_police_division_id IN police_station.police_division_id%TYPE,
    p_name IN police_station.name%TYPE,
    p_address IN police_station.address%TYPE,
    p_phone IN police_station.phone%TYPE) IS
  BEGIN
    UPDATE police_station
       SET police_division_id = p_police_division_id,
           name = p_name,
           address = p_address,
           phone = p_phone
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'police_station not found: ' || p_id);
    END IF;
  END modify_police_station;

  PROCEDURE remove_police_station (p_id IN police_station.id%TYPE) IS
  BEGIN
    DELETE FROM police_station WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'police_station not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'police_station ' || p_id || ' is still referenced by other rows');
  END remove_police_station;

  PROCEDURE add_sector (p_police_station_id IN sector.police_station_id%TYPE,
    p_name IN sector.name%TYPE,
    p_description IN sector.description%TYPE,
    p_boundary IN sector.boundary%TYPE,
    p_id OUT sector.id%TYPE) IS
  BEGIN
    INSERT INTO sector (police_station_id, name, description, boundary)
    VALUES (p_police_station_id, p_name, p_description, p_boundary)
    RETURNING id INTO p_id;
  END add_sector;

  PROCEDURE modify_sector (p_id IN sector.id%TYPE,
    p_police_station_id IN sector.police_station_id%TYPE,
    p_name IN sector.name%TYPE,
    p_description IN sector.description%TYPE,
    p_boundary IN sector.boundary%TYPE) IS
  BEGIN
    UPDATE sector
       SET police_station_id = p_police_station_id,
           name = p_name,
           description = p_description,
           boundary = p_boundary
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'sector not found: ' || p_id);
    END IF;
  END modify_sector;

  PROCEDURE remove_sector (p_id IN sector.id%TYPE) IS
  BEGIN
    DELETE FROM sector WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'sector not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'sector ' || p_id || ' is still referenced by other rows');
  END remove_sector;

  PROCEDURE add_neighborhood_board (p_sector_id IN neighborhood_board.sector_id%TYPE,
    p_name IN neighborhood_board.name%TYPE,
    p_president IN neighborhood_board.president%TYPE,
    p_phone IN neighborhood_board.phone%TYPE,
    p_registered_on IN neighborhood_board.registered_on%TYPE,
    p_id OUT neighborhood_board.id%TYPE) IS
  BEGIN
    INSERT INTO neighborhood_board (sector_id, name, president, phone, registered_on)
    VALUES (p_sector_id, p_name, p_president, p_phone, p_registered_on)
    RETURNING id INTO p_id;
  END add_neighborhood_board;

  PROCEDURE modify_neighborhood_board (p_id IN neighborhood_board.id%TYPE,
    p_sector_id IN neighborhood_board.sector_id%TYPE,
    p_name IN neighborhood_board.name%TYPE,
    p_president IN neighborhood_board.president%TYPE,
    p_phone IN neighborhood_board.phone%TYPE,
    p_registered_on IN neighborhood_board.registered_on%TYPE) IS
  BEGIN
    UPDATE neighborhood_board
       SET sector_id = p_sector_id,
           name = p_name,
           president = p_president,
           phone = p_phone,
           registered_on = p_registered_on
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'neighborhood_board not found: ' || p_id);
    END IF;
  END modify_neighborhood_board;

  PROCEDURE remove_neighborhood_board (p_id IN neighborhood_board.id%TYPE) IS
  BEGIN
    DELETE FROM neighborhood_board WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'neighborhood_board not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'neighborhood_board ' || p_id || ' is still referenced by other rows');
  END remove_neighborhood_board;

  PROCEDURE add_channel (p_neighborhood_board_id IN communication_channel.neighborhood_board_id%TYPE,
    p_channel_type IN communication_channel.channel_type%TYPE,
    p_contact IN communication_channel.contact%TYPE,
    p_id OUT communication_channel.id%TYPE) IS
  BEGIN
    INSERT INTO communication_channel (neighborhood_board_id, channel_type, contact)
    VALUES (p_neighborhood_board_id, p_channel_type, p_contact)
    RETURNING id INTO p_id;
  END add_channel;

  PROCEDURE modify_channel (p_id IN communication_channel.id%TYPE,
    p_neighborhood_board_id IN communication_channel.neighborhood_board_id%TYPE,
    p_channel_type IN communication_channel.channel_type%TYPE,
    p_contact IN communication_channel.contact%TYPE) IS
  BEGIN
    UPDATE communication_channel
       SET neighborhood_board_id = p_neighborhood_board_id,
           channel_type = p_channel_type,
           contact = p_contact
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'communication_channel not found: ' || p_id);
    END IF;
  END modify_channel;

  PROCEDURE remove_channel (p_id IN communication_channel.id%TYPE) IS
  BEGIN
    DELETE FROM communication_channel WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'communication_channel not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'communication_channel ' || p_id || ' is still referenced by other rows');
  END remove_channel;
END pkg_geography_mgmt;
/

CREATE OR REPLACE PACKAGE pkg_personnel_mgmt AS
  PROCEDURE add_police_rank (p_name IN police_rank.name%TYPE,
    p_id OUT police_rank.id%TYPE);
  PROCEDURE modify_police_rank (p_id IN police_rank.id%TYPE,
    p_name IN police_rank.name%TYPE);
  PROCEDURE remove_police_rank (p_id IN police_rank.id%TYPE);
  PROCEDURE add_specialty (p_name IN specialty.name%TYPE,
    p_id OUT specialty.id%TYPE);
  PROCEDURE modify_specialty (p_id IN specialty.id%TYPE,
    p_name IN specialty.name%TYPE);
  PROCEDURE remove_specialty (p_id IN specialty.id%TYPE);
  PROCEDURE add_officer (p_police_station_id IN officer.police_station_id%TYPE,
    p_police_rank_id IN officer.police_rank_id%TYPE,
    p_specialty_id IN officer.specialty_id%TYPE,
    p_supervisor_id IN officer.supervisor_id%TYPE,
    p_cip IN officer.cip%TYPE,
    p_first_name IN officer.first_name%TYPE,
    p_last_name IN officer.last_name%TYPE,
    p_status IN officer.status%TYPE,
    p_id OUT officer.id%TYPE);
  PROCEDURE modify_officer (p_id IN officer.id%TYPE,
    p_police_station_id IN officer.police_station_id%TYPE,
    p_police_rank_id IN officer.police_rank_id%TYPE,
    p_specialty_id IN officer.specialty_id%TYPE,
    p_supervisor_id IN officer.supervisor_id%TYPE,
    p_cip IN officer.cip%TYPE,
    p_first_name IN officer.first_name%TYPE,
    p_last_name IN officer.last_name%TYPE,
    p_status IN officer.status%TYPE);
  PROCEDURE remove_officer (p_id IN officer.id%TYPE);
END pkg_personnel_mgmt;
/

CREATE OR REPLACE PACKAGE BODY pkg_personnel_mgmt AS
  e_child_found EXCEPTION;
  PRAGMA EXCEPTION_INIT(e_child_found, -2292);

  PROCEDURE add_police_rank (p_name IN police_rank.name%TYPE,
    p_id OUT police_rank.id%TYPE) IS
  BEGIN
    INSERT INTO police_rank (name)
    VALUES (p_name)
    RETURNING id INTO p_id;
  END add_police_rank;

  PROCEDURE modify_police_rank (p_id IN police_rank.id%TYPE,
    p_name IN police_rank.name%TYPE) IS
  BEGIN
    UPDATE police_rank
       SET name = p_name
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'police_rank not found: ' || p_id);
    END IF;
  END modify_police_rank;

  PROCEDURE remove_police_rank (p_id IN police_rank.id%TYPE) IS
  BEGIN
    DELETE FROM police_rank WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'police_rank not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'police_rank ' || p_id || ' is still referenced by other rows');
  END remove_police_rank;

  PROCEDURE add_specialty (p_name IN specialty.name%TYPE,
    p_id OUT specialty.id%TYPE) IS
  BEGIN
    INSERT INTO specialty (name)
    VALUES (p_name)
    RETURNING id INTO p_id;
  END add_specialty;

  PROCEDURE modify_specialty (p_id IN specialty.id%TYPE,
    p_name IN specialty.name%TYPE) IS
  BEGIN
    UPDATE specialty
       SET name = p_name
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'specialty not found: ' || p_id);
    END IF;
  END modify_specialty;

  PROCEDURE remove_specialty (p_id IN specialty.id%TYPE) IS
  BEGIN
    DELETE FROM specialty WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'specialty not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'specialty ' || p_id || ' is still referenced by other rows');
  END remove_specialty;

  PROCEDURE add_officer (p_police_station_id IN officer.police_station_id%TYPE,
    p_police_rank_id IN officer.police_rank_id%TYPE,
    p_specialty_id IN officer.specialty_id%TYPE,
    p_supervisor_id IN officer.supervisor_id%TYPE,
    p_cip IN officer.cip%TYPE,
    p_first_name IN officer.first_name%TYPE,
    p_last_name IN officer.last_name%TYPE,
    p_status IN officer.status%TYPE,
    p_id OUT officer.id%TYPE) IS
  BEGIN
    INSERT INTO officer (police_station_id, police_rank_id, specialty_id, supervisor_id, cip, first_name, last_name, status)
    VALUES (p_police_station_id, p_police_rank_id, p_specialty_id, p_supervisor_id, p_cip, p_first_name, p_last_name, p_status)
    RETURNING id INTO p_id;
  END add_officer;

  PROCEDURE modify_officer (p_id IN officer.id%TYPE,
    p_police_station_id IN officer.police_station_id%TYPE,
    p_police_rank_id IN officer.police_rank_id%TYPE,
    p_specialty_id IN officer.specialty_id%TYPE,
    p_supervisor_id IN officer.supervisor_id%TYPE,
    p_cip IN officer.cip%TYPE,
    p_first_name IN officer.first_name%TYPE,
    p_last_name IN officer.last_name%TYPE,
    p_status IN officer.status%TYPE) IS
  BEGIN
    UPDATE officer
       SET police_station_id = p_police_station_id,
           police_rank_id = p_police_rank_id,
           specialty_id = p_specialty_id,
           supervisor_id = p_supervisor_id,
           cip = p_cip,
           first_name = p_first_name,
           last_name = p_last_name,
           status = p_status
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'officer not found: ' || p_id);
    END IF;
  END modify_officer;

  PROCEDURE remove_officer (p_id IN officer.id%TYPE) IS
  BEGIN
    DELETE FROM officer WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'officer not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'officer ' || p_id || ' is still referenced by other rows');
  END remove_officer;
END pkg_personnel_mgmt;
/

CREATE OR REPLACE PACKAGE pkg_catalog_mgmt AS
  PROCEDURE add_extortion_modality (p_name IN extortion_modality.name%TYPE,
    p_id OUT extortion_modality.id%TYPE);
  PROCEDURE modify_extortion_modality (p_id IN extortion_modality.id%TYPE,
    p_name IN extortion_modality.name%TYPE);
  PROCEDURE remove_extortion_modality (p_id IN extortion_modality.id%TYPE);
  PROCEDURE add_complaint_status (p_name IN complaint_status.name%TYPE,
    p_id OUT complaint_status.id%TYPE);
  PROCEDURE modify_complaint_status (p_id IN complaint_status.id%TYPE,
    p_name IN complaint_status.name%TYPE);
  PROCEDURE remove_complaint_status (p_id IN complaint_status.id%TYPE);
  PROCEDURE add_currency (p_code IN currency.code%TYPE,
    p_symbol IN currency.symbol%TYPE,
    p_id OUT currency.id%TYPE);
  PROCEDURE modify_currency (p_id IN currency.id%TYPE,
    p_code IN currency.code%TYPE,
    p_symbol IN currency.symbol%TYPE);
  PROCEDURE remove_currency (p_id IN currency.id%TYPE);
  PROCEDURE add_prosecutor_office (p_name IN prosecutor_office.name%TYPE,
    p_id OUT prosecutor_office.id%TYPE);
  PROCEDURE modify_prosecutor_office (p_id IN prosecutor_office.id%TYPE,
    p_name IN prosecutor_office.name%TYPE);
  PROCEDURE remove_prosecutor_office (p_id IN prosecutor_office.id%TYPE);
  PROCEDURE add_establishment (p_name IN affected_establishment.name%TYPE,
    p_establishment_type IN affected_establishment.establishment_type%TYPE,
    p_address IN affected_establishment.address%TYPE,
    p_id OUT affected_establishment.id%TYPE);
  PROCEDURE modify_establishment (p_id IN affected_establishment.id%TYPE,
    p_name IN affected_establishment.name%TYPE,
    p_establishment_type IN affected_establishment.establishment_type%TYPE,
    p_address IN affected_establishment.address%TYPE);
  PROCEDURE remove_establishment (p_id IN affected_establishment.id%TYPE);
  PROCEDURE add_extortionist (p_alias IN extortionist.alias%TYPE,
    p_description IN extortionist.description%TYPE,
    p_id OUT extortionist.id%TYPE);
  PROCEDURE modify_extortionist (p_id IN extortionist.id%TYPE,
    p_alias IN extortionist.alias%TYPE,
    p_description IN extortionist.description%TYPE);
  PROCEDURE remove_extortionist (p_id IN extortionist.id%TYPE);
END pkg_catalog_mgmt;
/

CREATE OR REPLACE PACKAGE BODY pkg_catalog_mgmt AS
  e_child_found EXCEPTION;
  PRAGMA EXCEPTION_INIT(e_child_found, -2292);

  PROCEDURE add_extortion_modality (p_name IN extortion_modality.name%TYPE,
    p_id OUT extortion_modality.id%TYPE) IS
  BEGIN
    INSERT INTO extortion_modality (name)
    VALUES (p_name)
    RETURNING id INTO p_id;
  END add_extortion_modality;

  PROCEDURE modify_extortion_modality (p_id IN extortion_modality.id%TYPE,
    p_name IN extortion_modality.name%TYPE) IS
  BEGIN
    UPDATE extortion_modality
       SET name = p_name
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'extortion_modality not found: ' || p_id);
    END IF;
  END modify_extortion_modality;

  PROCEDURE remove_extortion_modality (p_id IN extortion_modality.id%TYPE) IS
  BEGIN
    DELETE FROM extortion_modality WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'extortion_modality not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'extortion_modality ' || p_id || ' is still referenced by other rows');
  END remove_extortion_modality;

  PROCEDURE add_complaint_status (p_name IN complaint_status.name%TYPE,
    p_id OUT complaint_status.id%TYPE) IS
  BEGIN
    INSERT INTO complaint_status (name)
    VALUES (p_name)
    RETURNING id INTO p_id;
  END add_complaint_status;

  PROCEDURE modify_complaint_status (p_id IN complaint_status.id%TYPE,
    p_name IN complaint_status.name%TYPE) IS
  BEGIN
    UPDATE complaint_status
       SET name = p_name
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint_status not found: ' || p_id);
    END IF;
  END modify_complaint_status;

  PROCEDURE remove_complaint_status (p_id IN complaint_status.id%TYPE) IS
  BEGIN
    DELETE FROM complaint_status WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint_status not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'complaint_status ' || p_id || ' is still referenced by other rows');
  END remove_complaint_status;

  PROCEDURE add_currency (p_code IN currency.code%TYPE,
    p_symbol IN currency.symbol%TYPE,
    p_id OUT currency.id%TYPE) IS
  BEGIN
    INSERT INTO currency (code, symbol)
    VALUES (p_code, p_symbol)
    RETURNING id INTO p_id;
  END add_currency;

  PROCEDURE modify_currency (p_id IN currency.id%TYPE,
    p_code IN currency.code%TYPE,
    p_symbol IN currency.symbol%TYPE) IS
  BEGIN
    UPDATE currency
       SET code = p_code,
           symbol = p_symbol
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'currency not found: ' || p_id);
    END IF;
  END modify_currency;

  PROCEDURE remove_currency (p_id IN currency.id%TYPE) IS
  BEGIN
    DELETE FROM currency WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'currency not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'currency ' || p_id || ' is still referenced by other rows');
  END remove_currency;

  PROCEDURE add_prosecutor_office (p_name IN prosecutor_office.name%TYPE,
    p_id OUT prosecutor_office.id%TYPE) IS
  BEGIN
    INSERT INTO prosecutor_office (name)
    VALUES (p_name)
    RETURNING id INTO p_id;
  END add_prosecutor_office;

  PROCEDURE modify_prosecutor_office (p_id IN prosecutor_office.id%TYPE,
    p_name IN prosecutor_office.name%TYPE) IS
  BEGIN
    UPDATE prosecutor_office
       SET name = p_name
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'prosecutor_office not found: ' || p_id);
    END IF;
  END modify_prosecutor_office;

  PROCEDURE remove_prosecutor_office (p_id IN prosecutor_office.id%TYPE) IS
  BEGIN
    DELETE FROM prosecutor_office WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'prosecutor_office not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'prosecutor_office ' || p_id || ' is still referenced by other rows');
  END remove_prosecutor_office;

  PROCEDURE add_establishment (p_name IN affected_establishment.name%TYPE,
    p_establishment_type IN affected_establishment.establishment_type%TYPE,
    p_address IN affected_establishment.address%TYPE,
    p_id OUT affected_establishment.id%TYPE) IS
  BEGIN
    INSERT INTO affected_establishment (name, establishment_type, address)
    VALUES (p_name, p_establishment_type, p_address)
    RETURNING id INTO p_id;
  END add_establishment;

  PROCEDURE modify_establishment (p_id IN affected_establishment.id%TYPE,
    p_name IN affected_establishment.name%TYPE,
    p_establishment_type IN affected_establishment.establishment_type%TYPE,
    p_address IN affected_establishment.address%TYPE) IS
  BEGIN
    UPDATE affected_establishment
       SET name = p_name,
           establishment_type = p_establishment_type,
           address = p_address
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'affected_establishment not found: ' || p_id);
    END IF;
  END modify_establishment;

  PROCEDURE remove_establishment (p_id IN affected_establishment.id%TYPE) IS
  BEGIN
    DELETE FROM affected_establishment WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'affected_establishment not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'affected_establishment ' || p_id || ' is still referenced by other rows');
  END remove_establishment;

  PROCEDURE add_extortionist (p_alias IN extortionist.alias%TYPE,
    p_description IN extortionist.description%TYPE,
    p_id OUT extortionist.id%TYPE) IS
  BEGIN
    INSERT INTO extortionist (alias, description)
    VALUES (p_alias, p_description)
    RETURNING id INTO p_id;
  END add_extortionist;

  PROCEDURE modify_extortionist (p_id IN extortionist.id%TYPE,
    p_alias IN extortionist.alias%TYPE,
    p_description IN extortionist.description%TYPE) IS
  BEGIN
    UPDATE extortionist
       SET alias = p_alias,
           description = p_description
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'extortionist not found: ' || p_id);
    END IF;
  END modify_extortionist;

  PROCEDURE remove_extortionist (p_id IN extortionist.id%TYPE) IS
  BEGIN
    DELETE FROM extortionist WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'extortionist not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'extortionist ' || p_id || ' is still referenced by other rows');
  END remove_extortionist;
END pkg_catalog_mgmt;
/

CREATE OR REPLACE PACKAGE pkg_complaint_mgmt AS
  PROCEDURE add_complainant (p_first_name IN complainant.first_name%TYPE,
    p_last_name IN complainant.last_name%TYPE,
    p_national_id IN complainant.national_id%TYPE,
    p_phone IN complainant.phone%TYPE,
    p_id OUT complainant.id%TYPE);
  PROCEDURE modify_complainant (p_id IN complainant.id%TYPE,
    p_first_name IN complainant.first_name%TYPE,
    p_last_name IN complainant.last_name%TYPE,
    p_national_id IN complainant.national_id%TYPE,
    p_phone IN complainant.phone%TYPE);
  PROCEDURE remove_complainant (p_id IN complainant.id%TYPE);
  PROCEDURE add_alert (p_complaint_id IN alert.complaint_id%TYPE,
    p_neighborhood_board_id IN alert.neighborhood_board_id%TYPE,
    p_created_at IN alert.created_at%TYPE,
    p_message IN alert.message%TYPE,
    p_id OUT alert.id%TYPE);
  PROCEDURE modify_alert (p_id IN alert.id%TYPE,
    p_complaint_id IN alert.complaint_id%TYPE,
    p_neighborhood_board_id IN alert.neighborhood_board_id%TYPE,
    p_created_at IN alert.created_at%TYPE,
    p_message IN alert.message%TYPE);
  PROCEDURE remove_alert (p_id IN alert.id%TYPE);
  PROCEDURE add_evidence (p_complaint_id IN evidence.complaint_id%TYPE,
    p_officer_id IN evidence.officer_id%TYPE,
    p_intervention_id IN evidence.intervention_id%TYPE,
    p_evidence_type IN evidence.evidence_type%TYPE,
    p_uploaded_at IN evidence.uploaded_at%TYPE,
    p_file_path IN evidence.file_path%TYPE,
    p_id OUT evidence.id%TYPE);
  PROCEDURE modify_evidence (p_id IN evidence.id%TYPE,
    p_complaint_id IN evidence.complaint_id%TYPE,
    p_officer_id IN evidence.officer_id%TYPE,
    p_intervention_id IN evidence.intervention_id%TYPE,
    p_evidence_type IN evidence.evidence_type%TYPE,
    p_uploaded_at IN evidence.uploaded_at%TYPE,
    p_file_path IN evidence.file_path%TYPE);
  PROCEDURE remove_evidence (p_id IN evidence.id%TYPE);
  PROCEDURE link_extortionist (p_complaint_id IN complaint_extortionist.complaint_id%TYPE,
    p_extortionist_id IN complaint_extortionist.extortionist_id%TYPE);
  PROCEDURE unlink_extortionist (p_complaint_id IN complaint_extortionist.complaint_id%TYPE,
    p_extortionist_id IN complaint_extortionist.extortionist_id%TYPE);
END pkg_complaint_mgmt;
/

CREATE OR REPLACE PACKAGE BODY pkg_complaint_mgmt AS
  e_child_found EXCEPTION;
  PRAGMA EXCEPTION_INIT(e_child_found, -2292);

  PROCEDURE add_complainant (p_first_name IN complainant.first_name%TYPE,
    p_last_name IN complainant.last_name%TYPE,
    p_national_id IN complainant.national_id%TYPE,
    p_phone IN complainant.phone%TYPE,
    p_id OUT complainant.id%TYPE) IS
  BEGIN
    INSERT INTO complainant (first_name, last_name, national_id, phone)
    VALUES (p_first_name, p_last_name, p_national_id, p_phone)
    RETURNING id INTO p_id;
  END add_complainant;

  PROCEDURE modify_complainant (p_id IN complainant.id%TYPE,
    p_first_name IN complainant.first_name%TYPE,
    p_last_name IN complainant.last_name%TYPE,
    p_national_id IN complainant.national_id%TYPE,
    p_phone IN complainant.phone%TYPE) IS
  BEGIN
    UPDATE complainant
       SET first_name = p_first_name,
           last_name = p_last_name,
           national_id = p_national_id,
           phone = p_phone
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'complainant not found: ' || p_id);
    END IF;
  END modify_complainant;

  PROCEDURE remove_complainant (p_id IN complainant.id%TYPE) IS
  BEGIN
    DELETE FROM complainant WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'complainant not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'complainant ' || p_id || ' is still referenced by other rows');
  END remove_complainant;

  PROCEDURE add_alert (p_complaint_id IN alert.complaint_id%TYPE,
    p_neighborhood_board_id IN alert.neighborhood_board_id%TYPE,
    p_created_at IN alert.created_at%TYPE,
    p_message IN alert.message%TYPE,
    p_id OUT alert.id%TYPE) IS
  BEGIN
    INSERT INTO alert (complaint_id, neighborhood_board_id, created_at, message)
    VALUES (p_complaint_id, p_neighborhood_board_id, p_created_at, p_message)
    RETURNING id INTO p_id;
  END add_alert;

  PROCEDURE modify_alert (p_id IN alert.id%TYPE,
    p_complaint_id IN alert.complaint_id%TYPE,
    p_neighborhood_board_id IN alert.neighborhood_board_id%TYPE,
    p_created_at IN alert.created_at%TYPE,
    p_message IN alert.message%TYPE) IS
  BEGIN
    UPDATE alert
       SET complaint_id = p_complaint_id,
           neighborhood_board_id = p_neighborhood_board_id,
           created_at = p_created_at,
           message = p_message
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'alert not found: ' || p_id);
    END IF;
  END modify_alert;

  PROCEDURE remove_alert (p_id IN alert.id%TYPE) IS
  BEGIN
    DELETE FROM alert WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'alert not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'alert ' || p_id || ' is still referenced by other rows');
  END remove_alert;

  PROCEDURE add_evidence (p_complaint_id IN evidence.complaint_id%TYPE,
    p_officer_id IN evidence.officer_id%TYPE,
    p_intervention_id IN evidence.intervention_id%TYPE,
    p_evidence_type IN evidence.evidence_type%TYPE,
    p_uploaded_at IN evidence.uploaded_at%TYPE,
    p_file_path IN evidence.file_path%TYPE,
    p_id OUT evidence.id%TYPE) IS
  BEGIN
    INSERT INTO evidence (complaint_id, officer_id, intervention_id, evidence_type, uploaded_at, file_path)
    VALUES (p_complaint_id, p_officer_id, p_intervention_id, p_evidence_type, p_uploaded_at, p_file_path)
    RETURNING id INTO p_id;
  END add_evidence;

  PROCEDURE modify_evidence (p_id IN evidence.id%TYPE,
    p_complaint_id IN evidence.complaint_id%TYPE,
    p_officer_id IN evidence.officer_id%TYPE,
    p_intervention_id IN evidence.intervention_id%TYPE,
    p_evidence_type IN evidence.evidence_type%TYPE,
    p_uploaded_at IN evidence.uploaded_at%TYPE,
    p_file_path IN evidence.file_path%TYPE) IS
  BEGIN
    UPDATE evidence
       SET complaint_id = p_complaint_id,
           officer_id = p_officer_id,
           intervention_id = p_intervention_id,
           evidence_type = p_evidence_type,
           uploaded_at = p_uploaded_at,
           file_path = p_file_path
     WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'evidence not found: ' || p_id);
    END IF;
  END modify_evidence;

  PROCEDURE remove_evidence (p_id IN evidence.id%TYPE) IS
  BEGIN
    DELETE FROM evidence WHERE id = p_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'evidence not found: ' || p_id);
    END IF;
  EXCEPTION
    WHEN e_child_found THEN
      RAISE_APPLICATION_ERROR(-20002, 'evidence ' || p_id || ' is still referenced by other rows');
  END remove_evidence;

  PROCEDURE link_extortionist (p_complaint_id IN complaint_extortionist.complaint_id%TYPE,
    p_extortionist_id IN complaint_extortionist.extortionist_id%TYPE) IS
  BEGIN
    INSERT INTO complaint_extortionist (complaint_id, extortionist_id)
    VALUES (p_complaint_id, p_extortionist_id);
  END link_extortionist;

  PROCEDURE unlink_extortionist (p_complaint_id IN complaint_extortionist.complaint_id%TYPE,
    p_extortionist_id IN complaint_extortionist.extortionist_id%TYPE) IS
  BEGIN
    DELETE FROM complaint_extortionist
     WHERE complaint_id = p_complaint_id AND extortionist_id = p_extortionist_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint_extortionist link not found');
    END IF;
  END unlink_extortionist;
END pkg_complaint_mgmt;
/


-- ============================================================================
-- Business rules shared by several objects
-- ============================================================================
CREATE OR REPLACE PACKAGE pkg_complaint_rules AS
  FUNCTION max_active_cases RETURN PLS_INTEGER;
  FUNCTION is_valid_transition (p_from IN VARCHAR2, p_to IN VARCHAR2)
    RETURN BOOLEAN;
END pkg_complaint_rules;
/

CREATE OR REPLACE PACKAGE BODY pkg_complaint_rules AS
  c_max_active_cases CONSTANT PLS_INTEGER := 10; -- RN11 (assumed limit)

  FUNCTION max_active_cases RETURN PLS_INTEGER IS
  BEGIN
    RETURN c_max_active_cases;
  END max_active_cases;

  FUNCTION is_valid_transition (p_from IN VARCHAR2, p_to IN VARCHAR2)
    RETURN BOOLEAN IS
  BEGIN
    RETURN (p_from = 'REGISTERED' AND p_to = 'VALIDATED_BY_STATION')
        OR (p_from = 'VALIDATED_BY_STATION' AND p_to = 'UNDER_INVESTIGATION')
        OR (p_from = 'UNDER_INVESTIGATION'
            AND p_to IN ('INTERVENTION_SCHEDULED', 'ARCHIVED'))
        OR (p_from = 'INTERVENTION_SCHEDULED'
            AND p_to = 'REFERRED_TO_PROSECUTOR')
        OR (p_from = 'REFERRED_TO_PROSECUTOR'
            AND p_to IN ('RESOLVED', 'ARCHIVED'));
  END is_valid_transition;
END pkg_complaint_rules;
/

-- ============================================================================
-- Crime map (spatial queries)
-- ============================================================================
CREATE OR REPLACE PACKAGE pkg_crime_map AS
  FUNCTION get_sector_for_point (p_latitude IN NUMBER, p_longitude IN NUMBER)
    RETURN sector.id%TYPE;
  FUNCTION complaints_near (p_latitude IN NUMBER, p_longitude IN NUMBER,
                            p_radius_m IN NUMBER) RETURN SYS_REFCURSOR;
  FUNCTION count_by_sector (p_sector_id IN sector.id%TYPE,
                            p_from IN DATE, p_to IN DATE) RETURN PLS_INTEGER;
END pkg_crime_map;
/

CREATE OR REPLACE PACKAGE BODY pkg_crime_map AS
  FUNCTION get_sector_for_point (p_latitude IN NUMBER, p_longitude IN NUMBER)
    RETURN sector.id%TYPE IS
    v_sector_id sector.id%TYPE;
  BEGIN
    SELECT s.id INTO v_sector_id
      FROM sector s
     WHERE SDO_ANYINTERACT(s.boundary,
             SDO_GEOMETRY(2001, 4326,
               SDO_POINT_TYPE(p_longitude, p_latitude, NULL), NULL, NULL)) = 'TRUE'
       AND ROWNUM = 1;
    RETURN v_sector_id;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20022,
        'The location is outside every sector (RN06)');
  END get_sector_for_point;

  FUNCTION complaints_near (p_latitude IN NUMBER, p_longitude IN NUMBER,
                            p_radius_m IN NUMBER) RETURN SYS_REFCURSOR IS
    cur_result SYS_REFCURSOR;
  BEGIN
    OPEN cur_result FOR
      SELECT c.id, c.registered_at, c.incident_address
        FROM complaint c
       WHERE SDO_WITHIN_DISTANCE(c.location,
               SDO_GEOMETRY(2001, 4326,
                 SDO_POINT_TYPE(p_longitude, p_latitude, NULL), NULL, NULL),
               'distance=' || p_radius_m || ' unit=M') = 'TRUE';
    RETURN cur_result;
  END complaints_near;

  FUNCTION count_by_sector (p_sector_id IN sector.id%TYPE,
                            p_from IN DATE, p_to IN DATE) RETURN PLS_INTEGER IS
    v_total PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_total
      FROM complaint
     WHERE sector_id = p_sector_id
       AND registered_at >= p_from
       AND registered_at < p_to + 1;
    RETURN v_total;
  END count_by_sector;
END pkg_crime_map;
/

-- ============================================================================
-- Complaint life cycle
-- ============================================================================
CREATE OR REPLACE PACKAGE pkg_complaint_workflow AS
  FUNCTION register_complaint (
    p_modality_id        IN extortion_modality.id%TYPE,
    p_complainant_id     IN complainant.id%TYPE,
    p_officer_id         IN officer.id%TYPE,
    p_occurred_at        IN TIMESTAMP,
    p_description        IN VARCHAR2,
    p_incident_address   IN VARCHAR2,
    p_identity_protected IN CHAR,
    p_latitude           IN NUMBER,
    p_longitude          IN NUMBER,
    p_demanded_amount    IN NUMBER   DEFAULT NULL,
    p_currency_id        IN currency.id%TYPE DEFAULT NULL,
    p_payment_frequency  IN VARCHAR2 DEFAULT NULL,
    p_establishment_id   IN affected_establishment.id%TYPE DEFAULT NULL
  ) RETURN complaint.id%TYPE;

  PROCEDURE validate_complaint (p_complaint_id IN NUMBER,
                                p_officer_id IN NUMBER);
  PROCEDURE observe_complaint (p_complaint_id IN NUMBER,
                               p_officer_id IN NUMBER, p_reason IN VARCHAR2);
  PROCEDURE assign_principal (p_complaint_id IN NUMBER,
                              p_officer_id IN NUMBER, p_actor_id IN NUMBER);
  PROCEDURE add_support (p_complaint_id IN NUMBER, p_officer_id IN NUMBER);
  PROCEDURE change_status (p_complaint_id IN NUMBER, p_new_status IN VARCHAR2,
                           p_officer_id IN NUMBER,
                           p_remarks IN VARCHAR2 DEFAULT NULL);
  PROCEDURE archive_early (p_complaint_id IN NUMBER,
                           p_officer_id IN NUMBER, p_reason IN VARCHAR2);
  PROCEDURE refer_to_prosecutor (p_complaint_id IN NUMBER,
                                 p_prosecutor_office_id IN NUMBER,
                                 p_commissioner_id IN NUMBER,
                                 p_report IN VARCHAR2);
  PROCEDURE close_case (p_complaint_id IN NUMBER, p_officer_id IN NUMBER,
                        p_final_status IN VARCHAR2,
                        p_remarks IN VARCHAR2 DEFAULT NULL);
  FUNCTION count_active_cases (p_officer_id IN NUMBER) RETURN PLS_INTEGER;
END pkg_complaint_workflow;
/

CREATE OR REPLACE PACKAGE BODY pkg_complaint_workflow AS

  FUNCTION get_status_id (p_name IN VARCHAR2) RETURN complaint_status.id%TYPE IS
    v_id complaint_status.id%TYPE;
  BEGIN
    SELECT id INTO v_id FROM complaint_status WHERE name = p_name;
    RETURN v_id;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20012, 'Unknown status ' || p_name);
  END get_status_id;

  -- RN14: the history row is written first, then the complaint is updated (RN13 and RN12
  -- are checked by the triggers). If anything fails, both changes are undone.
  PROCEDURE write_status (p_complaint_id IN NUMBER, p_new_status IN VARCHAR2,
                          p_officer_id IN NUMBER, p_remarks IN VARCHAR2) IS
    v_status_id complaint_status.id%TYPE := get_status_id(p_new_status);
  BEGIN
    SAVEPOINT sp_write_status;
    INSERT INTO status_history (complaint_id, complaint_status_id, officer_id,
                                changed_at, remarks)
    VALUES (p_complaint_id, v_status_id, p_officer_id, SYSTIMESTAMP, p_remarks);
    UPDATE complaint SET complaint_status_id = v_status_id
     WHERE id = p_complaint_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint not found: ' || p_complaint_id);
    END IF;
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_write_status;
      RAISE;
  END write_status;

  FUNCTION is_station_commander (p_officer_id IN NUMBER, p_station_id IN NUMBER)
    RETURN BOOLEAN IS
    v_total PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_total
      FROM officer o JOIN police_rank r ON r.id = o.police_rank_id
     WHERE o.id = p_officer_id AND o.police_station_id = p_station_id
       AND r.name = 'COMMANDER';
    RETURN v_total = 1;
  END is_station_commander;

  FUNCTION register_complaint (
    p_modality_id        IN extortion_modality.id%TYPE,
    p_complainant_id     IN complainant.id%TYPE,
    p_officer_id         IN officer.id%TYPE,
    p_occurred_at        IN TIMESTAMP,
    p_description        IN VARCHAR2,
    p_incident_address   IN VARCHAR2,
    p_identity_protected IN CHAR,
    p_latitude           IN NUMBER,
    p_longitude          IN NUMBER,
    p_demanded_amount    IN NUMBER   DEFAULT NULL,
    p_currency_id        IN currency.id%TYPE DEFAULT NULL,
    p_payment_frequency  IN VARCHAR2 DEFAULT NULL,
    p_establishment_id   IN affected_establishment.id%TYPE DEFAULT NULL
  ) RETURN complaint.id%TYPE IS
    v_sector_id  sector.id%TYPE;
    v_station_id police_station.id%TYPE;
    v_id         complaint.id%TYPE;
    v_registered_id complaint_status.id%TYPE;
  BEGIN
    SAVEPOINT sp_register;
    v_sector_id := pkg_crime_map.get_sector_for_point(p_latitude, p_longitude);
    SELECT police_station_id INTO v_station_id FROM sector WHERE id = v_sector_id;
    -- get_status_id is a private function: it cannot be called inside a SQL statement (PLS-00231).
    v_registered_id := get_status_id('REGISTERED');
    -- The location column is filled by trg_complaint_location.
    INSERT INTO complaint (sector_id, police_station_id, extortion_modality_id,
                           complainant_id, officer_id, complaint_status_id, currency_id,
                           affected_establishment_id, registered_at, occurred_at,
                           description, incident_address, identity_protected,
                           latitude, longitude, demanded_amount, payment_frequency)
    VALUES (v_sector_id, v_station_id, p_modality_id, p_complainant_id, p_officer_id,
            v_registered_id, p_currency_id, p_establishment_id,
            SYSTIMESTAMP, p_occurred_at, p_description, p_incident_address,
            p_identity_protected, p_latitude, p_longitude, p_demanded_amount,
            p_payment_frequency)
    RETURNING id INTO v_id;
    INSERT INTO status_history (complaint_id, complaint_status_id, officer_id,
                                changed_at, remarks)
    VALUES (v_id, v_registered_id, p_officer_id, SYSTIMESTAMP,
            'Complaint registered');
    RETURN v_id;
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_register;
      RAISE;
  END register_complaint;

  PROCEDURE validate_complaint (p_complaint_id IN NUMBER,
                                p_officer_id IN NUMBER) IS
    v_station_id police_station.id%TYPE;
  BEGIN
    SELECT police_station_id INTO v_station_id
      FROM complaint WHERE id = p_complaint_id;
    IF NOT is_station_commander(p_officer_id, v_station_id) THEN
      RAISE_APPLICATION_ERROR(-20021,
        'Only the station commander can validate a complaint (RN07)');
    END IF;
    write_status(p_complaint_id, 'VALIDATED_BY_STATION', p_officer_id,
                 'Validated by the station commander');
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint not found: ' || p_complaint_id);
  END validate_complaint;

  -- RN08: a complaint that does not proceed stays REGISTERED and the reason is kept.
  PROCEDURE observe_complaint (p_complaint_id IN NUMBER,
                               p_officer_id IN NUMBER, p_reason IN VARCHAR2) IS
    v_registered_id complaint_status.id%TYPE;
  BEGIN
    IF p_reason IS NULL THEN
      RAISE_APPLICATION_ERROR(-20023, 'A reason is required (RN08)');
    END IF;
    v_registered_id := get_status_id('REGISTERED');   -- a private function cannot be called inside SQL (PLS-00231)
    INSERT INTO status_history (complaint_id, complaint_status_id, officer_id,
                                changed_at, remarks)
    VALUES (p_complaint_id, v_registered_id, p_officer_id,
            SYSTIMESTAMP, p_reason);
  END observe_complaint;

  PROCEDURE assign_principal (p_complaint_id IN NUMBER,
                              p_officer_id IN NUMBER, p_actor_id IN NUMBER) IS
    v_locked officer.id%TYPE;
  BEGIN
    SAVEPOINT sp_assign;
    -- Lock the officer row first, so two sessions cannot exceed
    -- the active case limit at the same time (RN11)
    SELECT id INTO v_locked
      FROM officer
     WHERE id = p_officer_id
       FOR UPDATE;
    -- RN09, RN10 and RN11 are checked by trg_assignment_case_limit and uq_assignment_primary.
    INSERT INTO assignment (officer_id, complaint_id, assignment_role, assigned_at)
    VALUES (p_officer_id, p_complaint_id, 'PRIMARY', SYSTIMESTAMP);
    write_status(p_complaint_id, 'UNDER_INVESTIGATION', p_actor_id,
                 'Principal detective assigned');
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_assign;
      RAISE;
  END assign_principal;

  PROCEDURE add_support (p_complaint_id IN NUMBER, p_officer_id IN NUMBER) IS
  BEGIN
    INSERT INTO assignment (officer_id, complaint_id, assignment_role, assigned_at)
    VALUES (p_officer_id, p_complaint_id, 'SUPPORT', SYSTIMESTAMP);
  END add_support;

  PROCEDURE change_status (p_complaint_id IN NUMBER, p_new_status IN VARCHAR2,
                           p_officer_id IN NUMBER,
                           p_remarks IN VARCHAR2 DEFAULT NULL) IS
  BEGIN
    write_status(p_complaint_id, p_new_status, p_officer_id, p_remarks);
  END change_status;

  PROCEDURE archive_early (p_complaint_id IN NUMBER,
                           p_officer_id IN NUMBER, p_reason IN VARCHAR2) IS
  BEGIN
    IF p_reason IS NULL THEN
      RAISE_APPLICATION_ERROR(-20013, 'Early archive requires a reason (RN13)');
    END IF;
    write_status(p_complaint_id, 'ARCHIVED', p_officer_id, p_reason);
  END archive_early;

  PROCEDURE refer_to_prosecutor (p_complaint_id IN NUMBER,
                                 p_prosecutor_office_id IN NUMBER,
                                 p_commissioner_id IN NUMBER,
                                 p_report IN VARCHAR2) IS
    v_station_id police_station.id%TYPE;
    v_principal  PLS_INTEGER;
  BEGIN
    SAVEPOINT sp_refer;
    IF p_report IS NULL THEN
      RAISE_APPLICATION_ERROR(-20020,
        'The report of the principal detective is required (RN18)');
    END IF;
    SELECT police_station_id INTO v_station_id
      FROM complaint WHERE id = p_complaint_id;
    SELECT COUNT(*) INTO v_principal FROM assignment
     WHERE complaint_id = p_complaint_id AND assignment_role = 'PRIMARY';
    IF v_principal = 0 OR NOT is_station_commander(p_commissioner_id, v_station_id) THEN
      RAISE_APPLICATION_ERROR(-20020,
        'A principal detective and the commander authorization are required (RN18)');
    END IF;
    INSERT INTO referral (complaint_id, prosecutor_office_id, officer_id,
                          referred_at, report)
    VALUES (p_complaint_id, p_prosecutor_office_id, p_commissioner_id,
            SYSTIMESTAMP, p_report);
    write_status(p_complaint_id, 'REFERRED_TO_PROSECUTOR', p_commissioner_id,
                 'Referred to the prosecutor office');
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'complaint not found: ' || p_complaint_id);
    WHEN OTHERS THEN
      ROLLBACK TO sp_refer;
      RAISE;
  END refer_to_prosecutor;

  PROCEDURE close_case (p_complaint_id IN NUMBER, p_officer_id IN NUMBER,
                        p_final_status IN VARCHAR2,
                        p_remarks IN VARCHAR2 DEFAULT NULL) IS
  BEGIN
    IF p_final_status NOT IN ('RESOLVED', 'ARCHIVED') THEN
      RAISE_APPLICATION_ERROR(-20012,
        'A case can only be closed as RESOLVED or ARCHIVED (RN19)');
    END IF;
    write_status(p_complaint_id, p_final_status, p_officer_id, p_remarks);
  END close_case;

  FUNCTION count_active_cases (p_officer_id IN NUMBER) RETURN PLS_INTEGER IS
    v_total PLS_INTEGER;
  BEGIN
    SELECT COUNT(*) INTO v_total
      FROM assignment a
      JOIN complaint c ON c.id = a.complaint_id
      JOIN complaint_status s ON s.id = c.complaint_status_id
     WHERE a.officer_id = p_officer_id AND a.assignment_role = 'PRIMARY'
       AND s.name NOT IN ('RESOLVED', 'ARCHIVED');
    RETURN v_total;
  END count_active_cases;
END pkg_complaint_workflow;
/

-- ============================================================================
-- Interventions
-- ============================================================================
CREATE OR REPLACE PACKAGE pkg_intervention_proc AS
  FUNCTION schedule_intervention (p_complaint_id IN NUMBER,
                                  p_scheduled_at IN TIMESTAMP,
                                  p_type IN VARCHAR2,
                                  p_chief_officer_id IN NUMBER)
    RETURN intervention.id%TYPE;
  PROCEDURE assign_officer (p_intervention_id IN NUMBER, p_officer_id IN NUMBER,
                            p_duty IN VARCHAR2);
  PROCEDURE register_outcome (p_intervention_id IN NUMBER, p_outcome IN VARCHAR2);
  FUNCTION register_detainee (p_intervention_id IN NUMBER, p_first_name IN VARCHAR2,
                              p_last_name IN VARCHAR2, p_national_id IN VARCHAR2)
    RETURN detainee.id%TYPE;
  PROCEDURE register_evidence (p_intervention_id IN NUMBER, p_officer_id IN NUMBER,
                               p_evidence_type IN VARCHAR2, p_file_path IN VARCHAR2);
END pkg_intervention_proc;
/

CREATE OR REPLACE PACKAGE BODY pkg_intervention_proc AS

  PROCEDURE require_findings (p_intervention_id IN NUMBER) IS
    v_outcome intervention.outcome%TYPE;
  BEGIN
    SELECT outcome INTO v_outcome FROM intervention WHERE id = p_intervention_id;
    IF v_outcome <> 'WITH_FINDINGS' THEN
      RAISE_APPLICATION_ERROR(-20019,
        'Detainees and evidence need an intervention with findings (RN17)');
    END IF;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      RAISE_APPLICATION_ERROR(-20001, 'intervention not found: ' || p_intervention_id);
  END require_findings;

  FUNCTION schedule_intervention (p_complaint_id IN NUMBER,
                                  p_scheduled_at IN TIMESTAMP,
                                  p_type IN VARCHAR2,
                                  p_chief_officer_id IN NUMBER)
    RETURN intervention.id%TYPE IS
    v_sector_id intervention.sector_id%TYPE;
    v_id        intervention.id%TYPE;
  BEGIN
    SAVEPOINT sp_schedule;
    pkg_complaint_workflow.change_status(p_complaint_id, 'INTERVENTION_SCHEDULED',
                                         p_chief_officer_id, 'Intervention scheduled');
    SELECT sector_id INTO v_sector_id FROM complaint WHERE id = p_complaint_id;
    INSERT INTO intervention (complaint_id, sector_id, scheduled_at,
                              intervention_type, outcome)
    VALUES (p_complaint_id, v_sector_id, p_scheduled_at, p_type, 'PENDING')
    RETURNING id INTO v_id;
    -- RN16: the operational chief is the first participant.
    INSERT INTO participation (officer_id, intervention_id, duty)
    VALUES (p_chief_officer_id, v_id, 'CHIEF');
    RETURN v_id;
  EXCEPTION
    WHEN OTHERS THEN
      ROLLBACK TO sp_schedule;
      RAISE;
  END schedule_intervention;

  PROCEDURE assign_officer (p_intervention_id IN NUMBER, p_officer_id IN NUMBER,
                            p_duty IN VARCHAR2) IS
  BEGIN
    INSERT INTO participation (officer_id, intervention_id, duty)
    VALUES (p_officer_id, p_intervention_id, p_duty);
  END assign_officer;

  PROCEDURE register_outcome (p_intervention_id IN NUMBER, p_outcome IN VARCHAR2) IS
  BEGIN
    UPDATE intervention SET outcome = p_outcome WHERE id = p_intervention_id;
    IF SQL%ROWCOUNT = 0 THEN
      RAISE_APPLICATION_ERROR(-20001, 'intervention not found: ' || p_intervention_id);
    END IF;
  END register_outcome;

  FUNCTION register_detainee (p_intervention_id IN NUMBER, p_first_name IN VARCHAR2,
                              p_last_name IN VARCHAR2, p_national_id IN VARCHAR2)
    RETURN detainee.id%TYPE IS
    v_id detainee.id%TYPE;
  BEGIN
    require_findings(p_intervention_id);
    INSERT INTO detainee (intervention_id, first_name, last_name, national_id)
    VALUES (p_intervention_id, p_first_name, p_last_name, p_national_id)
    RETURNING id INTO v_id;
    RETURN v_id;
  END register_detainee;

  PROCEDURE register_evidence (p_intervention_id IN NUMBER, p_officer_id IN NUMBER,
                               p_evidence_type IN VARCHAR2, p_file_path IN VARCHAR2) IS
    v_complaint_id complaint.id%TYPE;
  BEGIN
    require_findings(p_intervention_id);
    SELECT complaint_id INTO v_complaint_id FROM intervention
     WHERE id = p_intervention_id;
    INSERT INTO evidence (complaint_id, officer_id, intervention_id, evidence_type,
                          uploaded_at, file_path)
    VALUES (v_complaint_id, p_officer_id, p_intervention_id, p_evidence_type,
            SYSTIMESTAMP, p_file_path);
  END register_evidence;
END pkg_intervention_proc;
/

SHOW ERRORS
