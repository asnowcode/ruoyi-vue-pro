-- 人员模块独占 50101..50199；业务键与号段必须同时命中才清理。
BEGIN;

DELETE FROM system_role_menu WHERE menu_id BETWEEN 50101 AND 50199;
DELETE FROM system_menu WHERE id BETWEEN 50101 AND 50199
    AND (permission LIKE 'personnel:%' OR path IN ('/personnel', 'departments', 'employee', 'transfer', 'cn-profile', 'visa-permit', 'land-mobilization'));
DELETE FROM system_dict_data WHERE id BETWEEN 50101 AND 50199 AND dict_type LIKE 'personnel\_%' ESCAPE '\';
DELETE FROM system_dict_type WHERE id BETWEEN 50101 AND 50199 AND type LIKE 'personnel\_%' ESCAPE '\';
DELETE FROM system_notify_template WHERE id BETWEEN 50101 AND 50199 AND code IN ('personnel_visa_expiry_alert', 'personnel_transfer_accepted', 'personnel_transfer_rejected');
DELETE FROM infra_config WHERE id BETWEEN 50101 AND 50199 AND config_key LIKE 'personnel.%';
DELETE FROM infra_job WHERE id BETWEEN 50101 AND 50199 AND handler_name IN ('visaPermitExpiryAlertJob', 'personnelDailyArchiveJob');

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT id, name, permission, type, sort, parent_id, path, icon, component, component_name,
       0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0
FROM (VALUES
    (50101, '人员管理', '', 1, 3, 0, '/personnel', 'lucide:users', NULL, NULL),
    (50110, '人员花名册', '', 2, 1, 50101, 'employee', 'lucide:contact', 'personnel/employee/index', 'PersonnelEmployee'),
    (50105, '部门人员列表', '', 2, 2, 50101, 'departments', 'lucide:layout-list', 'personnel/department/index', 'PersonnelDepartment'),
    (50106, '人员动迁管理', '', 2, 3, 50101, 'transfer', 'lucide:arrow-right-left', 'personnel/transfer/index', 'PersonnelTransfer'),
    (50130, '中方人员档案', '', 2, 4, 50101, 'cn-profile', 'lucide:contact-round', 'personnel/cn-profile/index', 'PersonnelCnProfile'),
    (50140, '签证许可台账', '', 2, 5, 50101, 'visa-permit', 'lucide:book-open', 'personnel/visa-permit/index', 'PersonnelVisaPermit'),
    (50150, '营地部陆路动迁', '', 2, 6, 50101, 'land-mobilization', 'lucide:truck', 'personnel/land-mobilization/index', 'PersonnelLandMobilization'),
    (50111, '查询人员', 'personnel:employee:query', 3, 1, 50110, '', '', NULL, NULL),
    (50113, '新增人员', 'personnel:employee:create', 3, 2, 50110, '', '', NULL, NULL),
    (50114, '编辑人员', 'personnel:employee:update', 3, 3, 50110, '', '', NULL, NULL),
    (50117, '人员离岗', 'personnel:employee:demobilize', 3, 4, 50110, '', '', NULL, NULL),
    (50118, '人员返岗', 'personnel:employee:reactivate', 3, 5, 50110, '', '', NULL, NULL),
    (50119, '删除人员', 'personnel:employee:delete', 3, 6, 50110, '', '', NULL, NULL),
    (50120, '导入人员', 'personnel:employee:import', 3, 7, 50110, '', '', NULL, NULL),
    (50124, '导出花名册', 'personnel:employee:export', 3, 8, 50110, '', '', NULL, NULL),
    (50161, '查询动迁', 'personnel:transfer:query', 3, 1, 50106, '', '', NULL, NULL),
    (50162, '发起动迁', 'personnel:transfer:create', 3, 2, 50106, '', '', NULL, NULL),
    (50163, '确认接收', 'personnel:transfer:accept', 3, 3, 50106, '', '', NULL, NULL),
    (50164, '拒绝动迁', 'personnel:transfer:reject', 3, 4, 50106, '', '', NULL, NULL),
    (50165, '撤回动迁', 'personnel:transfer:cancel', 3, 5, 50106, '', '', NULL, NULL),
    (50166, '强制取消', 'personnel:transfer:force-cancel', 3, 6, 50106, '', '', NULL, NULL)
) AS seed(id, name, permission, type, sort, parent_id, path, icon, component, component_name);

