package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

@Schema(description = "管理后台 - 员工 Request VO")
@Data
public class PersonnelProvisionAccountReqVO {

    @Schema(description = "employeeId")
    @NotNull
    @Positive
    private Long employeeId;

    @Schema(description = "username")
    @NotBlank
    @Size(max = 30)
    @Pattern(regexp = "^[a-zA-Z0-9]{4,30}$")
    private String username;

    @Schema(description = "password")
    @NotBlank
    @Size(min = 4, max = 16)
    private String password;

    @Schema(description = "roleIds")
    private Set<@NotNull @Positive Long> roleIds;

}
