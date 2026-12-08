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
    (50105, '人员列表', '', 2, 1, 50101, 'departments', 'lucide:layout-list', 'personnel/department/index', 'PersonnelDepartment'),
    (50110, '人员花名册', '', 2, 2, 50101, 'employee', 'lucide:contact', 'personnel/employee/index', 'PersonnelEmployee'),
    (50106, '人员动迁管理', '', 2, 3, 50101, 'transfer', 'lucide:arrow-right-left', 'personnel/transfer/index', 'PersonnelTransfer'),
    (50130, '中方人员档案', '', 2, 4, 50101, 'cn-profile', 'lucide:contact-round', 'personnel/cn-profile/index', 'PersonnelCnProfile'),
    (50140, '签证许可台账', '', 2, 5, 50101, 'visa-permit', 'lucide:book-open', 'personnel/visa-permit/index', 'PersonnelVisaPermit'),
    (50150, '营地部陆路动迁', '', 2, 6, 50101, 'land-mobilization', 'lucide:truck', 'personnel/land-mobilization/index', 'PersonnelLandMobilization'),
    (50111, '查询人员', 'personnel:employee:query', 3, 1, 50110, '', '', NULL, NULL),
    (50113, '新增人员', 'personnel:employee:create', 3, 2, 50110, '', '', NULL, NULL),
    (50114, '编辑人员', 'personnel:employee:update', 3, 3, 50110, '', '', NULL, NULL),
    (50117, '人员撤场', 'personnel:employee:demobilize', 3, 4, 50110, '', '', NULL, NULL),
    (50118, '人员返场', 'personnel:employee:reactivate', 3, 5, 50110, '', '', NULL, NULL),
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
    (50102, 2, '已撤场', 'DEMOBILIZED', 'personnel_employment_status'),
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

