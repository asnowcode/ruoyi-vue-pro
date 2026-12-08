package cn.iocoder.yudao.module.personnel.controller.admin.transfer.vo;

import lombok.Data;
import jakarta.validation.constraints.*;

@Data
public class PersonnelTransferRejectReqVO {
    @NotNull @Positive
    private Long id;
    @NotBlank @Size(max = 500)
    private String rejectReason;
}
