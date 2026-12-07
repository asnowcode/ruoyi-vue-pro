-- 人员模块独占 50101..50199，避免覆盖任务工作台 50001..50099。
BEGIN;

DELETE FROM system_menu WHERE id BETWEEN 50101 AND 50199;
DELETE FROM system_dict_data WHERE id BETWEEN 50101 AND 50199;
DELETE FROM system_dict_type WHERE id BETWEEN 50101 AND 50111;
DELETE FROM system_notify_template WHERE id = 50101;
DELETE FROM infra_config WHERE id = 50101;
DELETE FROM infra_job WHERE id = 50101;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT id, name, permission, type, sort, parent_id, path, icon, component, component_name,
       0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0
FROM (VALUES
    (50101, '人员管理', '', 1, 3, 0, '/personnel', 'lucide:users', NULL, NULL),
    (50105, '人员列表', '', 2, 1, 50101, 'departments', 'lucide:layout-list', 'personnel/department/index', 'PersonnelDepartment'),
    (50110, '人员花名册', '', 2, 2, 50101, 'employee', 'lucide:contact', 'personnel/employee/index', 'PersonnelEmployee'),
    (50111, '查询人员', 'personnel:employee:query', 3, 1, 50110, '', '', NULL, NULL),
    (50112, '查看敏感信息', 'personnel:employee:query-sensitive', 3, 2, 50110, '', '', NULL, NULL),
    (50113, '新增人员', 'personnel:employee:create', 3, 3, 50110, '', '', NULL, NULL),
    (50114, '人事编辑', 'personnel:employee:hr-edit', 3, 4, 50110, '', '', NULL, NULL),
    (50115, '现场更新', 'personnel:employee:site-update', 3, 5, 50110, '', '', NULL, NULL),
    (50116, '身份纠错', 'personnel:employee:correct-identity', 3, 6, 50110, '', '', NULL, NULL),
    (50117, '人员撤场', 'personnel:employee:demobilize', 3, 7, 50110, '', '', NULL, NULL),
    (50118, '人员返场', 'personnel:employee:reactivate', 3, 8, 50110, '', '', NULL, NULL),
    (50119, '删除人员', 'personnel:employee:delete', 3, 9, 50110, '', '', NULL, NULL),
    (50120, '导入人员', 'personnel:employee:import', 3, 10, 50110, '', '', NULL, NULL),
    (50121, '导出中方报表', 'personnel:employee:export-cn-report', 3, 11, 50110, '', '', NULL, NULL),
    (50122, '管理系统账号', 'personnel:employee:manage-account', 3, 12, 50110, '', '', NULL, NULL),
    (50123, '指派现场经理', 'personnel:employee:assign-manager', 3, 13, 50110, '', '', NULL, NULL),
    (50124, '导出脱敏花名册', 'personnel:employee:export', 3, 14, 50110, '', '', NULL, NULL),
    (50125, '导出全量明文花名册', 'personnel:employee:export-sensitive', 3, 15, 50110, '', '', NULL, NULL),
    (50126, '导出部门汇总表', 'personnel:employee:export-dept-summary', 3, 16, 50110, '', '', NULL, NULL),
    (50130, '中方人员档案', '', 2, 3, 50101, 'cn-profile', 'lucide:contact-round', 'personnel/cn-profile/index', 'PersonnelCnProfile'),
    (50131, '查询中方档案', 'personnel:cn-profile:query', 3, 1, 50130, '', '', NULL, NULL),
    (50132, '保存中方档案', 'personnel:cn-profile:save', 3, 2, 50130, '', '', NULL, NULL),
    (50140, '签证许可台账', '', 2, 4, 50101, 'visa-permit', 'lucide:book-open', 'personnel/visa-permit/index', 'PersonnelVisaPermit'),
    (50141, '查询签证许可', 'personnel:visa:query', 3, 1, 50140, '', '', NULL, NULL),
    (50142, '新增签证许可', 'personnel:visa:create', 3, 2, 50140, '', '', NULL, NULL),
    (50143, '编辑签证许可', 'personnel:visa:update', 3, 3, 50140, '', '', NULL, NULL),
    (50144, '切换当前证件', 'personnel:visa:promote', 3, 4, 50140, '', '', NULL, NULL),
    (50145, '删除签证许可', 'personnel:visa:delete', 3, 5, 50140, '', '', NULL, NULL),
    (50146, '触发到期预警', 'personnel:visa:trigger-alert', 3, 6, 50140, '', '', NULL, NULL)
) AS seed(id, name, permission, type, sort, parent_id, path, icon, component, component_name);

INSERT INTO system_dict_type (id, name, type, status, creator, create_time, updater, update_time, deleted)
SELECT id, name, type, 0, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0
FROM (VALUES
    (50101, '人员在职状态', 'personnel_employment_status'),
    (50102, '人员排班状态', 'personnel_duty_status'),
    (50103, '人员血型', 'personnel_blood_type'),
    (50104, '人员国籍', 'personnel_nationality'),
    (50105, '所属厂区', 'personnel_plant'),
    (50106, '入场大区', 'personnel_area'),
    (50107, '居住营地', 'personnel_living_camp'),
    (50108, '中方人员属性', 'personnel_cn_attribute'),
    (50109, '证件类别', 'personnel_permit_category'),
    (50110, '证件办理状态', 'personnel_permit_status'),
    (50111, '入境次数', 'personnel_entry_type')
) AS seed(id, name, type);

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, creator, create_time, updater, update_time, deleted)
SELECT id, sort, label, value, dict_type, 0, color_type,
       'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0
