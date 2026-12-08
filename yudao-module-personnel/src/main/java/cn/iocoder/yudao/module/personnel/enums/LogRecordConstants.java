package cn.iocoder.yudao.module.personnel.enums;

public interface LogRecordConstants {

    String PERSONNEL_EMPLOYEE_TYPE = "PERSONNEL 员工";
    String PERSONNEL_IMPORT_COMMIT_SUB_TYPE = "提交员工导入";
    String PERSONNEL_IMPORT_COMMIT_SUCCESS = "导入员工文件 {{#fileSha256}}";
    String PERSONNEL_TRANSFER_TYPE = "PERSONNEL 动迁";
    String PERSONNEL_TRANSFER_CREATE_SUB_TYPE = "创建动迁";
    String PERSONNEL_TRANSFER_CREATE_SUCCESS = "创建动迁批次 {{#batchNo}}";
    String PERSONNEL_TRANSFER_ACCEPT_SUB_TYPE = "接收动迁";
    String PERSONNEL_TRANSFER_ACCEPT_SUCCESS = "接收动迁 {{#id}}";
    String PERSONNEL_TRANSFER_REJECT_SUB_TYPE = "驳回动迁";
    String PERSONNEL_TRANSFER_REJECT_SUCCESS = "驳回动迁 {{#id}}";
    String PERSONNEL_TRANSFER_CANCEL_SUB_TYPE = "撤回动迁";
    String PERSONNEL_TRANSFER_CANCEL_SUCCESS = "撤回动迁 {{#id}}";
    String PERSONNEL_TRANSFER_FORCE_CANCEL_SUB_TYPE = "强制取消动迁";
    String PERSONNEL_TRANSFER_FORCE_CANCEL_SUCCESS = "强制取消动迁 {{#id}}";
    String PERSONNEL_EMPLOYEE_DEMOBILIZE_SUB_TYPE = "员工撤场";
    String PERSONNEL_EMPLOYEE_DEMOBILIZE_SUCCESS = "员工撤场 {{#id}}";
    String PERSONNEL_EMPLOYEE_REACTIVATE_SUB_TYPE = "员工返场";
    String PERSONNEL_EMPLOYEE_REACTIVATE_SUCCESS = "员工返场 {{#id}}";
    // Batch operations must use numeric bizNo; keep file digests and batch numbers in the message.
    String PERSONNEL_BATCH_BIZ_NO = "0";
    String PERSONNEL_EMPLOYEE_BIZ_NO = "{{#id}}";
    String PERSONNEL_TRANSFER_BIZ_NO = "{{#id}}";
    String PERSONNEL_EMPLOYEE_QUERY_SENSITIVE_SUB_TYPE = "查看员工敏感信息";
    String PERSONNEL_EMPLOYEE_CORRECT_IDENTITY_SUB_TYPE = "员工身份纠错";
    String PERSONNEL_EMPLOYEE_EXPORT_SUB_TYPE = "导出脱敏花名册";
    String PERSONNEL_EMPLOYEE_EXPORT_SENSITIVE_SUB_TYPE = "导出全量明文花名册";
    String PERSONNEL_EMPLOYEE_EXPORT_DEPT_SUMMARY_SUB_TYPE = "导出部门汇总表";

    String PERSONNEL_CN_PROFILE_TYPE = "PERSONNEL 中方档案";
    String PERSONNEL_CN_PROFILE_EXPORT_CN_REPORT_SUB_TYPE = "导出中方上报表";

}
