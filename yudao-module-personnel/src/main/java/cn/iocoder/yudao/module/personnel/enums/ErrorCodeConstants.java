package cn.iocoder.yudao.module.personnel.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 人员模块错误码，使用 1-055-000-000 段。
 */
public interface ErrorCodeConstants {

    // ========== 员工 1-055-100-000 ==========
    ErrorCode EMPLOYEE_NOT_EXISTS = new ErrorCode(1_055_100_000, "员工不存在");
    ErrorCode EMPLOYEE_WRITE_ACCESS_DENIED = new ErrorCode(1_055_100_002, "无权编辑该员工");
    ErrorCode EMPLOYEE_NO_DUPLICATE = new ErrorCode(1_055_100_003, "员工编号已存在");
    ErrorCode EMPLOYEE_CHINA_ID_NO_DUPLICATE = new ErrorCode(1_055_100_004, "中国身份证号已存在");
    ErrorCode EMPLOYEE_LOCAL_ID_NO_DUPLICATE = new ErrorCode(1_055_100_005, "外籍身份证号已存在");
    ErrorCode EMPLOYEE_PASSPORT_NO_DUPLICATE = new ErrorCode(1_055_100_006, "护照号已存在");
    ErrorCode EMPLOYEE_ACCOUNT_ALREADY_BOUND = new ErrorCode(1_055_100_007, "员工已绑定系统账号");
    ErrorCode EMPLOYEE_USER_ALREADY_BOUND = new ErrorCode(1_055_100_008, "系统账号已被其他员工绑定");
    ErrorCode EMPLOYEE_USER_DISABLED = new ErrorCode(1_055_100_009, "无法绑定已停用的系统账号");
    ErrorCode EMPLOYEE_ASSIGN_MANAGER_DENIED = new ErrorCode(1_055_100_010, "无权指定该现场经理");

    ErrorCode EMPLOYEE_ACCOUNT_ROLE_INVALID = new ErrorCode(1_055_100_011, "账号角色不存在、已停用或为内置管理员");
    ErrorCode EMPLOYEE_NATURAL_KEY_TOO_LONG = new ErrorCode(1_055_100_012, "规范化后的员工编号或证件号码超出长度限制");

    ErrorCode EMPLOYEE_ACCOUNT_ROLE_ASSIGN_DENIED = new ErrorCode(1_055_100_013, "开通账号并分配角色需要系统角色分配权限");
    ErrorCode EMPLOYEE_ID_NO_MASKED = new ErrorCode(1_055_100_014, "身份证号不能提交脱敏值");
    ErrorCode EMPLOYEE_EXPORT_LIMIT_EXCEEDED = new ErrorCode(1_055_100_015, "导出行数不能超过 10000 行");
    ErrorCode EMPLOYEE_PLANT_INVALID = new ErrorCode(1_055_100_016, "所属厂区不在有效字典范围内");

    ErrorCode EMPLOYEE_WRITE_OUT_OF_SCOPE = new ErrorCode(1_055_100_020, "员工不在可写范围内");
    ErrorCode EMPLOYEE_SUPERVISOR_EXPORT_DENIED = new ErrorCode(1_055_100_021, "现场监督无权导出");
    ErrorCode EMPLOYEE_HAS_PENDING_TRANSFER = new ErrorCode(1_055_100_022, "员工存在待处理动迁");
    ErrorCode EMPLOYEE_AREA_DIRECT_EDIT_FORBIDDEN = new ErrorCode(1_055_100_023, "片区变更必须通过动迁");
    ErrorCode EMPLOYEE_PHONE_FORMAT_INVALID = new ErrorCode(1_055_100_024, "联系电话格式无效");
    ErrorCode EMPLOYEE_POSITION_SECTION_MISMATCH = new ErrorCode(1_055_100_025, "岗位与Section不匹配");
    ErrorCode EMPLOYEE_AREA_LOCATION_MISMATCH = new ErrorCode(1_055_100_026, "片区与工作地点不匹配");
    ErrorCode EMPLOYEE_CHINESE_NAME_REQUIRED = new ErrorCode(1_055_100_027, "中国籍员工必须填写中文姓名");

