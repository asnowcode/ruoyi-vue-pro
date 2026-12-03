package cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo;

import cn.iocoder.yudao.framework.desensitize.core.slider.annotation.MobileDesensitize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 中方档案 Response VO")
@Data
public class PersonnelCnProfileRespVO {

    private Long id;
    private Long employeeId;
    private String personnelAttribute;
    private String enterpriseName;
    private String hrAffiliatedUnit;
    private String departmentName;
    private String cnPosition;
    private Boolean isInProjectCountry;
    private String reportedCampName;
    private String hostCountryRegion;
    private String hostCountryCity;
    private LocalDate departureAbroadDate;
    private String rotationCycle;

    @MobileDesensitize(prefixKeep = 3, suffixKeep = 4)
    private String domesticPhone;

    private String domesticProvince;
    private String domesticAddress;
    private String remarks;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

}