INSERT INTO system_dict_type (id, name, type, status, creator, create_time, updater, update_time, deleted)
SELECT id, name, type, 0, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0
FROM (VALUES
    (50101, '人员在职状态', 'personnel_employment_status'),
    (50102, '人员排班状态', 'personnel_duty_status'),
    (50103, '人员血型', 'personnel_blood_type'),
    (50104, '人员国籍', 'personnel_nationality'),
    (50105, '所属厂区', 'personnel_plant'),
    (50106, '人员类别', 'personnel_type'),
    (50107, '人员动迁状态', 'personnel_transfer_status')
) AS seed(id, name, type);

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, creator, create_time, updater, update_time, deleted)
SELECT id, sort, label, value, dict_type, 0, '', 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0
FROM (VALUES
    (50101, 1, '在职', 'ACTIVE', 'personnel_employment_status'),
    (50102, 2, '已离岗', 'DEMOBILIZED', 'personnel_employment_status'),
    (50103, 1, '在岗（白班）', 'ON_DUTY_DAY', 'personnel_duty_status'),
    (50104, 2, '在岗（夜班）', 'ON_DUTY_NIGHT', 'personnel_duty_status'),
    (50105, 3, '休假', 'ON_LEAVE', 'personnel_duty_status'),
    (50106, 4, '待命', 'ON_HOLD', 'personnel_duty_status'),
    (50107, 1, 'A', 'A', 'personnel_blood_type'),
    (50108, 2, 'B', 'B', 'personnel_blood_type'),
    (50109, 3, 'AB', 'AB', 'personnel_blood_type'),
    (50110, 4, 'O', 'O', 'personnel_blood_type'),
    (50111, 5, 'UNKNOWN', 'UNKNOWN', 'personnel_blood_type'),
    (50112, 1, '中国', 'Chinese', 'personnel_nationality'),
    (50113, 2, '尼日尔', 'Nigerien', 'personnel_nationality'),
    (50114, 3, '巴基斯坦', 'Pakistani', 'personnel_nationality'),
    (50115, 4, '印度', 'Indian', 'personnel_nationality'),
    (50116, 5, '尼日利亚', 'Nigerian', 'personnel_nationality'),
    (50117, 6, '苏丹', 'Sudanese', 'personnel_nationality'),
    (50118, 7, '埃及', 'Egyptian', 'personnel_nationality'),
    (50119, 1, '一厂', 'PLANT_1', 'personnel_plant'),
    (50120, 2, '二厂', 'PLANT_2', 'personnel_plant'),
    (50121, 1, '自有/直编', 'OWN_DIRECT', 'personnel_type'),
    (50122, 2, '部门直管承包商', 'DEPT_MANAGED_CONTRACTOR', 'personnel_type'),
    (50123, 3, '纯承包商/属地管理', 'PURE_CONTRACTOR', 'personnel_type'),
    (50124, 1, '待确认', 'PENDING', 'personnel_transfer_status'),
    (50125, 2, '已接收', 'ACCEPTED', 'personnel_transfer_status'),
    (50126, 3, '已拒绝', 'REJECTED', 'personnel_transfer_status'),
    (50127, 4, '已取消', 'CANCELLED', 'personnel_transfer_status')
) AS seed(id, sort, label, value, dict_type);

-- The area-locations-json config exceeds the platform's varchar(500) limit.
ALTER TABLE infra_config ALTER COLUMN value TYPE text;
INSERT INTO infra_config (id, category, type, name, config_key, value, visible, creator, create_time, updater, update_time, deleted)
SELECT id, 'personnel', 2, name, config_key, value, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0
FROM (VALUES
    (50101, '片区与工作地点', 'personnel.topology.area-locations-json', '[{"areaCode":"Goumeri","plantCode":"PLANT_1","workLocations":["Goumeri-CAMP","Goumeri-CPF","Goumeri Power Plant","Dougoule-FPF","Goumeri & Dougoule Field","Goumeri"]},{"areaCode":"Sokor","plantCode":"PLANT_1","workLocations":["Sokor-FPF","Sokor-FPF PP","Sokor-FSF","Sokor-CAMP"]},{"areaCode":"Jaouro","plantCode":"PLANT_1","workLocations":["Jaouro-CAMP","Jaouro-FPF","Jaouro Airport","Faringa-FPF","Faringa-FSF","Faringa-CAMP"]},{"areaCode":"Dibeilla","plantCode":"PLANT_2","workLocations":["Dibeilla-CPF","Dibeilla-FPF","Dibeilla-CAMP","Dibeilla Field"]},{"areaCode":"Koulele","plantCode":"PLANT_2","workLocations":["Koulele-CPF","Koulele-FPF","Koulele-CAMP","Koulele Field"]},{"areaCode":"Niamey","plantCode":null,"workLocations":["Niamey Office","Niamey"]}]'),
    (50102, '休假预警规则', 'personnel.vacation.rules-json', '{"chineseMonths":2,"nonChineseDays":35,"warningLeadDays":7}')
) AS seed(id, name, config_key, value);

INSERT INTO system_notify_template (id, name, code, nickname, content, type, params, status, creator, create_time, updater, update_time, deleted)
SELECT id, name, code, '人员管理', content, 1, params, 0, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0
FROM (VALUES
    (50102, '动迁已接收', 'personnel_transfer_accepted', '员工{employeeName}（{employeeNo}）已从{sourceArea}动迁至{targetArea}，工作地点：{targetWorkLocation}，原因：{reason}。', '["employeeName","employeeNo","sourceArea","targetArea","targetWorkLocation","reason"]'),
    (50103, '动迁被拒绝', 'personnel_transfer_rejected', '员工{employeeName}（{employeeNo}）转入{targetArea}的动迁申请被拒绝，原因：{rejectReason}。', '["employeeName","employeeNo","targetArea","rejectReason"]')
) AS seed(id, name, code, content, params);

