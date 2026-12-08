package cn.iocoder.yudao.module.personnel.controller.admin.transfer.vo;

import lombok.Data;
import jakarta.validation.constraints.*;

@Data
public class PersonnelTransferRespVO {
    private Long id;
    private String batchNo;
    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private String sourceArea;
    private String sourcePlant;
    private String sourceWorkLocation;
    private String targetArea;
    private String targetPlant;
    private String targetWorkLocation;
    private String reason;
    private String status;
    private Long initiatorUserId;
    private Long receiverUserId;
    private String rejectReason;
    private java.time.LocalDateTime handledAt;
    private java.time.LocalDateTime createTime;
    private Boolean isOverdue48h;
}
