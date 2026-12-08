package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import lombok.Data;
import jakarta.validation.constraints.*;

@Data
public class PersonnelImportCommitReqVO {
    @NotBlank
    @Pattern(regexp = "[a-f0-9]{64}")
    private String expectedFileSha256;
}