INSERT INTO infra_job (id, name, status, handler_name, handler_param, cron_expression, retry_count, retry_interval, monitor_timeout, creator, create_time, updater, update_time, deleted)
VALUES (50102, '人员每日归档', 1, 'personnelDailyArchiveJob', NULL, '0 0,30 21,22,23 * * ?', 0, 0, 0,
        'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0);

-- Tenant 1 is the company tenant: keep the 100-based org tree as the single root,
-- preserve existing leader_user_id on 100/101/103/106/112, migrate any legacy/50101..50111 refs,
-- and remove obsolete placeholder/duplicate dept rows so re-running never creates a second root.
INSERT INTO system_dept (id, name, parent_id, sort, status, tenant_id)
VALUES
    (100, '尼日尔公司', 0, 0, 0, 1),
    (101, '生产部', 100, 1, 0, 1),
    (102, '管道部', 100, 2, 0, 1),
    (118, '营地部', 100, 3, 0, 1),
    (122, '作业部', 100, 4, 0, 1),
    (123, '承包商', 100, 5, 0, 1),
    (103, '管理层', 101, 1, 0, 1),
    (106, '运行路', 101, 2, 0, 1),
    (112, '维护路', 101, 3, 0, 1),
    (120, '电站路', 101, 4, 0, 1),
    (121, '工程师路', 101, 5, 0, 1),
    (124, '生产支持', 101, 6, 0, 1),
    (125, '生产路', 101, 7, 0, 1),
    (126, '厂家技服人员', 101, 8, 0, 1),
    (127, '培训路', 101, 9, 0, 1)
ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, parent_id = EXCLUDED.parent_id,
    sort = EXCLUDED.sort, status = 0, deleted = 0, tenant_id = 1, update_time = CURRENT_TIMESTAMP;

UPDATE personnel_employee SET dept_id = CASE dept_id
    WHEN 50101 THEN 100
    WHEN 50102 THEN 101
    WHEN 50103 THEN 102
    WHEN 50104 THEN 118
    WHEN 50105 THEN 122
    WHEN 50106 THEN 123
    WHEN 50107 THEN 103
    WHEN 50108 THEN 106
    WHEN 50109 THEN 112
    WHEN 50110 THEN 120
    WHEN 50111 THEN 121
    ELSE dept_id
END
WHERE dept_id BETWEEN 50101 AND 50111;

UPDATE personnel_daily_archive SET dept_id = CASE dept_id
    WHEN 50101 THEN 100
    WHEN 50102 THEN 101
    WHEN 50103 THEN 102
    WHEN 50104 THEN 118
    WHEN 50105 THEN 122
    WHEN 50106 THEN 123
    WHEN 50107 THEN 103
    WHEN 50108 THEN 106
    WHEN 50109 THEN 112
    WHEN 50110 THEN 120
    WHEN 50111 THEN 121
    ELSE dept_id
END
WHERE dept_id BETWEEN 50101 AND 50111;

UPDATE system_users SET dept_id = CASE dept_id
    WHEN 104 THEN 101
    WHEN 105 THEN 121
    WHEN 107 THEN 101
    WHEN 108 THEN 102
    WHEN 109 THEN 102
    WHEN 50101 THEN 100
    WHEN 50102 THEN 101
    WHEN 50103 THEN 102
    WHEN 50104 THEN 118
    WHEN 50105 THEN 122
    WHEN 50106 THEN 123
    WHEN 50107 THEN 103
    WHEN 50108 THEN 106
    WHEN 50109 THEN 112
    WHEN 50110 THEN 120
    WHEN 50111 THEN 121
    ELSE dept_id
END
WHERE tenant_id = 1 AND (dept_id IN (104, 105, 107, 108, 109) OR dept_id BETWEEN 50101 AND 50111);

DO $$
BEGIN
    IF to_regclass('public.pms_project') IS NOT NULL THEN
        UPDATE pms_project SET dept_id = CASE dept_id
            WHEN 104 THEN 101
            WHEN 105 THEN 121
            WHEN 107 THEN 101
            WHEN 108 THEN 102
            WHEN 109 THEN 102
            WHEN 50101 THEN 100
            WHEN 50102 THEN 101
            WHEN 50103 THEN 102
            WHEN 50104 THEN 118
            WHEN 50105 THEN 122
            WHEN 50106 THEN 123
            WHEN 50107 THEN 103
            WHEN 50108 THEN 106
            WHEN 50109 THEN 112
            WHEN 50110 THEN 120
            WHEN 50111 THEN 121
            ELSE dept_id
        END
        WHERE dept_id IN (104, 105, 107, 108, 109) OR dept_id BETWEEN 50101 AND 50111;
    END IF;
    IF to_regclass('public.system_dept_seq') IS NOT NULL THEN
        PERFORM setval('system_dept_seq', GREATEST((SELECT COALESCE(MAX(id), 127) FROM system_dept WHERE id < 50101), 127));
    END IF;
END $$;

DELETE FROM system_dept
WHERE tenant_id = 1
  AND (id IN (104, 105, 107, 108, 109) OR id BETWEEN 50101 AND 50111);

INSERT INTO system_role (id, name, code, sort, data_scope, status, type, tenant_id)
SELECT id, name, code, sort, 1, 0, 2, 1
FROM (VALUES
    (50101, '人员管理员', 'personnel_admin', 1),
    (50102, '一厂维护人', 'personnel_plant1_maintainer', 2),
    (50103, '二厂维护人', 'personnel_plant2_maintainer', 3),
    (50104, 'Niamey维护人', 'personnel_niamey_maintainer', 4),
    (50105, 'Goumeri片长', 'personnel_area_chief_goumeri', 5),
    (50106, 'Sokor片长', 'personnel_area_chief_sokor', 6),
    (50107, 'Jaouro片长', 'personnel_area_chief_jaouro', 7),
    (50108, 'Dibeilla片长', 'personnel_area_chief_dibeilla', 8),
    (50109, 'Koulele片长', 'personnel_area_chief_koulele', 9),
    (50110, 'Niamey片长', 'personnel_area_chief_niamey', 10),
    (50111, '部门领导', 'personnel_dept_leader', 11),
    (50112, '现场监督', 'personnel_field_supervisor', 12),
    (50113, 'HR', 'personnel_hr', 13)
) AS seed(id, name, code, sort)
ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, code = EXCLUDED.code,
    sort = EXCLUDED.sort, status = 0, deleted = 0, tenant_id = 1, update_time = CURRENT_TIMESTAMP;

-- Role-menu IDs come from the sequence RoleMenuDO uses, so app inserts never collide.
INSERT INTO system_role_menu (id, role_id, menu_id, tenant_id)
SELECT nextval('system_role_menu_seq'),
       r.id, m.id, r.tenant_id
FROM system_role r CROSS JOIN system_menu m
WHERE r.id BETWEEN 50101 AND 50113 AND r.code LIKE 'personnel\_%' ESCAPE '\'
  AND m.id BETWEEN 50101 AND 50199
  AND (r.code = 'personnel_admin'
       OR m.type IN (1, 2)
       OR m.permission IN ('personnel:employee:query', 'personnel:transfer:query')
       OR (r.code = 'personnel_hr'
           AND m.permission IN ('personnel:employee:create', 'personnel:employee:update', 'personnel:employee:demobilize', 'personnel:employee:reactivate', 'personnel:employee:import', 'personnel:employee:export'))
       OR (r.code IN ('personnel_plant1_maintainer', 'personnel_plant2_maintainer', 'personnel_niamey_maintainer')
           AND m.permission IN ('personnel:employee:create', 'personnel:employee:update', 'personnel:employee:delete', 'personnel:employee:import', 'personnel:employee:export', 'personnel:transfer:create', 'personnel:transfer:accept', 'personnel:transfer:reject', 'personnel:transfer:cancel'))
       OR (r.code = 'personnel_dept_leader' AND m.permission = 'personnel:employee:export'));


-- Dedicated position-to-section mapping table (1:1 auto-mapping for Production Dept 101).
CREATE TABLE IF NOT EXISTS personnel_position_section (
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
CREATE UNIQUE INDEX IF NOT EXISTS uk_pps_dept_position ON personnel_position_section (tenant_id, dept_id, position_name) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pps_section_dept ON personnel_position_section (tenant_id, section_dept_id) WHERE deleted = 0;

DELETE FROM personnel_position_section WHERE tenant_id = 1 AND id BETWEEN 501001 AND 501199;
INSERT INTO personnel_position_section (id, dept_id, position_name, section_code, section_name, section_dept_id, sort, status, remark, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id, dept_id, position_name, section_code, section_name, section_dept_id, sort, status, remark, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES
    (501001, 101, 'Deputy Manager', 'MNG', '管理层', 103, 1, 0, '无冲突（12.03 原表与 12.10 统计表一致）'),
    (501002, 101, 'Manager', 'MNG', '管理层', 103, 2, 0, '新增自 12.10 统计表'),
    (501003, 101, 'FOC', 'MNG', '管理层', 103, 3, 0, '新增自 12.10 统计表'),
    (501004, 101, 'General Prod. Coordinator', 'PROD_SUPPORT', '生产支持', 124, 4, 0, '无冲突'),
    (501005, 101, 'Foreman Assistant-FSF', 'PROD_SUPPORT', '生产支持', 124, 5, 0, '已确认归属生产支持（原运行路同名项已移除，冲突已消除）'),
    (501006, 101, 'Production Coordinator', 'PROD_SUPPORT', '生产支持', 124, 6, 0, '无冲突（12.03 原表与 12.10 统计表一致）'),
    (501007, 101, 'Production Support Supervisor', 'PROD_SUPPORT', '生产支持', 124, 7, 0, '无冲突'),
    (501008, 101, 'Technical Support SH', 'PROD_SUPPORT', '生产支持', 124, 8, 0, '无冲突（12.03 原表与 12.10 统计表一致）'),
    (501009, 101, 'Production Support Superintendent', 'PROD_SUPPORT', '生产支持', 124, 9, 0, '新增自 12.10 统计表'),
    (501010, 101, 'General Coordinator', 'PROD_SUPPORT', '生产支持', 124, 10, 0, '新增自 12.10 统计表'),
    (501011, 101, 'Senior Production Coordinator', 'PROD_SUPPORT', '生产支持', 124, 11, 0, '新增自 12.10 统计表'),
    (501012, 101, 'Goumeri CPF Senior Operator', 'OPS', '运行路', 106, 12, 0, '无冲突'),
    (501013, 101, 'Faringa FSF Operator', 'OPS', '运行路', 106, 13, 0, '无冲突'),
    (501014, 101, 'FSF Senior Operator', 'OPS', '运行路', 106, 14, 0, '无冲突'),
    (501015, 101, 'Goumeri CPF Operator', 'OPS', '运行路', 106, 15, 0, '无冲突'),
    (501016, 101, 'Faringa FPF Operator', 'OPS', '运行路', 106, 16, 0, '无冲突'),
    (501017, 101, 'Production Operator-FSF', 'OPS', '运行路', 106, 17, 0, '无冲突'),
    (501018, 101, 'Dougoule FPF  Operator', 'OPS', '运行路', 106, 18, 0, '原表含双空格'),
    (501019, 101, 'Goumeri Lab Technician', 'OPS', '运行路', 106, 19, 0, '无冲突'),
    (501020, 101, 'FPF CCR Operator', 'OPS', '运行路', 106, 20, 0, '无冲突'),
    (501021, 101, 'Goumeri CPF CCR Operator', 'OPS', '运行路', 106, 21, 0, '无冲突'),
    (501022, 101, 'Production Operator-FPF', 'OPS', '运行路', 106, 22, 0, '无冲突'),
    (501023, 101, 'Faringa FPF CCR Operator', 'OPS', '运行路', 106, 23, 0, '无冲突'),
    (501024, 101, 'Foreman', 'OPS', '运行路', 106, 24, 0, '无冲突'),
    (501025, 101, 'FPF Senior Operator', 'OPS', '运行路', 106, 25, 0, '无冲突'),
    (501026, 101, 'FSF  Foreman', 'OPS', '运行路', 106, 26, 0, '原表含双空格'),
    (501027, 101, 'Dougoule FPF CCR Operator', 'OPS', '运行路', 106, 27, 0, '无冲突'),
    (501028, 101, 'Faringa FPF /FSF Operator', 'OPS', '运行路', 106, 28, 0, '无冲突'),
    (501029, 101, 'Foreman Assistant-CPF', 'OPS', '运行路', 106, 29, 0, '无冲突'),
    (501030, 101, 'FPF CCR Senior Operator', 'OPS', '运行路', 106, 30, 0, '已规范首字母大写'),
    (501031, 101, 'FPF Operator', 'OPS', '运行路', 106, 31, 0, '无冲突'),
    (501032, 101, 'Goumeri FSF Operator', 'OPS', '运行路', 106, 32, 0, '无冲突'),
    (501033, 101, 'Goumeri Lab Test', 'OPS', '运行路', 106, 33, 0, '无冲突'),
    (501034, 101, 'Operator', 'OPS', '运行路', 106, 34, 0, '无冲突'),
    (501035, 101, 'QHSE Engineer', 'OPS', '运行路', 106, 35, 0, '无冲突（12.03 原表与 12.10 统计表一致）'),
    (501036, 101, 'Sokor Lab Operator', 'OPS', '运行路', 106, 36, 0, '无冲突'),
    (501037, 101, 'Agadi FSF Operator', 'OPS', '运行路', 106, 37, 0, '无冲突'),
    (501038, 101, 'Faringa FPF Foreman', 'OPS', '运行路', 106, 38, 0, '无冲突'),
    (501039, 101, 'Faringa FPF Senior Operator', 'OPS', '运行路', 106, 39, 0, '无冲突'),
    (501040, 101, 'Faringa FSF Foreman', 'OPS', '运行路', 106, 40, 0, '无冲突'),
    (501041, 101, 'Faringa FSF Senior Operator', 'OPS', '运行路', 106, 41, 0, '无冲突'),
    (501042, 101, 'Faringa Supervisor', 'OPS', '运行路', 106, 42, 0, '无冲突'),
    (501043, 101, 'FSF Operator', 'OPS', '运行路', 106, 43, 0, '无冲突'),
    (501044, 101, 'Goumeri CCR Senior Operator', 'OPS', '运行路', 106, 44, 0, '无冲突'),
    (501045, 101, 'Goumeri Lab Chemistry', 'OPS', '运行路', 106, 45, 0, '无冲突'),
    (501046, 101, 'Goumeri Lab Supervisor', 'OPS', '运行路', 106, 46, 0, '无冲突'),
    (501047, 101, 'Process Engineer', 'OPS', '运行路', 106, 47, 0, '原 12.03 表为 process Engineer，已按 12.10 统计表规范大写并合并'),
    (501048, 101, 'Sokor FPF CCR Operator', 'OPS', '运行路', 106, 48, 0, '无冲突'),
    (501049, 101, 'Sokor FPF Operator', 'OPS', '运行路', 106, 49, 0, '无冲突'),
    (501050, 101, 'Supervisor Assistant', 'OPS', '运行路', 106, 50, 0, '无冲突'),
    (501051, 101, 'Operation Supervisor', 'OPS', '运行路', 106, 51, 0, '新增自 12.10 统计表'),
    (501052, 101, 'Production Supervisor', 'OPS', '运行路', 106, 52, 0, '新增自 12.10 统计表'),
    (501053, 101, 'LAB Supervisor', 'OPS', '运行路', 106, 53, 0, '新增自 12.10 统计表'),
    (501054, 101, 'Operation Engineer', 'OPS', '运行路', 106, 54, 0, '新增自 12.10 统计表'),
    (501055, 101, 'Senior Operator-CCR', 'OPS', '运行路', 106, 55, 0, '新增自 12.10 统计表'),
    (501056, 101, 'Senior Operator-Station', 'OPS', '运行路', 106, 56, 0, '新增自 12.10 统计表'),
    (501057, 101, 'Production Engineer', 'PROD', '生产路', 125, 57, 0, '已确认归属生产路（原 12.10 统计表工程师路同名项已移除，冲突已消除）'),
    (501058, 101, 'Planner', 'PROD', '生产路', 125, 58, 0, '原表拼写 `Planer` 已更正为 `Planner`，归属生产路'),
    (501059, 101, 'Planning Section Head', 'PROD', '生产路', 125, 59, 0, '无冲突'),
    (501060, 101, 'Technical Support', 'PROD', '生产路', 125, 60, 0, '无冲突'),
    (501061, 101, 'Electrical Technician', 'MAINT', '维护路', 112, 61, 0, '原表无冲突（后期二厂测试数据曾与电站路冲突，待真数据替代）；12.10 统计表一致'),
    (501062, 101, 'Mechanical Technician', 'MAINT', '维护路', 112, 62, 0, '无冲突（12.03 原表与 12.10 统计表一致）'),
    (501063, 101, 'Instrument Technician', 'MAINT', '维护路', 112, 63, 0, '无冲突（12.03 原表与 12.10 统计表一致）'),
    (501064, 101, 'Instrument Foreman', 'MAINT', '维护路', 112, 64, 0, '无冲突'),
    (501065, 101, 'Mechanical Foreman', 'MAINT', '维护路', 112, 65, 0, '无冲突'),
    (501066, 101, 'Supervisor', 'MAINT', '维护路', 112, 66, 0, '原运行路误填的 `Supervisor` 已删除，现仅归维护路（无跨路冲突）'),
    (501067, 101, 'Electrical Foreman', 'MAINT', '维护路', 112, 67, 0, '原表无冲突（后期二厂测试数据曾与电站路冲突，待真数据替代）'),
    (501068, 101, 'Maintenance Superintendent', 'MAINT', '维护路', 112, 68, 0, '无冲突（12.03 原表与 12.10 统计表一致）'),
    (501069, 101, 'Maintenance Planner', 'MAINT', '维护路', 112, 69, 0, '无冲突'),
    (501070, 101, 'System Engineer', 'MAINT', '维护路', 112, 70, 0, '已清除不可见空格并规范 `E` 大写，统一归属维护路（原厂家技服同名项已移除）；12.10 统计表一致'),
    (501071, 101, 'Welder Operator', 'MAINT', '维护路', 112, 71, 0, '无冲突'),
    (501072, 101, 'Anti-Corrosion Engineer', 'MAINT', '维护路', 112, 72, 0, '无冲突（12.03 原表与 12.10 统计表一致）'),
    (501073, 101, 'Integrity Engineer', 'MAINT', '维护路', 112, 73, 0, '无冲突'),
    (501074, 101, 'Power Plant Engineer', 'MAINT', '维护路', 112, 74, 0, '未重名，但名称语义偏向电站路（建议后续确认）'),
    (501075, 101, 'Mechanical Team Leader', 'MAINT', '维护路', 112, 75, 0, '新增自 12.10 统计表'),
    (501076, 101, 'Electrical Team Leader', 'MAINT', '维护路', 112, 76, 0, '新增自 12.10 统计表'),
    (501077, 101, 'Instrument Team Leader', 'MAINT', '维护路', 112, 77, 0, '新增自 12.10 统计表'),
    (501078, 101, 'Mechanical Assistant Technician', 'MAINT', '维护路', 112, 78, 0, '新增自 12.10 统计表'),
    (501079, 101, 'Electrical Assistant Technician', 'MAINT', '维护路', 112, 79, 0, '新增自 12.10 统计表'),
    (501080, 101, 'Instrument Assistant Technician', 'MAINT', '维护路', 112, 80, 0, '新增自 12.10 统计表'),
    (501081, 101, 'Maintenance Supervisor', 'MAINT', '维护路', 112, 81, 0, '新增自 12.10 统计表'),
    (501082, 101, 'Mechanical Engineer', 'MAINT', '维护路', 112, 82, 0, '新增自 12.10 统计表'),
    (501083, 101, 'Electrical Engineer', 'MAINT', '维护路', 112, 83, 0, '新增自 12.10 统计表'),
    (501084, 101, 'Instrument Engineer', 'MAINT', '维护路', 112, 84, 0, '新增自 12.10 统计表'),
    (501085, 101, 'Maintenance Planning Engineer', 'MAINT', '维护路', 112, 85, 0, '新增自 12.10 统计表'),
    (501086, 101, 'Digitalization Engineer', 'MAINT', '维护路', 112, 86, 0, '新增自 12.10 统计表'),
    (501087, 101, 'Sokor-FPF PP - Jichai  Operator', 'PWR', '电站路', 120, 87, 0, '原表含双空格'),
    (501088, 101, 'Goumeri Power Plant TL-Technician', 'PWR', '电站路', 120, 88, 0, '同路连字符变体（与 `Goumeri Power Plant TL  Technician` 疑似同岗）'),
    (501089, 101, 'Goumeri Power Plant Operator', 'PWR', '电站路', 120, 89, 0, '无冲突'),
    (501090, 101, 'Sokor-FPF PP - Jichai  Mechanical Engineer', 'PWR', '电站路', 120, 90, 0, '同路拼写变体（双空格 + 大写 `E`，与下方小写 `engineer` 疑似同岗）'),
    (501091, 101, 'Sokor-FPF PP -TL  Technician', 'PWR', '电站路', 120, 91, 0, '原表含双空格'),
    (501092, 101, 'Goumeri Power Plant TL  Technician', 'PWR', '电站路', 120, 92, 0, '同路空格变体（与 `Goumeri Power Plant TL-Technician` 疑似同岗）'),
    (501093, 101, 'Sokor-FPF PP - Jichai Electrical Engineer', 'PWR', '电站路', 120, 93, 0, '同路拼写变体（单空格，与下方双空格项疑似同岗）'),
    (501094, 101, 'Sokor-FPF PP - Jichai Maintenance Team Leader', 'PWR', '电站路', 120, 94, 0, '无冲突'),
    (501095, 101, 'Goumeri Power Plant Foreman', 'PWR', '电站路', 120, 95, 0, '无冲突'),
    (501096, 101, 'Goumeri Power Plant Instrument  Expert', 'PWR', '电站路', 120, 96, 0, '原表含双空格'),
    (501097, 101, 'Goumeri Power Plant Project Manager', 'PWR', '电站路', 120, 97, 0, '已规范首字母大写'),
    (501098, 101, 'Goumeri Power Plant Superintendent', 'PWR', '电站路', 120, 98, 0, '无冲突'),
    (501099, 101, 'Sokor-FPF PP - Jichai  Operation Foreman', 'PWR', '电站路', 120, 99, 0, '原表含双空格'),
    (501100, 101, 'Sokor-FPF PP - Jichai  TL Team Leader', 'PWR', '电站路', 120, 100, 0, '原表含双空格'),
    (501101, 101, 'Sokor-FPF PP - Jichai Mechanical Engineer', 'PWR', '电站路', 120, 101, 0, '同路拼写变体（单空格，与上方双空格项疑似同岗（已规范首字母大写））'),
    (501102, 101, 'Sokor-FPF PP - Jichai Supervisor', 'PWR', '电站路', 120, 102, 0, '无冲突'),
    (501103, 101, 'Sokor-FPF PP -Mechanical', 'PWR', '电站路', 120, 103, 0, '原表连字符后无空格'),
    (501104, 101, 'Goumeri Power Plant Electric  Engineer', 'PWR', '电站路', 120, 104, 0, '原表含双空格'),
    (501105, 101, 'Goumeri Power Plant Electrical  Expert', 'PWR', '电站路', 120, 105, 0, '原表含双空格'),
    (501106, 101, 'Goumeri Power Plant Mechanical  Expert', 'PWR', '电站路', 120, 106, 0, '原表含双空格'),
    (501107, 101, 'Goumeri Power Plant Supervisor', 'PWR', '电站路', 120, 107, 0, '无冲突'),
    (501108, 101, 'Goumeri Power Plant TL Team Leader', 'PWR', '电站路', 120, 108, 0, '无冲突'),
    (501109, 101, 'Sokor PP - Jichai Instrument Engineer', 'PWR', '电站路', 120, 109, 0, '原表缺 `-FPF`（与下方 `Sokor-FPF` 项疑似同岗）'),
    (501110, 101, 'Sokor-FPF PP - Jichai  Electrical Engineer', 'PWR', '电站路', 120, 110, 0, '同路拼写变体（双空格，与上方单空格项疑似同岗）'),
    (501111, 101, 'Sokor-FPF PP - Jichai  Instrument Engineer', 'PWR', '电站路', 120, 111, 0, '原表含双空格（与上方缺 `-FPF` 项疑似同岗）'),
    (501112, 101, 'Sokor-FPF PP - Jichai TL Technician', 'PWR', '电站路', 120, 112, 0, '无冲突'),
    (501113, 101, 'PP & TL Superintendent', 'PWR', '电站路', 120, 113, 0, '新增自 12.10 统计表'),
    (501114, 101, 'Solar Mechanic Engineer', 'PWR', '电站路', 120, 114, 0, '新增自 12.10 统计表（原表多电站重复 3 处，已去重合并）'),
    (501115, 101, 'Solar Electric Engineer', 'PWR', '电站路', 120, 115, 0, '新增自 12.10 统计表（原表多电站重复 3 处，已去重合并）'),
    (501116, 101, 'Solar Operation Foreman', 'PWR', '电站路', 120, 116, 0, '新增自 12.10 统计表（原表多电站重复 3 处，已去重合并）'),
    (501117, 101, 'Solar Operator', 'PWR', '电站路', 120, 117, 0, '新增自 12.10 统计表（原表多电站重复 3 处，已去重合并）'),
    (501118, 101, 'TL Team Leader', 'PWR', '电站路', 120, 118, 0, '新增自 12.10 统计表（原表多电站重复 3 处，已去重合并）'),
    (501119, 101, 'TL Technician', 'PWR', '电站路', 120, 119, 0, '新增自 12.10 统计表（原表多电站重复 3 处，已去重合并）'),
    (501120, 101, 'Solar Maintenance Team Leader', 'PWR', '电站路', 120, 120, 0, '新增自 12.10 统计表（原表多电站重复 2 处，已去重合并）'),
    (501121, 101, 'Solar Instrument Engineer', 'PWR', '电站路', 120, 121, 0, '新增自 12.10 统计表（原表多电站重复 2 处，已去重合并）'),
    (501122, 101, 'Power Plant Supervisor', 'PWR', '电站路', 120, 122, 0, '新增自 12.10 统计表'),
    (501123, 101, 'Engineering Superintendent', 'ENG', '工程师路', 121, 123, 0, '新增自 12.10 统计表'),
    (501124, 101, 'Gas Well Engineer', 'ENG', '工程师路', 121, 124, 0, '新增自 12.10 统计表'),
    (501125, 101, 'Training Engineer', 'ENG', '工程师路', 121, 125, 0, '新增自 12.10 统计表'),
    (501126, 101, 'Production Field Engineer', 'ENG', '工程师路', 121, 126, 0, '新增自 12.10 统计表'),
    (501127, 101, 'Senior Operator-Field', 'ENG', '工程师路', 121, 127, 0, '新增自 12.10 统计表'),
    (501128, 101, 'Electric Pump Engineer', 'VENDOR_TECH', '厂家技服人员', 126, 128, 0, '无冲突'),
    (501129, 101, 'Chemical Technician', 'VENDOR_TECH', '厂家技服人员', 126, 129, 0, '无冲突'),
    (501130, 101, 'ESP Engineer', 'VENDOR_TECH', '厂家技服人员', 126, 130, 0, '无冲突'),
    (501131, 101, 'Technician Support', 'VENDOR_TECH', '厂家技服人员', 126, 131, 0, '无冲突'),
    (501132, 101, 'Flow Meter Engineer', 'VENDOR_TECH', '厂家技服人员', 126, 132, 0, '无冲突')
) AS seed(id, dept_id, position_name, section_code, section_name, section_dept_id, sort, status, remark);


-- Employee multi-select certificates column + dedicated certificate type table (12 canonical options).
ALTER TABLE personnel_employee ADD COLUMN IF NOT EXISTS certificates varchar(500) NULL;

CREATE TABLE IF NOT EXISTS personnel_certificate_type (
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
CREATE UNIQUE INDEX IF NOT EXISTS uk_pct_code ON personnel_certificate_type (tenant_id, code) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_pct_name ON personnel_certificate_type (tenant_id, name) WHERE deleted = 0;

DELETE FROM personnel_certificate_type WHERE tenant_id = 1 AND id BETWEEN 501201 AND 501299;
INSERT INTO personnel_certificate_type (id, code, name, english_name, sort, status, remark, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id, code, name, english_name, sort, status, remark, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES
    (501201, 'ELECTRICIAN', '电工证', 'Electrician Cert.', 1, 0, '高压/低压电工特种作业证'),
    (501202, 'AUTO_MECHANIC', '汽修证', 'Auto Mechanic Cert.', 2, 0, '车辆/内燃机/动力设备维修'),
    (501203, 'AGT', '气体检测员证 (AGT)', 'Authorized Gas Tester (AGT)', 3, 0, '作业前 H2S/可燃气/氧含量检测授权'),
    (501204, 'H2S', '硫化氢防护证 (H2S)', 'H2S Safety Cert.', 4, 0, '含硫场站及井场硫化氢防护上岗证'),
    (501205, 'WELDER', '焊工证', 'Welder Cert.', 5, 0, '熔化焊接与热切割特种作业证'),
    (501206, 'INSTRUMENT_EX', '仪表/防爆电气证', 'Instrument / Ex Cert.', 6, 0, '仪表与防爆电气维护资质'),
    (501207, 'WORKING_AT_HEIGHT', '高处作业证', 'Working at Height Cert.', 7, 0, '塔器/架空管线/电站登高检修'),
    (501208, 'CONFINED_SPACE', '受限空间作业证', 'Confined Space Cert.', 8, 0, '储罐/分离器/容器内部作业'),
    (501209, 'PRESSURE_BOILER', '压力容器/锅炉操作证', 'Pressure Vessel / Boiler Cert.', 9, 0, 'CPF/FPF 加热炉与压力容器操作'),
    (501210, 'LIFTING_RIGGING', '起重/吊装证', 'Lifting / Rigging Cert.', 10, 0, '场站大修吊装指挥与司索'),
    (501211, 'FIRST_AID_FIRE', '急救/消防证', 'First Aid / Fire Fighting', 11, 0, '应急兼职救援与现场 QHSE'),
    (501212, 'NONE', '无', 'None', 12, 0, '无特种作业持证要求人员（默认留空）')
) AS seed(id, code, name, english_name, sort, status, remark);

COMMIT;
