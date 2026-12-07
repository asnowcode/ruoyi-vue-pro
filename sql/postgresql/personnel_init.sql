BEGIN;

-- ============================================================================
-- 1. 全员花名册主表（中方 + 尼方 + 外籍第三方）
--    主键由 MyBatis-Plus 3.5.18.1 默认雪花发号器（@TableId(type = IdType.ASSIGN_ID)）生成，无 SEQUENCE
--    警告：禁止对本表运行 infra_codegen 覆盖代码
-- ============================================================================
CREATE TABLE IF NOT EXISTS personnel_employee (
    id                          bigint       NOT NULL PRIMARY KEY,

    -- 一、与芋道 system 模块的松耦合关联（dept_id 全员必填，复用 集团->尼日尔公司->部门->路->班组 树）
    user_id                     bigint       NULL,
    dept_id                     bigint       NOT NULL,
    post_id                     bigint       NULL,
    site_manager_user_id        bigint       NULL,

    -- 二、A 档静态身份字段（5 类共 7 列：常规编辑只读，仅超管 /correct-identity 可带审计原因纠错）
    chinese_name                varchar(64)  NULL,
    english_name                varchar(128) NULL,
    sex                         smallint     NOT NULL DEFAULT 0,
    birth_date                  date         NULL,
    blood_type                  varchar(16)  NULL,
    china_id_no                 varchar(32)  NULL,
    local_id_no                 varchar(64)  NULL,

    -- 三、B 档通用编号、国籍、护照、厂区与合同组织信息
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

    -- 四、雇佣生命周期、倒班考勤与现场位置（其中 duty_status、shift_arrival_date、vacation_date、work_location、living_camp 属于 C 档；/site-update 另允许修改 phone_no、remarks）
    employment_status           varchar(32)  NOT NULL DEFAULT 'ACTIVE',
    duty_status                 varchar(32)  NULL,
    shift_arrival_date          date         NULL,
    vacation_date               date         NULL,
    work_location               varchar(128) NULL,
    living_camp                 varchar(128) NULL,

    -- 五、准入合规与后勤
    medical_checkup             varchar(64)  NULL,
    overseas_security_training  varchar(64)  NULL,
    niger_work_approval_status  varchar(64)  NULL,
    uniform_size                varchar(32)  NULL,
    remarks                     text         NULL,

    -- 六、芋道 TenantBaseDO 标准字段
    creator                     varchar(64)  DEFAULT '',
    create_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater                     varchar(64)  DEFAULT '',
    update_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                     smallint     NOT NULL DEFAULT 0,
    tenant_id                   bigint       NOT NULL DEFAULT 0,

    CONSTRAINT chk_pe_sex               CHECK (sex IN (0, 1, 2)),
    CONSTRAINT chk_pe_emp_status        CHECK (employment_status IN ('ACTIVE', 'DEMOBILIZED')),
    CONSTRAINT chk_pe_nationality_blank CHECK (btrim(nationality) <> ''),
    CONSTRAINT chk_pe_employee_no_blank CHECK (employee_no IS NULL OR btrim(employee_no) <> ''),
    CONSTRAINT chk_pe_china_id_blank    CHECK (china_id_no IS NULL OR btrim(china_id_no) <> ''),
    CONSTRAINT chk_pe_local_id_blank    CHECK (local_id_no IS NULL OR btrim(local_id_no) <> ''),
    CONSTRAINT chk_pe_passport_blank    CHECK (passport_no IS NULL OR btrim(passport_no) <> '')
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_pe_user_id
    ON personnel_employee (tenant_id, user_id) WHERE user_id IS NOT NULL AND deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_pe_employee_no
    ON personnel_employee (tenant_id, employee_no) WHERE employee_no IS NOT NULL AND deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_pe_china_id_no
    ON personnel_employee (tenant_id, china_id_no) WHERE china_id_no IS NOT NULL AND deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_pe_local_id_no
    ON personnel_employee (tenant_id, local_id_no) WHERE local_id_no IS NOT NULL AND deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_pe_passport_no
    ON personnel_employee (tenant_id, passport_no) WHERE passport_no IS NOT NULL AND deleted = 0;

CREATE INDEX IF NOT EXISTS idx_pe_dept_id
    ON personnel_employee (tenant_id, dept_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pe_plant
    ON personnel_employee (tenant_id, plant) WHERE plant IS NOT NULL AND deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pe_site_manager_uid
    ON personnel_employee (tenant_id, site_manager_user_id) WHERE site_manager_user_id IS NOT NULL AND deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pe_nat_status
    ON personnel_employee (tenant_id, nationality, employment_status, duty_status) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pe_area_camp
    ON personnel_employee (tenant_id, area, living_camp) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pe_passport_end
    ON personnel_employee (tenant_id, passport_end_date) WHERE passport_end_date IS NOT NULL AND deleted = 0;

COMMENT ON TABLE  personnel_employee IS '人员花名册主表（全员：中方/尼方/外籍第三方，雪花主键）';
COMMENT ON COLUMN personnel_employee.user_id IS '关联 system_users.id（可空，开通系统账号后绑定）';
COMMENT ON COLUMN personnel_employee.dept_id IS '关联 system_dept.id（全员必填，复用 集团->尼日尔公司->部门->路->班组 组织树）';
COMMENT ON COLUMN personnel_employee.sex IS '性别（对齐 SexEnum：0=未知，1=男，2=女）';
COMMENT ON COLUMN personnel_employee.plant IS '所属厂区（字典 personnel_plant：如 PLANT_1 一厂、PLANT_2 二厂，按 area 自动推导）';
COMMENT ON COLUMN personnel_employee.area IS '初始入场/报到物理大区（合并 Area / Location）';
COMMENT ON COLUMN personnel_employee.work_location IS '具体工作地点/作业岗位区 (Work Location)';
COMMENT ON COLUMN personnel_employee.living_camp IS '当前活动居住营地 (Living Camp)';
COMMENT ON COLUMN personnel_employee.company IS '所属公司 (Company)';
COMMENT ON COLUMN personnel_employee.contractor IS '合同公司 (Contractor)';
COMMENT ON COLUMN personnel_employee.employment_status IS '在职状态：ACTIVE(在职)/DEMOBILIZED(已撤场)';
COMMENT ON COLUMN personnel_employee.duty_status IS '排班状态 (Status：当班/休假/待命等)';

-- ============================================================================
-- 2. 中方人员补充信息表（1 : 0..1，仅 nationality = 'Chinese'）
--    personnel_attribute 关联可扩展字典 personnel_cn_attribute，无硬编码枚举 CHECK
-- ============================================================================
CREATE TABLE IF NOT EXISTS personnel_employee_cn_profile (
    id                          bigint       NOT NULL PRIMARY KEY,
    employee_id                 bigint       NOT NULL,

    -- 一、组织与人事关系（hr_affiliated_unit 允许 NULL 以兼容专家/访客与现场空缺）
    personnel_attribute         varchar(32)  NOT NULL,
    enterprise_name             varchar(128) NULL,
    hr_affiliated_unit          varchar(128) NULL,
    department_name             varchar(128) NOT NULL,
    cn_position                 varchar(128) NOT NULL,

    -- 二、驻外与轮休（rotation_cycle 允许 NULL）
    is_in_project_country       boolean      NOT NULL DEFAULT TRUE,
    reported_camp_name          varchar(128) NULL,
    host_country_region         varchar(64)  NULL,
    host_country_city           varchar(64)  NULL,
    departure_abroad_date       date         NULL,
    rotation_cycle              varchar(64)  NULL,

    -- 三、国内联系与住址
    domestic_phone              varchar(32)  NOT NULL,
    domestic_province           varchar(64)  NULL,
    domestic_address            varchar(255) NULL,
    remarks                     text         NULL,

    -- 四、芋道 TenantBaseDO 标准字段
    creator                     varchar(64)  DEFAULT '',
    create_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater                     varchar(64)  DEFAULT '',
    update_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                     smallint     NOT NULL DEFAULT 0,
    tenant_id                   bigint       NOT NULL DEFAULT 0,

    CONSTRAINT chk_pecp_attr_blank          CHECK (btrim(personnel_attribute) <> ''),
    CONSTRAINT chk_pecp_dept_blank          CHECK (btrim(department_name) <> ''),
    CONSTRAINT chk_pecp_pos_blank           CHECK (btrim(cn_position) <> ''),
    CONSTRAINT chk_pecp_phone_blank         CHECK (btrim(domestic_phone) <> ''),
    CONSTRAINT chk_pecp_enterprise_blank    CHECK (enterprise_name IS NULL OR btrim(enterprise_name) <> ''),
    CONSTRAINT chk_pecp_hr_unit_blank       CHECK (hr_affiliated_unit IS NULL OR btrim(hr_affiliated_unit) <> ''),
    CONSTRAINT chk_pecp_rotation_blank      CHECK (rotation_cycle IS NULL OR btrim(rotation_cycle) <> ''),
    CONSTRAINT chk_pecp_in_country_camp     CHECK (NOT is_in_project_country OR (reported_camp_name IS NOT NULL AND btrim(reported_camp_name) <> ''))
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_pecp_employee_id
    ON personnel_employee_cn_profile (tenant_id, employee_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pecp_attr_country
    ON personnel_employee_cn_profile (tenant_id, personnel_attribute, is_in_project_country) WHERE deleted = 0;

COMMENT ON TABLE  personnel_employee_cn_profile IS '中方人员补充信息扩展表（仅 nationality = Chinese，雪花主键）';
COMMENT ON COLUMN personnel_employee_cn_profile.personnel_attribute IS '人员属性（字典 personnel_cn_attribute：CNPC/NON_CNPC/CENTRAL_SOE/PRIVATE_ENTERPRISE/EXPERT/VISITOR，可自定义扩展）';
COMMENT ON COLUMN personnel_employee_cn_profile.reported_camp_name IS '中方上报营地名（在项目所在国时必填；修改主表 living_camp 时自动同步）';
COMMENT ON COLUMN personnel_employee_cn_profile.hr_affiliated_unit IS '人事关系所在单位（允许 NULL 以兼容专家/访客）';
COMMENT ON COLUMN personnel_employee_cn_profile.rotation_cycle IS '轮休周期（允许 NULL）';

-- ============================================================================
-- 3. 签证、居留证与工作许可台账表（1 : N，中方 + 外籍第三方）
-- ============================================================================
CREATE TABLE IF NOT EXISTS personnel_employee_visa_permit (
    id                          bigint       NOT NULL PRIMARY KEY,
    employee_id                 bigint       NOT NULL,

    -- 一、证件分类、编号与护照快照
    permit_category             varchar(32)  NOT NULL,
    permit_sub_type             varchar(64)  NULL,
    permit_no                   varchar(64)  NULL,
    passport_no_snapshot        varchar(64)  NULL,
    issuing_country             varchar(64)  NOT NULL DEFAULT 'Niger',
    issuing_authority           varchar(128) NULL,

    -- 二、状态与有效期
    process_status              varchar(32)  NOT NULL DEFAULT 'VALID',
    is_current                  boolean      NOT NULL DEFAULT TRUE,
    application_date            date         NULL,
    issue_date                  date         NULL,
    effective_date              date         NULL,
    expiry_date                 date         NULL,
    entry_type                  varchar(32)  NULL,
    max_stay_days               integer      NULL,

    -- 三、预警去重与附件
    last_alert_threshold        integer      NULL,
    attachment_url              varchar(512) NULL,
    remarks                     text         NULL,

    -- 四、芋道 TenantBaseDO 标准字段
    creator                     varchar(64)  DEFAULT '',
    create_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater                     varchar(64)  DEFAULT '',
    update_time                 timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                     smallint     NOT NULL DEFAULT 0,
    tenant_id                   bigint       NOT NULL DEFAULT 0,

    CONSTRAINT chk_pevp_category
        CHECK (permit_category IN ('ENTRY_VISA', 'RESIDENCE_PERMIT', 'WORK_PERMIT')),
    CONSTRAINT chk_pevp_status
        CHECK (process_status IN ('APPLYING', 'VALID', 'EXPIRING', 'EXPIRED', 'CANCELLED')),
    CONSTRAINT chk_pevp_entry_type
        CHECK (entry_type IS NULL OR entry_type IN ('SINGLE', 'DOUBLE', 'MULTIPLE')),
    CONSTRAINT chk_pevp_permit_no_blank
        CHECK (permit_no IS NULL OR btrim(permit_no) <> '')
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_pevp_current_per_category
    ON personnel_employee_visa_permit (tenant_id, employee_id, permit_category)
    WHERE is_current = TRUE AND deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pevp_emp_cat
    ON personnel_employee_visa_permit (tenant_id, employee_id, permit_category) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pevp_expiry_scan
    ON personnel_employee_visa_permit (tenant_id, is_current, process_status, expiry_date) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pevp_permit_no
    ON personnel_employee_visa_permit (tenant_id, permit_no) WHERE permit_no IS NOT NULL AND deleted = 0;

COMMENT ON TABLE  personnel_employee_visa_permit IS '外籍与中方员工签证、居留证及工作许可台账表（1:N，雪花主键）';
COMMENT ON COLUMN personnel_employee_visa_permit.passport_no_snapshot IS '办签时依附的护照号快照';
COMMENT ON COLUMN personnel_employee_visa_permit.last_alert_threshold IS '最近已推送的预警天数档位（60/30/15/7/0）；修改 expiry_date 或 promote 时重置为 NULL';

COMMIT;