    ErrorCode EMPLOYEE_NO_IMMUTABLE = new ErrorCode(1_055_100_028, "员工工号不能修改");

    // ========== 中方档案 1-055-105-000 ==========
    ErrorCode CN_PROFILE_NATIONALITY_INVALID = new ErrorCode(1_055_105_001, "仅中国籍员工可维护中方档案");
    ErrorCode CN_PROFILE_ATTRIBUTE_INVALID = new ErrorCode(1_055_105_002, "人员属性不在有效字典范围内");
    ErrorCode CN_PROFILE_ENTERPRISE_NAME_REQUIRED = new ErrorCode(1_055_105_003, "当前人员属性必须填写企业名称");
    ErrorCode CN_PROFILE_REPORTED_CAMP_REQUIRED = new ErrorCode(1_055_105_004, "在项目所在国时必须填写上报营地");

    // ========== 签证许可 1-055-110-000 ==========
    ErrorCode VISA_PERMIT_NOT_EXISTS = new ErrorCode(1_055_110_000, "签证许可不存在");
    ErrorCode VISA_PERMIT_CURRENT_DUPLICATE = new ErrorCode(1_055_110_001, "同一员工同类证件只能有一条当前生效记录");
    ErrorCode VISA_PERMIT_EMPLOYEE_IMMUTABLE = new ErrorCode(1_055_110_002, "签证许可不能更换所属员工");
    ErrorCode VISA_PERMIT_CURRENT_INVALID = new ErrorCode(1_055_110_003, "当前生效证件必须填写到期日且状态为有效、即将到期或已过期");

    // ========== 导入 1-055-115-000 ==========
    ErrorCode IMPORT_FILE_TOO_LARGE = new ErrorCode(1_055_115_000, "导入文件不能超过 5 MB");
    ErrorCode IMPORT_ROW_LIMIT_EXCEEDED = new ErrorCode(1_055_115_001, "导入行数不能超过 5000 行");
    ErrorCode IMPORT_NATURAL_KEY_DUPLICATE = new ErrorCode(1_055_115_002, "导入文件存在重复自然键");
    ErrorCode IMPORT_IDENTITY_LOCKED = new ErrorCode(1_055_115_003, "导入不能覆盖已有静态身份信息");
    ErrorCode IMPORT_CONCURRENT_MODIFICATION = new ErrorCode(1_055_115_004, "员工或中方档案已变更，请重新预检");
    ErrorCode IMPORT_CONFLICT_UNRESOLVED = new ErrorCode(1_055_115_005, "导入存在未解决的冲突，请重新预检");
    ErrorCode IMPORT_FILE_INVALID = new ErrorCode(1_055_115_006, "导入文件无效，请检查文件和模板类型");
    ErrorCode IMPORT_OUT_OF_WRITE_SCOPE = new ErrorCode(1_055_115_010, "导入数据超出可写范围");
    ErrorCode IMPORT_EMPLOYEE_DEMOBILIZED = new ErrorCode(1_055_115_011, "导入员工已撤场，请先返场");
    ErrorCode IMPORT_SHA256_MISMATCH = new ErrorCode(1_055_115_012, "导入文件与预检文件不一致");
    ErrorCode IMPORT_AREA_CHANGE_FORBIDDEN = new ErrorCode(1_055_115_013, "导入不能修改存量员工片区");

    // ========== 动迁 1-055-120-000 ==========
    ErrorCode TRANSFER_NOT_EXISTS = new ErrorCode(1_055_120_000, "动迁单不存在");
    ErrorCode TRANSFER_ACTIVE_DUPLICATE = new ErrorCode(1_055_120_001, "员工已有待处理动迁");
    ErrorCode TRANSFER_NOT_PENDING = new ErrorCode(1_055_120_002, "动迁单不在待处理状态");
    ErrorCode TRANSFER_SOURCE_AREA_MISMATCH = new ErrorCode(1_055_120_003, "动迁源片区已变更");
    ErrorCode TRANSFER_EMPLOYEE_NOT_ACTIVE = new ErrorCode(1_055_120_004, "仅在职员工可动迁");
    ErrorCode TRANSFER_ACCESS_DENIED = new ErrorCode(1_055_120_005, "无权操作该动迁单");

}
