package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;
import jakarta.validation.constraints.*;

@Data
@EqualsAndHashCode(callSuper = true)
public class PersonnelEmployeePageReqVO extends cn.iocoder.yudao.framework.common.pojo.PageParam {
    @Positive
    private Long deptId;
    @Size(max = 128)
    private String keyword;
    private String plant;
    private String area;
    private String workLocation;
    private String personnelType;
    private String company;
    private String dutyStatus;
    private String nationality;
    @Size(max = 128)
    private String certificate;
    @Min(0) @Max(150)
    private Integer minAge;
    @Min(0) @Max(150)
    private Integer maxAge;
    private Boolean vacationAlertOnly;
    private Boolean includeDemobilized;

    @Override
    @Max(100)
    public Integer getPageSize() {
        return super.getPageSize();
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    @AssertTrue(message = "最小年龄不能超过最大年龄")
    public boolean isAgeRangeValid() {
        return minAge == null || maxAge == null || minAge <= maxAge;
    }
}
