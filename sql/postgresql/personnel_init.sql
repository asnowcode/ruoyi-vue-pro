-- Destructive V2 reset: back up personnel_* with pg_dump before running.
BEGIN;

DO $$
BEGIN
    IF to_regclass('personnel_employee_cn_profile') IS NOT NULL THEN
        TRUNCATE TABLE personnel_employee_cn_profile;
    END IF;
    IF to_regclass('personnel_employee_visa_permit') IS NOT NULL THEN
        TRUNCATE TABLE personnel_employee_visa_permit;
    END IF;
END $$;

DROP TABLE IF EXISTS personnel_certificate_type;
DROP TABLE IF EXISTS personnel_position_section;
DROP TABLE IF EXISTS personnel_daily_archive;
DROP TABLE IF EXISTS personnel_transfer;
DROP TABLE IF EXISTS personnel_employee;

CREATE TABLE personnel_employee (
    id bigint NOT NULL PRIMARY KEY,
    user_id bigint NULL,
    dept_id bigint NOT NULL,
    post_id bigint NULL,
    employee_no varchar(64) NOT NULL,
    chinese_name varchar(64) NULL,
    english_name varchar(128) NOT NULL,
    sex smallint NOT NULL CHECK (sex IN (1, 2)),
    birth_date date NOT NULL,
    blood_type varchar(16) NULL,
    nationality varchar(64) NOT NULL,
    passport_no varchar(64) NOT NULL,
    passport_end_date date NULL,
    phone_no varchar(32) NOT NULL,
    email varchar(100) NOT NULL,
    plant varchar(32) NULL CHECK (plant IS NULL OR plant IN ('PLANT_1', 'PLANT_2')),
    area varchar(64) NOT NULL CHECK (area IN ('Goumeri', 'Sokor', 'Jaouro', 'Dibeilla', 'Koulele', 'Niamey')),
    work_location varchar(128) NOT NULL,
    company varchar(128) NOT NULL,
    personnel_type varchar(32) NOT NULL CHECK (personnel_type IN ('OWN_DIRECT', 'DEPT_MANAGED_CONTRACTOR', 'PURE_CONTRACTOR')),
    contract_no varchar(64) NULL,
    position varchar(128) NOT NULL,
    site_manager varchar(64) NULL,
    certificates varchar(500) NULL,
    employment_status varchar(32) NOT NULL DEFAULT 'ACTIVE' CHECK (employment_status IN ('ACTIVE', 'DEMOBILIZED')),
    duty_status varchar(32) NOT NULL CHECK (duty_status IN ('ON_DUTY_DAY', 'ON_DUTY_NIGHT', 'ON_LEAVE', 'ON_HOLD')),
    shift_arrival_date date NULL,
    vacation_date date NULL,
    remarks text NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_pe_employee_no ON personnel_employee (tenant_id, employee_no) WHERE deleted = 0;
CREATE INDEX idx_pe_passport_no ON personnel_employee (tenant_id, passport_no) WHERE deleted = 0;
CREATE INDEX idx_pe_dept_id ON personnel_employee (tenant_id, dept_id) WHERE deleted = 0;
CREATE INDEX idx_pe_plant_area_duty ON personnel_employee (tenant_id, plant, area, duty_status) WHERE deleted = 0;
CREATE INDEX idx_pe_birth_date ON personnel_employee (tenant_id, birth_date) WHERE deleted = 0;
CREATE INDEX idx_pe_personnel_type ON personnel_employee (tenant_id, personnel_type) WHERE deleted = 0;

CREATE TABLE personnel_transfer (
    id bigint NOT NULL PRIMARY KEY,
    batch_no varchar(64) NOT NULL,
    employee_id bigint NOT NULL,
    employee_no varchar(64) NOT NULL,
    employee_name varchar(128) NOT NULL,
    source_area varchar(64) NOT NULL,
    source_plant varchar(32) NULL,
    source_work_location varchar(128) NOT NULL,
    target_area varchar(64) NOT NULL,
    target_plant varchar(32) NULL,
    target_work_location varchar(128) NOT NULL,
    reason varchar(500) NOT NULL,
    status varchar(32) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED')),
    initiator_user_id bigint NOT NULL,
    receiver_user_id bigint NULL,
    reject_reason varchar(500) NULL,
    handled_at timestamp NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_pt_active_employee ON personnel_transfer (tenant_id, employee_id)
    WHERE status = 'PENDING' AND deleted = 0;
CREATE INDEX idx_pt_status_target ON personnel_transfer (tenant_id, status, target_area);
CREATE INDEX idx_pt_batch ON personnel_transfer (tenant_id, batch_no);

CREATE TABLE personnel_daily_archive (
    id bigint NOT NULL PRIMARY KEY,
    archive_date date NOT NULL,
    employee_id bigint NOT NULL,
    employee_no varchar(64) NOT NULL,
    chinese_name varchar(64) NULL,
    english_name varchar(128) NOT NULL,
    dept_id bigint NOT NULL,
    department_name varchar(64) NOT NULL,
    section_name varchar(64) NULL,
    plant varchar(32) NULL,
    area varchar(64) NOT NULL,
    work_location varchar(128) NOT NULL,
    company varchar(128) NOT NULL,
    personnel_type varchar(32) NOT NULL,
    position varchar(128) NOT NULL,
    nationality varchar(64) NOT NULL,
    sex smallint NOT NULL,
    age_on_date smallint NOT NULL,
    duty_status varchar(32) NOT NULL,
    employment_status varchar(32) NOT NULL,
    shift_arrival_date date NULL,
    vacation_date date NULL,
    captured_at timestamp NOT NULL,
    is_late boolean NOT NULL DEFAULT false,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_pda_date_employee ON personnel_daily_archive (tenant_id, archive_date, employee_id);
CREATE INDEX idx_pda_date_plant_area ON personnel_daily_archive (tenant_id, archive_date, plant, area);


CREATE TABLE personnel_position_section (
    id bigint NOT NULL PRIMARY KEY,
    dept_id bigint NOT NULL,
    position_name varchar(128) NOT NULL,
    section_code varchar(32) NOT NULL,
    section_name varchar(64) NOT NULL,
    section_dept_id bigint NOT NULL,
    sort integer NOT NULL DEFAULT 0,
    status smallint NOT NULL DEFAULT 0,
    remark varchar(500) NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_pps_dept_position ON personnel_position_section (tenant_id, dept_id, position_name) WHERE deleted = 0;
CREATE INDEX idx_pps_section_dept ON personnel_position_section (tenant_id, section_dept_id) WHERE deleted = 0;


CREATE TABLE personnel_certificate_type (
    id bigint NOT NULL PRIMARY KEY,
    code varchar(64) NOT NULL,
    name varchar(128) NOT NULL,
    english_name varchar(128) NULL,
    sort integer NOT NULL DEFAULT 0,
    status smallint NOT NULL DEFAULT 0,
    remark varchar(500) NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_pct_code ON personnel_certificate_type (tenant_id, code) WHERE deleted = 0;
CREATE UNIQUE INDEX uk_pct_name ON personnel_certificate_type (tenant_id, name) WHERE deleted = 0;

COMMIT;
