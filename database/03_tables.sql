-- 03_tables.sql
-- Run as SIGDAE. Creates the 26 tables with primary keys, unique and check constraints.

CREATE TABLE zone (
  id                        NUMBER(10) DEFAULT seq_zone.NEXTVAL NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  CONSTRAINT pk_zone PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT uq_zone_name UNIQUE (name)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE police_division (
  id                        NUMBER(10) DEFAULT seq_police_division.NEXTVAL NOT NULL,
  zone_id                   NUMBER(10) NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  headquarters              VARCHAR2(100) NOT NULL,
  CONSTRAINT pk_police_division PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE police_station (
  id                        NUMBER(10) DEFAULT seq_police_station.NEXTVAL NOT NULL,
  police_division_id        NUMBER(10) NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  address                   VARCHAR2(120) NOT NULL,
  phone                     VARCHAR2(15) NOT NULL,
  CONSTRAINT pk_police_station PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE sector (
  id                        NUMBER(10) DEFAULT seq_sector.NEXTVAL NOT NULL,
  police_station_id         NUMBER(10) NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  description               VARCHAR2(500),
  boundary                  SDO_GEOMETRY NOT NULL,
  CONSTRAINT pk_sector PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE neighborhood_board (
  id                        NUMBER(10) DEFAULT seq_neighborhood_board.NEXTVAL NOT NULL,
  sector_id                 NUMBER(10) NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  president                 VARCHAR2(80) NOT NULL,
  phone                     VARCHAR2(15),
  registered_on             DATE NOT NULL,
  CONSTRAINT pk_neighborhood_board PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE police_rank (
  id                        NUMBER(10) DEFAULT seq_police_rank.NEXTVAL NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  CONSTRAINT pk_police_rank PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT uq_police_rank_name UNIQUE (name)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE specialty (
  id                        NUMBER(10) DEFAULT seq_specialty.NEXTVAL NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  CONSTRAINT pk_specialty PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT uq_specialty_name UNIQUE (name)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE officer (
  id                        NUMBER(10) DEFAULT seq_officer.NEXTVAL NOT NULL,
  police_station_id         NUMBER(10) NOT NULL,
  police_rank_id            NUMBER(10) NOT NULL,
  specialty_id              NUMBER(10) NOT NULL,
  supervisor_id             NUMBER(10),
  cip                       VARCHAR2(10) NOT NULL,
  first_name                VARCHAR2(60) NOT NULL,
  last_name                 VARCHAR2(60) NOT NULL,
  status                    VARCHAR2(15) NOT NULL,
  CONSTRAINT pk_officer PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT uq_officer_cip UNIQUE (cip)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT ck_officer_status
    CHECK (status IN ('ACTIVE', 'INACTIVE'))
) TABLESPACE ts_sigdae_data;

CREATE TABLE extortion_modality (
  id                        NUMBER(10) DEFAULT seq_extortion_modality.NEXTVAL NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  CONSTRAINT pk_extortion_modality PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT uq_extortion_modality_name UNIQUE (name)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE complainant (
  id                        NUMBER(10) DEFAULT seq_complainant.NEXTVAL NOT NULL,
  first_name                VARCHAR2(60) NOT NULL,
  last_name                 VARCHAR2(60) NOT NULL,
  national_id               VARCHAR2(8) NOT NULL,
  phone                     VARCHAR2(15) NOT NULL,
  CONSTRAINT pk_complainant PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT uq_complainant_national_id UNIQUE (national_id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE complaint (
  id                        NUMBER(10) DEFAULT seq_complaint.NEXTVAL NOT NULL,
  sector_id                 NUMBER(10) NOT NULL,
  police_station_id         NUMBER(10) NOT NULL,
  extortion_modality_id     NUMBER(10) NOT NULL,
  complainant_id            NUMBER(10),
  officer_id                NUMBER(10) NOT NULL,
  complaint_status_id       NUMBER(10) NOT NULL,
  currency_id               NUMBER(10),
  affected_establishment_id NUMBER(10),
  registered_at             TIMESTAMP(0) NOT NULL,
  occurred_at               TIMESTAMP(0) NOT NULL,
  description               VARCHAR2(500) NOT NULL,
  incident_address          VARCHAR2(150) NOT NULL,
  identity_protected        CHAR(1) NOT NULL,
  latitude                  NUMBER(9,6) NOT NULL,
  longitude                 NUMBER(9,6) NOT NULL,
  demanded_amount           NUMBER(12,2),
  payment_frequency         VARCHAR2(20),
  location                  SDO_GEOMETRY NOT NULL,
  CONSTRAINT pk_complaint PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT ck_complaint_protected
    CHECK (identity_protected IN ('Y', 'N')),
  CONSTRAINT ck_complaint_latitude
    CHECK (latitude BETWEEN -90 AND 90),
  CONSTRAINT ck_complaint_longitude
    CHECK (longitude BETWEEN -180 AND 180),
  CONSTRAINT ck_complaint_dates
    CHECK (occurred_at <= registered_at),
  CONSTRAINT ck_complaint_amount
    CHECK (demanded_amount IS NULL OR demanded_amount > 0),
  CONSTRAINT ck_complaint_amount_currency
    CHECK (demanded_amount IS NULL OR currency_id IS NOT NULL),
  CONSTRAINT ck_complaint_frequency
    CHECK (payment_frequency IS NULL OR payment_frequency IN ('ONE_TIME', 'DAILY', 'WEEKLY', 'MONTHLY'))
) TABLESPACE ts_sigdae_data;

CREATE TABLE alert (
  id                        NUMBER(10) DEFAULT seq_alert.NEXTVAL NOT NULL,
  complaint_id              NUMBER(10) NOT NULL,
  neighborhood_board_id     NUMBER(10),
  created_at                TIMESTAMP(0) NOT NULL,
  message                   VARCHAR2(200) NOT NULL,
  CONSTRAINT pk_alert PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE evidence (
  id                        NUMBER(10) DEFAULT seq_evidence.NEXTVAL NOT NULL,
  complaint_id              NUMBER(10) NOT NULL,
  officer_id                NUMBER(10) NOT NULL,
  intervention_id           NUMBER(10),
  evidence_type             VARCHAR2(20) NOT NULL,
  uploaded_at               TIMESTAMP(0) NOT NULL,
  file_path                 VARCHAR2(200) NOT NULL,
  CONSTRAINT pk_evidence PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT ck_evidence_type
    CHECK (evidence_type IN ('PHOTO', 'VIDEO', 'AUDIO', 'DOCUMENT'))
) TABLESPACE ts_sigdae_data;

CREATE TABLE complaint_status (
  id                        NUMBER(10) DEFAULT seq_complaint_status.NEXTVAL NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  CONSTRAINT pk_complaint_status PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT uq_complaint_status_name UNIQUE (name)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE status_history (
  id                        NUMBER(10) DEFAULT seq_status_history.NEXTVAL NOT NULL,
  complaint_id              NUMBER(10) NOT NULL,
  complaint_status_id       NUMBER(10) NOT NULL,
  officer_id                NUMBER(10) NOT NULL,
  changed_at                TIMESTAMP(0) NOT NULL,
  remarks                   VARCHAR2(300),
  CONSTRAINT pk_status_history PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE assignment (
  officer_id                NUMBER(10) NOT NULL,
  complaint_id              NUMBER(10) NOT NULL,
  assignment_role           VARCHAR2(10) NOT NULL,
  assigned_at               TIMESTAMP(0) NOT NULL,
  CONSTRAINT pk_assignment PRIMARY KEY (officer_id, complaint_id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT ck_assignment_role
    CHECK (assignment_role IN ('PRIMARY', 'SUPPORT'))
) TABLESPACE ts_sigdae_data;

CREATE TABLE prosecutor_office (
  id                        NUMBER(10) DEFAULT seq_prosecutor_office.NEXTVAL NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  CONSTRAINT pk_prosecutor_office PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT uq_prosecutor_office_name UNIQUE (name)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE referral (
  id                        NUMBER(10) DEFAULT seq_referral.NEXTVAL NOT NULL,
  complaint_id              NUMBER(10) NOT NULL,
  prosecutor_office_id      NUMBER(10) NOT NULL,
  officer_id                NUMBER(10) NOT NULL,
  referred_at               TIMESTAMP(0) NOT NULL,
  report                    VARCHAR2(500) NOT NULL,
  CONSTRAINT pk_referral PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE intervention (
  id                        NUMBER(10) DEFAULT seq_intervention.NEXTVAL NOT NULL,
  complaint_id              NUMBER(10) NOT NULL,
  sector_id                 NUMBER(10) NOT NULL,
  scheduled_at              TIMESTAMP(0) NOT NULL,
  intervention_type         VARCHAR2(20) NOT NULL,
  outcome                   VARCHAR2(20) NOT NULL,
  CONSTRAINT pk_intervention PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT ck_intervention_type
    CHECK (intervention_type IN ('INTERVENTION', 'PATROL')),
  CONSTRAINT ck_intervention_outcome
    CHECK (outcome IN ('PENDING', 'WITH_FINDINGS', 'NO_FINDINGS'))
) TABLESPACE ts_sigdae_data;

CREATE TABLE participation (
  officer_id                NUMBER(10) NOT NULL,
  intervention_id           NUMBER(10) NOT NULL,
  duty                      VARCHAR2(40) NOT NULL,
  CONSTRAINT pk_participation PRIMARY KEY (officer_id, intervention_id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE detainee (
  id                        NUMBER(10) DEFAULT seq_detainee.NEXTVAL NOT NULL,
  intervention_id           NUMBER(10) NOT NULL,
  first_name                VARCHAR2(60) NOT NULL,
  last_name                 VARCHAR2(60) NOT NULL,
  national_id               VARCHAR2(8) NOT NULL,
  CONSTRAINT pk_detainee PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE currency (
  id                        NUMBER(10) DEFAULT seq_currency.NEXTVAL NOT NULL,
  code                      VARCHAR2(3) NOT NULL,
  symbol                    VARCHAR2(5) NOT NULL,
  CONSTRAINT pk_currency PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT uq_currency_code UNIQUE (code)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE affected_establishment (
  id                        NUMBER(10) DEFAULT seq_affected_establishment.NEXTVAL NOT NULL,
  name                      VARCHAR2(100) NOT NULL,
  establishment_type        VARCHAR2(20) NOT NULL,
  address                   VARCHAR2(120) NOT NULL,
  CONSTRAINT pk_affected_establishment PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT ck_establishment_type
    CHECK (establishment_type IN ('SHOP', 'BUS_STOP', 'OTHER'))
) TABLESPACE ts_sigdae_data;

CREATE TABLE extortionist (
  id                        NUMBER(10) DEFAULT seq_extortionist.NEXTVAL NOT NULL,
  alias                     VARCHAR2(60) NOT NULL,
  description               VARCHAR2(500),
  CONSTRAINT pk_extortionist PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE complaint_extortionist (
  complaint_id              NUMBER(10) NOT NULL,
  extortionist_id           NUMBER(10) NOT NULL,
  CONSTRAINT pk_complaint_extortionist PRIMARY KEY (complaint_id, extortionist_id)
    USING INDEX TABLESPACE ts_sigdae_idx
) TABLESPACE ts_sigdae_data;

CREATE TABLE communication_channel (
  id                        NUMBER(10) DEFAULT seq_communication_channel.NEXTVAL NOT NULL,
  neighborhood_board_id     NUMBER(10) NOT NULL,
  channel_type              VARCHAR2(20) NOT NULL,
  contact                   VARCHAR2(50) NOT NULL,
  CONSTRAINT pk_communication_channel PRIMARY KEY (id)
    USING INDEX TABLESPACE ts_sigdae_idx,
  CONSTRAINT ck_channel_type
    CHECK (channel_type IN ('PHONE', 'MESSAGING', 'OTHER'))
) TABLESPACE ts_sigdae_data;