FROM (VALUES
    (50101, 1, '在职', 'ACTIVE', 'personnel_employment_status', 'success'),
    (50102, 2, '已撤场', 'DEMOBILIZED', 'personnel_employment_status', 'info'),
    (50103, 1, '当班', 'ON_DUTY', 'personnel_duty_status', 'success'),
    (50104, 2, '休假', 'ON_LEAVE', 'personnel_duty_status', 'info'),
    (50105, 3, '待命', 'STANDBY', 'personnel_duty_status', 'warning'),
    (50106, 1, 'A 型', 'A', 'personnel_blood_type', ''),
    (50107, 2, 'B 型', 'B', 'personnel_blood_type', ''),
    (50108, 3, 'AB 型', 'AB', 'personnel_blood_type', ''),
    (50109, 4, 'O 型', 'O', 'personnel_blood_type', ''),
    (50110, 5, '未知', 'UNKNOWN', 'personnel_blood_type', ''),
    (50111, 1, '中国', 'Chinese', 'personnel_nationality', ''),
    (50112, 2, '尼日尔', 'Nigerien', 'personnel_nationality', ''),
    (50140, 3, '巴基斯坦', 'Pakistani', 'personnel_nationality', ''),
    (50141, 4, '印度', 'Indian', 'personnel_nationality', ''),
    (50142, 5, '尼日利亚', 'Nigerian', 'personnel_nationality', ''),
    (50143, 6, '苏丹', 'Sudanese', 'personnel_nationality', ''),
    (50144, 7, '埃及', 'Egyptian', 'personnel_nationality', ''),
    (50113, 1, '一厂', 'PLANT_1', 'personnel_plant', ''),
    (50114, 2, '二厂', 'PLANT_2', 'personnel_plant', ''),
    (50115, 1, 'Goumeri', 'Goumeri', 'personnel_area', ''),
    (50116, 2, 'Sokor', 'Sokor', 'personnel_area', ''),
    (50117, 3, 'Faringa', 'Faringa', 'personnel_area', ''),
    (50118, 4, 'Koulele', 'Koulele', 'personnel_area', ''),
    (50119, 5, 'Dibeilla', 'Dibeilla', 'personnel_area', ''),
    (50139, 6, 'Jaouro', 'Jaouro', 'personnel_area', ''),
    -- 营地值直接同步至中方上报营地，保留可读名称。
    (50120, 1, '一厂营地', '一厂营地', 'personnel_living_camp', ''),
    (50121, 2, '二厂营地', '二厂营地', 'personnel_living_camp', ''),
    (50122, 1, '中石油', 'CNPC', 'personnel_cn_attribute', ''),
    (50123, 2, '非中石油', 'NON_CNPC', 'personnel_cn_attribute', ''),
    (50124, 3, '中央企业人员', 'CENTRAL_SOE', 'personnel_cn_attribute', ''),
    (50125, 4, '民营企业人员', 'PRIVATE_ENTERPRISE', 'personnel_cn_attribute', ''),
    (50126, 5, '专家', 'EXPERT', 'personnel_cn_attribute', ''),
    (50127, 6, '来访人士', 'VISITOR', 'personnel_cn_attribute', ''),
    (50128, 1, '入境签证', 'ENTRY_VISA', 'personnel_permit_category', ''),
    (50129, 2, '居留许可', 'RESIDENCE_PERMIT', 'personnel_permit_category', ''),
    (50130, 3, '工作许可', 'WORK_PERMIT', 'personnel_permit_category', ''),
    (50131, 1, '申请中', 'APPLYING', 'personnel_permit_status', 'info'),
    (50132, 2, '有效', 'VALID', 'personnel_permit_status', 'success'),
    (50133, 3, '即将到期', 'EXPIRING', 'personnel_permit_status', 'warning'),
    (50134, 4, '已过期', 'EXPIRED', 'personnel_permit_status', 'danger'),
    (50135, 5, '已注销', 'CANCELLED', 'personnel_permit_status', 'info'),
    (50136, 1, '单次', 'SINGLE', 'personnel_entry_type', ''),
    (50137, 2, '两次', 'DOUBLE', 'personnel_entry_type', ''),
    (50138, 3, '多次', 'MULTIPLE', 'personnel_entry_type', '')
) AS seed(id, sort, label, value, dict_type, color_type);

INSERT INTO system_notify_template (id, name, code, nickname, content, type, params, status, creator, create_time, updater, update_time, deleted)
VALUES (50101, '签证到期预警', 'personnel_visa_expiry_alert', '系统预警',
        '员工{employeeName}的{permitCategory}（证件号：{permitNo}）将于{expiryDate}到期，剩余{daysRemaining}天，请及时办理续签。',
        1, '["employeeName","permitCategory","permitNo","expiryDate","daysRemaining"]', 0,
        'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0);

INSERT INTO infra_config (id, category, type, name, config_key, value, visible, creator, create_time, updater, update_time, deleted)
VALUES (50101, 'personnel', 1, '人员大区与厂区映射', 'personnel.area.plant-mapping',
        '{"Goumeri":"PLANT_1","Sokor":"PLANT_1","Faringa":"PLANT_1","Koulele":"PLANT_2","Dibeilla":"PLANT_2"}', false,
        'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0);

INSERT INTO infra_job (id, name, status, handler_name, handler_param, cron_expression, retry_count, retry_interval, monitor_timeout, creator, create_time, updater, update_time, deleted)
VALUES (50101, '人员签证到期预警', 1, 'visaPermitExpiryAlertJob', NULL, '0 0 8 * * ?', 0, 0, 0,
        'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0);

COMMIT;
