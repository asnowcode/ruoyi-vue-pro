package cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 保存中方档案 Request VO")
@Data
public class PersonnelCnProfileSaveReqVO {

    @NotNull
    @Positive
    private Long employeeId;

    @NotBlank
    @Size(max = 32)
    private String personnelAttribute;

    @Size(max = 128)
    private String enterpriseName;

    @Size(max = 128)
    private String hrAffiliatedUnit;

    @NotBlank
    @Size(max = 128)
    private String departmentName;

    @NotBlank
    @Size(max = 128)
    private String cnPosition;

    @NotNull
    private Boolean isInProjectCountry;

    @Size(max = 128)
    private String reportedCampName;

    @Size(max = 64)
    private String hostCountryRegion;

    @Size(max = 64)
    private String hostCountryCity;

    private LocalDate departureAbroadDate;

    @Size(max = 64)
    private String rotationCycle;

    @NotBlank
    @Size(max = 32)
    private String domesticPhone;

    @Size(max = 64)
    private String domesticProvince;

    @Size(max = 255)
    private String domesticAddress;

    private String remarks;

}
