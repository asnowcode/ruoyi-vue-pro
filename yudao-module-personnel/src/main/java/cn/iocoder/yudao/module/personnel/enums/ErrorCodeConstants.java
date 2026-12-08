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

    ErrorCode EMPLOYEE_EXPORT_LIMIT_EXCEEDED = new ErrorCode(1_055_100_015, "导出行数不能超过 10000 行");

    ErrorCode EMPLOYEE_WRITE_OUT_OF_SCOPE = new ErrorCode(1_055_100_020, "员工不在可写范围内");
    ErrorCode EMPLOYEE_SUPERVISOR_EXPORT_DENIED = new ErrorCode(1_055_100_021, "现场监督无权导出");
    ErrorCode EMPLOYEE_HAS_PENDING_TRANSFER = new ErrorCode(1_055_100_022, "员工存在待处理动迁");
    ErrorCode EMPLOYEE_AREA_DIRECT_EDIT_FORBIDDEN = new ErrorCode(1_055_100_023, "片区变更必须通过动迁");
    ErrorCode EMPLOYEE_PHONE_FORMAT_INVALID = new ErrorCode(1_055_100_024, "联系电话格式无效");
    ErrorCode EMPLOYEE_POSITION_SECTION_MISMATCH = new ErrorCode(1_055_100_025, "岗位与Section不匹配");
    ErrorCode EMPLOYEE_AREA_LOCATION_MISMATCH = new ErrorCode(1_055_100_026, "片区与工作地点不匹配");
    ErrorCode EMPLOYEE_CHINESE_NAME_REQUIRED = new ErrorCode(1_055_100_027, "中国籍员工必须填写中文姓名");

    ErrorCode EMPLOYEE_NO_IMMUTABLE = new ErrorCode(1_055_100_028, "员工工号不能修改");

    // ========== 导入 1-055-115-000 ==========
    ErrorCode IMPORT_FILE_TOO_LARGE = new ErrorCode(1_055_115_000, "导入文件不能超过 5 MB");
    ErrorCode IMPORT_ROW_LIMIT_EXCEEDED = new ErrorCode(1_055_115_001, "导入行数不能超过 5000 行");
    ErrorCode IMPORT_NATURAL_KEY_DUPLICATE = new ErrorCode(1_055_115_002, "导入文件存在重复自然键");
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
