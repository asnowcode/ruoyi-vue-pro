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
public class PersonnelEmployeeCreateReqVO {

    @Schema(description = "deptId")
    @NotNull
    @Positive
    private Long deptId;

    @Schema(description = "postId")
    @Positive
    private Long postId;

    @Schema(description = "siteManagerUserId")
    @Positive
    private Long siteManagerUserId;

    @Schema(description = "employeeNo")
    @Size(max = 64)
    private String employeeNo;

    @Schema(description = "nationality")
    @NotBlank
    @Size(max = 64)
    private String nationality;

    @Schema(description = "passportNo")
    @Size(max = 64)
    private String passportNo;

    @Schema(description = "passportEndDate")
    private LocalDate passportEndDate;

    @Schema(description = "phoneNo")
    @Size(max = 32)
    private String phoneNo;

    @Schema(description = "email")
    @Size(max = 100)
    @Email
    private String email;

    @Schema(description = "plant")
    @Size(max = 32)
    private String plant;

    @Schema(description = "area")
    @Size(max = 64)
    private String area;

    @Schema(description = "company")
    @Size(max = 128)
    private String company;

    @Schema(description = "contractor")
    @Size(max = 128)
    private String contractor;

    @Schema(description = "contractNo")
    @Size(max = 64)
    private String contractNo;

    @Schema(description = "position")
    @Size(max = 128)
    private String position;

    @Schema(description = "siteManager")
    @Size(max = 64)
    private String siteManager;

    @Schema(description = "dutyStatus")
    @Size(max = 32)
    private String dutyStatus;

    @Schema(description = "shiftArrivalDate")
    private LocalDate shiftArrivalDate;

    @Schema(description = "vacationDate")
    private LocalDate vacationDate;

    @Schema(description = "workLocation")
    @Size(max = 128)
    private String workLocation;

    @Schema(description = "livingCamp")
    @Size(max = 128)
    private String livingCamp;

    @Schema(description = "medicalCheckup")
    @Size(max = 64)
    private String medicalCheckup;

    @Schema(description = "overseasSecurityTraining")
    @Size(max = 64)
    private String overseasSecurityTraining;

    @Schema(description = "nigerWorkApprovalStatus")
    @Size(max = 64)
    private String nigerWorkApprovalStatus;

    @Schema(description = "uniformSize")
    @Size(max = 32)
    private String uniformSize;

    @Schema(description = "remarks")
    private String remarks;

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

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "中文姓名和英文姓名至少填写一个")
    public boolean isNamePresent() {
        return cn.hutool.core.util.StrUtil.isNotBlank(chineseName)
                || cn.hutool.core.util.StrUtil.isNotBlank(englishName);
    }

}
