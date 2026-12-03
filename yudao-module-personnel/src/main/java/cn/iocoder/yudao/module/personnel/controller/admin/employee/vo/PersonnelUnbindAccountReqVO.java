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
public class PersonnelUnbindAccountReqVO {

    @Schema(description = "employeeId")
    @NotNull
    @Positive
    private Long employeeId;

    @Schema(description = "disableAccount")
    private boolean disableAccount = true;

}
