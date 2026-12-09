package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import lombok.Data;
import java.time.LocalDate;
import jakarta.validation.constraints.*;

@Data
public class PersonnelEmployeeCreateReqVO {
    @NotNull @Positive
    private Long deptId;
    @Positive
    private Long postId;
    @NotBlank @Size(max = 64)
    private String employeeNo;
    @Size(max = 64)
    private String chineseName;
    @NotBlank @Size(max = 128)
    private String englishName;
    @NotNull @Min(1) @Max(2)
    private Integer sex;
    @NotNull
    private LocalDate birthDate;
    @Pattern(regexp = "A|B|AB|O|UNKNOWN")
    private String bloodType;
    @NotBlank @Size(max = 64)
    private String nationality;
    @NotBlank @Size(max = 64)
    private String passportNo;

    private LocalDate passportEndDate;
    @NotBlank @Size(max = 32)
    private String phoneNo;
    @NotBlank @Email @Size(max = 100)
    private String email;
    @NotBlank @Size(max = 64)
    private String area;
    @NotBlank @Size(max = 128)
    private String workLocation;
    @NotBlank @Size(max = 128)
    private String company;
    @NotBlank @Pattern(regexp = "OWN_DIRECT|DEPT_MANAGED_CONTRACTOR|PURE_CONTRACTOR")
    private String personnelType;
    @Size(max = 64)
    private String contractNo;
    @NotBlank @Size(max = 128)
    private String position;
    @Size(max = 64)
    private String siteManager;
    @Size(max = 500)
    private String certificates;
    @NotBlank @Pattern(regexp = "ON_DUTY_DAY|ON_DUTY_NIGHT|ON_LEAVE|ON_HOLD")
    private String dutyStatus;

    private LocalDate shiftArrivalDate;

    private LocalDate vacationDate;

    private String remarks;
    @com.fasterxml.jackson.annotation.JsonIgnore
    @AssertTrue(message = "中国籍员工必须填写中文姓名")
    public boolean isChineseNamePresent() {
        return !"Chinese".equals(cn.iocoder.yudao.module.personnel.util.PersonnelCodeNormalizeUtils.normalizeNationality(nationality))
                || cn.hutool.core.util.StrUtil.isNotBlank(chineseName);
    }

}
