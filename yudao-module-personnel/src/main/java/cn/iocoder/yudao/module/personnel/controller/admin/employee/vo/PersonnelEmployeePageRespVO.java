package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;
import cn.iocoder.yudao.framework.desensitize.core.slider.annotation.IdCardDesensitize;
import cn.iocoder.yudao.framework.desensitize.core.slider.annotation.SliderDesensitize;

@Schema(description = "管理后台 - 员工 Response VO")
@Data
public class PersonnelEmployeePageRespVO {

    @Schema(description = "id")
    private Long id;

    @Schema(description = "userId")
    private Long userId;

    @Schema(description = "chineseName")
    private String chineseName;

    @Schema(description = "englishName")
    private String englishName;

    @Schema(description = "sex")
    private Integer sex;

    @Schema(description = "birthDate")
    private LocalDate birthDate;

    @Schema(description = "bloodType")
    private String bloodType;

    @Schema(description = "chinaIdNo")
    @IdCardDesensitize(prefixKeep = 6, suffixKeep = 2)
    private String chinaIdNo;

    @Schema(description = "localIdNo")
    @SliderDesensitize(prefixKeep = 2, suffixKeep = 2)
    private String localIdNo;

    @Schema(description = "deptId")
    private Long deptId;

    @Schema(description = "postId")
    private Long postId;

    @Schema(description = "siteManagerUserId")
    private Long siteManagerUserId;

    @Schema(description = "employeeNo")
    private String employeeNo;

    @Schema(description = "nationality")
    private String nationality;

    @Schema(description = "passportNo")
    @SliderDesensitize(prefixKeep = 2, suffixKeep = 2)
    private String passportNo;

    @Schema(description = "passportEndDate")
    private LocalDate passportEndDate;

    @Schema(description = "phoneNo")
    @SliderDesensitize(prefixKeep = 2, suffixKeep = 2)
    private String phoneNo;

    @Schema(description = "email")
    private String email;

    @Schema(description = "plant")
    private String plant;

    @Schema(description = "area")
    private String area;

    @Schema(description = "company")
    private String company;

    @Schema(description = "contractor")
    private String contractor;

    @Schema(description = "contractNo")
    private String contractNo;

    @Schema(description = "position")
    private String position;

    @Schema(description = "siteManager")
    private String siteManager;

    @Schema(description = "dutyStatus")
    private String dutyStatus;

    @Schema(description = "shiftArrivalDate")
    private LocalDate shiftArrivalDate;

    @Schema(description = "vacationDate")
    private LocalDate vacationDate;

    @Schema(description = "workLocation")
    private String workLocation;

    @Schema(description = "livingCamp")
    private String livingCamp;

    @Schema(description = "medicalCheckup")
    private String medicalCheckup;

    @Schema(description = "overseasSecurityTraining")
    private String overseasSecurityTraining;

    @Schema(description = "nigerWorkApprovalStatus")
    private String nigerWorkApprovalStatus;

    @Schema(description = "uniformSize")
    private String uniformSize;

    @Schema(description = "remarks")
    private String remarks;

    @Schema(description = "employmentStatus")
    private String employmentStatus;

    @Schema(description = "deptPath")
    private String deptPath;

    @Schema(description = "createTime")
    private LocalDateTime createTime;

    @Schema(description = "updateTime")
    private LocalDateTime updateTime;

}
