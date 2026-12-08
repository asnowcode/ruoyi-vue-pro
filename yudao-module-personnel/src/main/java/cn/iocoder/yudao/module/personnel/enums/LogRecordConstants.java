package cn.iocoder.yudao.module.personnel.enums;

public interface LogRecordConstants {

    String PERSONNEL_EMPLOYEE_TYPE = "PERSONNEL 员工";
    String PERSONNEL_IMPORT_COMMIT_SUB_TYPE = "提交员工导入";
    String PERSONNEL_TRANSFER_TYPE = "PERSONNEL 动迁";
    String PERSONNEL_TRANSFER_CREATE_SUB_TYPE = "创建动迁";
    String PERSONNEL_TRANSFER_CREATE_SUCCESS = "创建动迁批次 {{#batchNo}}";
    String PERSONNEL_TRANSFER_ACCEPT_SUB_TYPE = "接收动迁";
    String PERSONNEL_TRANSFER_REJECT_SUB_TYPE = "驳回动迁";
    String PERSONNEL_TRANSFER_CANCEL_SUB_TYPE = "撤回动迁";
    String PERSONNEL_TRANSFER_CANCEL_SUCCESS = "撤回动迁 {{#id}}";
    String PERSONNEL_TRANSFER_FORCE_CANCEL_SUB_TYPE = "强制取消动迁";
    String PERSONNEL_EMPLOYEE_DEMOBILIZE_SUB_TYPE = "员工撤场";
    String PERSONNEL_EMPLOYEE_DEMOBILIZE_SUCCESS = "员工撤场 {{#id}}";
    String PERSONNEL_EMPLOYEE_REACTIVATE_SUB_TYPE = "员工返场";
    String PERSONNEL_EMPLOYEE_REACTIVATE_SUCCESS = "员工返场 {{#id}}";
    // Batch operations must use numeric bizNo; keep file digests and batch numbers in the message.


}
