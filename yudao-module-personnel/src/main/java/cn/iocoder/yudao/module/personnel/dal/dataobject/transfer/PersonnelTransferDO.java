package cn.iocoder.yudao.module.personnel.dal.dataobject.transfer;

import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;
import jakarta.validation.constraints.*;

@Data
@EqualsAndHashCode(callSuper = true)
@com.baomidou.mybatisplus.annotation.TableName("personnel_transfer")
public class PersonnelTransferDO extends cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO {
    @com.baomidou.mybatisplus.annotation.TableId(type = com.baomidou.mybatisplus.annotation.IdType.ASSIGN_ID)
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
    private LocalDateTime handledAt;
}
