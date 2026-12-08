-- PostgreSQL partial indexes are verified separately; H2 uses the same columns and CHECK constraints.
CREATE TABLE IF NOT EXISTS personnel_employee (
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

CREATE TABLE IF NOT EXISTS personnel_transfer (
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

CREATE TABLE IF NOT EXISTS personnel_daily_archive (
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

CREATE TABLE IF NOT EXISTS personnel_employee_cn_profile (
    id                          bigint       NOT NULL PRIMARY KEY,
    employee_id                 bigint       NOT NULL,

    personnel_attribute         varchar(32)  NOT NULL,
    enterprise_name             varchar(128) NULL,
    hr_affiliated_unit          varchar(128) NULL,
    department_name             varchar(128) NOT NULL,
    cn_position                 varchar(128) NOT NULL,

    is_in_project_country       boolean      NOT NULL DEFAULT TRUE,
    reported_camp_name          varchar(128) NULL,
    host_country_region         varchar(64)  NULL,
    host_country_city           varchar(64)  NULL,
    departure_abroad_date       date         NULL,
    rotation_cycle              varchar(64)  NULL,

    domestic_phone              varchar(32)  NOT NULL,
    domestic_province           varchar(64)  NULL,
    domestic_address            varchar(255) NULL,
    remarks                     text         NULL,

    creator                     varchar(64)  DEFAULT '',
    create_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater                     varchar(64)  DEFAULT '',
    update_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                     bit          NOT NULL DEFAULT FALSE,
    tenant_id                   bigint       NOT NULL DEFAULT 0,

    CONSTRAINT chk_pecp_attr_blank          CHECK (TRIM(personnel_attribute) <> ''),
    CONSTRAINT chk_pecp_dept_blank          CHECK (TRIM(department_name) <> ''),
    CONSTRAINT chk_pecp_pos_blank           CHECK (TRIM(cn_position) <> ''),
    CONSTRAINT chk_pecp_phone_blank         CHECK (TRIM(domestic_phone) <> ''),
    CONSTRAINT chk_pecp_enterprise_blank    CHECK (enterprise_name IS NULL OR TRIM(enterprise_name) <> ''),
    CONSTRAINT chk_pecp_hr_unit_blank       CHECK (hr_affiliated_unit IS NULL OR TRIM(hr_affiliated_unit) <> ''),
    CONSTRAINT chk_pecp_rotation_blank      CHECK (rotation_cycle IS NULL OR TRIM(rotation_cycle) <> ''),
    CONSTRAINT chk_pecp_in_country_camp     CHECK (NOT is_in_project_country OR (reported_camp_name IS NOT NULL AND TRIM(reported_camp_name) <> ''))
);

CREATE TABLE IF NOT EXISTS personnel_employee_visa_permit (
    id                          bigint       NOT NULL PRIMARY KEY,
    employee_id                 bigint       NOT NULL,

    permit_category             varchar(32)  NOT NULL,
    permit_sub_type             varchar(64)  NULL,
    permit_no                   varchar(64)  NULL,
    passport_no_snapshot        varchar(64)  NULL,
    issuing_country             varchar(64)  NOT NULL DEFAULT 'Niger',
    issuing_authority           varchar(128) NULL,

    process_status              varchar(32)  NOT NULL DEFAULT 'VALID',
    is_current                  boolean      NOT NULL DEFAULT TRUE,
    application_date            date         NULL,
    issue_date                  date         NULL,
    effective_date              date         NULL,
    expiry_date                 date         NULL,
    entry_type                  varchar(32)  NULL,
    max_stay_days               integer      NULL,

    last_alert_threshold        integer      NULL,
    attachment_url              varchar(512) NULL,
    remarks                     text         NULL,

    creator                     varchar(64)  DEFAULT '',
    create_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater                     varchar(64)  DEFAULT '',
    update_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                     bit          NOT NULL DEFAULT FALSE,
    tenant_id                   bigint       NOT NULL DEFAULT 0,

    CONSTRAINT chk_pevp_category
        CHECK (permit_category IN ('ENTRY_VISA', 'RESIDENCE_PERMIT', 'WORK_PERMIT')),
    CONSTRAINT chk_pevp_status
        CHECK (process_status IN ('APPLYING', 'VALID', 'EXPIRING', 'EXPIRED', 'CANCELLED')),
    CONSTRAINT chk_pevp_entry_type
        CHECK (entry_type IS NULL OR entry_type IN ('SINGLE', 'DOUBLE', 'MULTIPLE')),
    CONSTRAINT chk_pevp_permit_no_blank
        CHECK (permit_no IS NULL OR TRIM(permit_no) <> '')
);
