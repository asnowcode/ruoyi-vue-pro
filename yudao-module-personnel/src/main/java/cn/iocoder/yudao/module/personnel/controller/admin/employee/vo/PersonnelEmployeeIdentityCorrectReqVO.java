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
public class PersonnelEmployeeIdentityCorrectReqVO {

    @Schema(description = "id")
    @NotNull
    @Positive
    private Long id;

    @Schema(description = "chineseName")
    @Size(max = 64)
    private String chineseName;

    @Schema(description = "englishName")
    @Size(max = 128)
    private String englishName;

    @Schema(description = "sex")
    @Min(0)
    @Max(2)
    private Integer sex;

    @Schema(description = "birthDate")
    @PastOrPresent
    private LocalDate birthDate;

    @Schema(description = "bloodType")
    @Size(max = 16)
    private String bloodType;

    @Schema(description = "chinaIdNo")
    @Size(max = 32)
    private String chinaIdNo;

    @Schema(description = "localIdNo")
    @Size(max = 64)
    private String localIdNo;

    @Schema(description = "correctionReason")
    @NotBlank
    @Size(max = 1000)
    private String correctionReason;

}
