-- 05_indexes.sql
-- Run as SIGDAE. Supporting indexes, the unique function-based index (RN10) and spatial indexes.
CREATE INDEX idx_police_division_zone_id ON police_division (zone_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_police_station_division_id ON police_station (police_division_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_sector_station_id ON sector (police_station_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_board_sector_id ON neighborhood_board (sector_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_officer_station_id ON officer (police_station_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_officer_rank_id ON officer (police_rank_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_officer_specialty_id ON officer (specialty_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_officer_supervisor_id ON officer (supervisor_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_complaint_sector_date ON complaint (sector_id, registered_at) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_complaint_station_id ON complaint (police_station_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_complaint_modality_id ON complaint (extortion_modality_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_complaint_complainant_id ON complaint (complainant_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_complaint_officer_id ON complaint (officer_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_complaint_status_id ON complaint (complaint_status_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_complaint_currency_id ON complaint (currency_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_complaint_estab_id ON complaint (affected_establishment_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_alert_complaint_id ON alert (complaint_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_alert_board_id ON alert (neighborhood_board_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_evidence_complaint_id ON evidence (complaint_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_evidence_officer_id ON evidence (officer_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_evidence_interv_id ON evidence (intervention_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_status_hist_complaint ON status_history (complaint_id, changed_at) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_status_hist_status_id ON status_history (complaint_status_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_status_hist_officer_id ON status_history (officer_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_assignment_complaint_id ON assignment (complaint_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_referral_complaint_id ON referral (complaint_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_referral_prosecutor_id ON referral (prosecutor_office_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_referral_officer_id ON referral (officer_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_intervention_complaint_id ON intervention (complaint_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_intervention_sector_id ON intervention (sector_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_participation_interv_id ON participation (intervention_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_detainee_interv_id ON detainee (intervention_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_cmpl_extortionist_extort ON complaint_extortionist (extortionist_id) TABLESPACE ts_sigdae_idx;
CREATE INDEX idx_channel_board_id ON communication_channel (neighborhood_board_id) TABLESPACE ts_sigdae_idx;

-- RN10: a complaint has one principal detective only.
CREATE UNIQUE INDEX uq_assignment_primary ON assignment
  (CASE WHEN assignment_role = 'PRIMARY' THEN complaint_id END)
  TABLESPACE ts_sigdae_idx;

-- Spatial metadata (WGS 84, SRID 4326) and spatial indexes.
INSERT INTO user_sdo_geom_metadata (table_name, column_name, diminfo, srid)
VALUES ('SECTOR', 'BOUNDARY',
        SDO_DIM_ARRAY(SDO_DIM_ELEMENT('X', -180, 180, 0.005),
                      SDO_DIM_ELEMENT('Y', -90, 90, 0.005)), 4326);

INSERT INTO user_sdo_geom_metadata (table_name, column_name, diminfo, srid)
VALUES ('COMPLAINT', 'LOCATION',
        SDO_DIM_ARRAY(SDO_DIM_ELEMENT('X', -180, 180, 0.005),
                      SDO_DIM_ELEMENT('Y', -90, 90, 0.005)), 4326);
COMMIT;

CREATE INDEX sidx_sector_boundary ON sector (boundary)
  INDEXTYPE IS MDSYS.SPATIAL_INDEX_V2
  PARAMETERS ('layer_gtype=POLYGON tablespace=ts_sigdae_idx');

CREATE INDEX sidx_complaint_location ON complaint (location)
  INDEXTYPE IS MDSYS.SPATIAL_INDEX_V2
  PARAMETERS ('layer_gtype=POINT tablespace=ts_sigdae_idx');
