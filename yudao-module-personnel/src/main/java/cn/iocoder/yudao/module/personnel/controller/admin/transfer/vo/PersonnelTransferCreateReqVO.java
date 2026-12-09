package cn.iocoder.yudao.module.personnel.controller.admin.transfer.vo;

import lombok.Data;
import jakarta.validation.constraints.*;

@Data
public class PersonnelTransferCreateReqVO {
    @NotEmpty
    private java.util.List<@NotNull @Positive Long> employeeIds;
    @NotBlank @Size(max = 64)
    private String targetArea;
    @NotBlank @Size(max = 128)
    private String targetWorkLocation;
    @NotBlank @Size(max = 500)
    private String reason;
}
