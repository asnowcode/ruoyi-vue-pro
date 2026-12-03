-- H2 does not support the partial unique indexes in personnel_init.sql.
CREATE TABLE IF NOT EXISTS personnel_employee (
    id                          bigint       NOT NULL PRIMARY KEY,

    user_id                     bigint       NULL,
    dept_id                     bigint       NOT NULL,
    post_id                     bigint       NULL,
    site_manager_user_id        bigint       NULL,

    chinese_name                varchar(64)  NULL,
    english_name                varchar(128) NULL,
    sex                         smallint     NOT NULL DEFAULT 0,
    birth_date                  date         NULL,
    blood_type                  varchar(16)  NULL,
    china_id_no                 varchar(32)  NULL,
    local_id_no                 varchar(64)  NULL,

    employee_no                 varchar(64)  NULL,
    nationality                 varchar(64)  NOT NULL,
    passport_no                 varchar(64)  NULL,
    passport_end_date           date         NULL,
    phone_no                    varchar(32)  NULL,
    email                       varchar(100) NULL,
    plant                       varchar(32)  NULL,
    area                        varchar(64)  NULL,
    company                     varchar(128) NULL,
    contractor                  varchar(128) NULL,
    contract_no                 varchar(64)  NULL,
    position                    varchar(128) NULL,
    site_manager                varchar(64)  NULL,

    employment_status           varchar(32)  NOT NULL DEFAULT 'ACTIVE',
    duty_status                 varchar(32)  NULL,
    shift_arrival_date          date         NULL,
    vacation_date               date         NULL,
    work_location               varchar(128) NULL,
    living_camp                 varchar(128) NULL,

    medical_checkup             varchar(64)  NULL,
    overseas_security_training  varchar(64)  NULL,
    niger_work_approval_status  varchar(64)  NULL,
    uniform_size                varchar(32)  NULL,
    remarks                     text         NULL,

    creator                     varchar(64)  DEFAULT '',
    create_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater                     varchar(64)  DEFAULT '',
    update_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                     bit          NOT NULL DEFAULT FALSE,
    tenant_id                   bigint       NOT NULL DEFAULT 0,

    CONSTRAINT chk_pe_sex               CHECK (sex IN (0, 1, 2)),
    CONSTRAINT chk_pe_emp_status        CHECK (employment_status IN ('ACTIVE', 'DEMOBILIZED')),
    CONSTRAINT chk_pe_nationality_blank CHECK (TRIM(nationality) <> ''),
    CONSTRAINT chk_pe_employee_no_blank CHECK (employee_no IS NULL OR TRIM(employee_no) <> ''),
    CONSTRAINT chk_pe_china_id_blank    CHECK (china_id_no IS NULL OR TRIM(china_id_no) <> ''),
    CONSTRAINT chk_pe_local_id_blank    CHECK (local_id_no IS NULL OR TRIM(local_id_no) <> ''),
    CONSTRAINT chk_pe_passport_blank    CHECK (passport_no IS NULL OR TRIM(passport_no) <> '')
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