-- The workbook's 94-position mapping exceeds the platform's varchar(500) limit.
ALTER TABLE infra_config ALTER COLUMN value TYPE text;
INSERT INTO infra_config (id, category, type, name, config_key, value, visible, creator, create_time, updater, update_time, deleted)
SELECT id, 'personnel', 2, name, config_key, value, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0
FROM (VALUES
    (50101, '片区与工作地点', 'personnel.topology.area-locations-json', '[{"areaCode":"Goumeri","plantCode":"PLANT_1","workLocations":["Goumeri-CAMP","Goumeri-CPF","Goumeri Power Plant","Dougoule-FPF","Goumeri & Dougoule Field","Goumeri"]},{"areaCode":"Sokor","plantCode":"PLANT_1","workLocations":["Sokor-FPF","Sokor-FPF PP","Sokor-FSF","Sokor-CAMP"]},{"areaCode":"Jaouro","plantCode":"PLANT_1","workLocations":["Jaouro-CAMP","Jaouro-FPF","Jaouro Airport","Faringa-FPF","Faringa-FSF","Faringa-CAMP"]},{"areaCode":"Dibeilla","plantCode":"PLANT_2","workLocations":["Dibeilla-CPF","Dibeilla-FPF","Dibeilla-CAMP","Dibeilla Field"]},{"areaCode":"Koulele","plantCode":"PLANT_2","workLocations":["Koulele-CPF","Koulele-FPF","Koulele-CAMP","Koulele Field"]},{"areaCode":"Niamey","plantCode":null,"workLocations":["Niamey Office","Niamey"]}]'),
    (50102, '休假预警规则', 'personnel.vacation.rules-json', '{"chineseMonths":2,"nonChineseDays":35,"warningLeadDays":7}'),
    (50103, '岗位与Section映射', 'personnel.topology.position-sections-json', '[{"deptId":50102,"positionName":"Electric pump engineer","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"ESP Engineer","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"Flow meter Engineer","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"General Prod. Coordinator","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"Planer","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"Planning Section Head","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"Production Coordinator","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"Production Engineer","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"System Engineer","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"Technical Support","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"Technical Support SH","defaultSectionDeptId":50111,"allowedSectionDeptIds":[50111]},{"deptId":50102,"positionName":"Goumeri Power Plant Electric Engineer","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant Electrical Expert","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant Foreman","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant Instrument Expert","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant Mechanical Expert","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant Operator","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant Project manager","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant Superintendent","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant Supervisor","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant TL Team Leader","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant TL Technician","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Goumeri Power Plant TL-Technician","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor PP - Jichai Instrument Engineer","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP - Jichai Electrical Engineer","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP - Jichai Instrument Engineer","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP - Jichai Maintenance Team Leader","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP - Jichai Mechanical Engineer","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP - Jichai Mechanical engineer","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP - Jichai Operation Foreman","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP - Jichai Operator","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP - Jichai Supervisor","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP - Jichai TL Team Leader","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP - Jichai TL Technician","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP -Mechanical","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Sokor-FPF PP -TL Technician","defaultSectionDeptId":50110,"allowedSectionDeptIds":[50110]},{"deptId":50102,"positionName":"Deputy Manager","defaultSectionDeptId":50107,"allowedSectionDeptIds":[50107]},{"deptId":50102,"positionName":"Anti-corrosion Engineer","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Electrical Foreman","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109,50110]},{"deptId":50102,"positionName":"Electrical Technician","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109,50110]},{"deptId":50102,"positionName":"Instrument Foreman","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Instrument Technician","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Integrity Engineer","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Maintenance Planner","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Maintenance Superintendent","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Mechanical Foreman","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Mechanical Technician","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Power Plant Engineer","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Supervisor","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50108,50109]},{"deptId":50102,"positionName":"System engineer","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Technician support","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Welder Operator","defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]},{"deptId":50102,"positionName":"Agadi FSF Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Chemical Technician","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Dougoule FPF CCR Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Dougoule FPF Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Faringa FPF /FSF Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Faringa FPF CCR Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Faringa FPF Foreman","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Faringa FPF Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Faringa FPF Senior Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Faringa FSF Foreman","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Faringa FSF Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Faringa FSF Senior Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Faringa Supervisor","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Foreman","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Foreman Assistant-CPF","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Foreman Assistant-FSF","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"FPF CCR Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"FPF CCR senior Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"FPF Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"FPF Senior Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"FSF Foreman","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"FSF Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"FSF Senior Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Goumeri CCR Senior Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Goumeri CPF CCR Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Goumeri CPF Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Goumeri CPF Senior Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Goumeri FSF Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Goumeri Lab Chemistry","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Goumeri Lab Supervisor","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Goumeri Lab Technician","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Goumeri Lab Test","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"process Engineer","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Production Operator-FPF","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Production Operator-FSF","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Production Support Supervisor","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"QHSE Engineer","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Sokor FPF CCR Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Sokor FPF Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Sokor Lab Operator","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},{"deptId":50102,"positionName":"Supervisor assistant","defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]}]')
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

-- Tenant 1 is the company tenant: system_dept/system_role/system_role_menu are tenant-filtered.
INSERT INTO system_dept (id, name, parent_id, sort, status, tenant_id)
VALUES
    (50101, '尼日尔公司', 0, 1, 0, 1),
    (50102, '生产部', 50101, 1, 0, 1),
    (50103, '管道部', 50101, 2, 0, 1),
    (50104, '营地部', 50101, 3, 0, 1),
    (50105, '作业部', 50101, 4, 0, 1),
    (50106, '承包商', 50101, 5, 0, 1),
    (50107, '管理层', 50102, 1, 0, 1),
    (50108, '运行路', 50102, 2, 0, 1),
    (50109, '维护路', 50102, 3, 0, 1),
    (50110, '电站路', 50102, 4, 0, 1),
    (50111, '工程师路', 50102, 5, 0, 1)
ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, parent_id = EXCLUDED.parent_id,
    sort = EXCLUDED.sort, status = 0, deleted = 0, tenant_id = 1, update_time = CURRENT_TIMESTAMP;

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
    (50112, '现场监督', 'personnel_field_supervisor', 12)
) AS seed(id, name, code, sort)
ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, code = EXCLUDED.code,
    sort = EXCLUDED.sort, status = 0, deleted = 0, tenant_id = 1, update_time = CURRENT_TIMESTAMP;

-- Role-menu IDs come from the sequence RoleMenuDO uses, so app inserts never collide.
INSERT INTO system_role_menu (id, role_id, menu_id, tenant_id)
SELECT nextval('system_role_menu_seq'),
       r.id, m.id, r.tenant_id
FROM system_role r CROSS JOIN system_menu m
WHERE r.id BETWEEN 50101 AND 50112 AND r.code LIKE 'personnel\_%' ESCAPE '\'
  AND m.id BETWEEN 50101 AND 50199
  AND (r.code = 'personnel_admin'
       OR m.type IN (1, 2)
       OR m.permission IN ('personnel:employee:query', 'personnel:transfer:query')
       OR (r.code IN ('personnel_plant1_maintainer', 'personnel_plant2_maintainer', 'personnel_niamey_maintainer')
           AND m.permission IN ('personnel:employee:create', 'personnel:employee:update', 'personnel:employee:demobilize', 'personnel:employee:reactivate', 'personnel:employee:import', 'personnel:employee:export', 'personnel:transfer:create', 'personnel:transfer:accept', 'personnel:transfer:reject', 'personnel:transfer:cancel'))
       OR (r.code = 'personnel_dept_leader' AND m.permission = 'personnel:employee:export'));

COMMIT;
