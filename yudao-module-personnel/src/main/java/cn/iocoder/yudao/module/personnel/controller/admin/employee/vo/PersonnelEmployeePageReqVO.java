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
@EqualsAndHashCode(callSuper = true)
public class PersonnelEmployeePageReqVO extends cn.iocoder.yudao.framework.common.pojo.PageParam {

    @Schema(description = "deptId")
    @Positive
    private Long deptId;

    @Schema(description = "name")
    @Size(max = 128)
    private String name;

    @Schema(description = "关键词，模糊匹配员工编号、中文姓名、英文姓名")
    @Size(max = 128)
    private String keyword;

    @Schema(description = "area")
    @Size(max = 64)
    private String area;

    @Schema(description = "employeeNo")
    @Size(max = 64)
    private String employeeNo;

    @Schema(description = "nationality")
    @Size(max = 64)
    private String nationality;

    @Schema(description = "plant")
    @Size(max = 32)
    private String plant;

    @Schema(description = "employmentStatus")
    @Size(max = 32)
    private String employmentStatus;

    @Schema(description = "dutyStatus")
    @Size(max = 32)
    private String dutyStatus;

    @Schema(description = "siteManagerUserId")
    @Positive
    private Long siteManagerUserId;

}
