package cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo;

import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;
import org.apache.fesod.sheet.annotation.format.DateTimeFormat;

import java.time.LocalDate;

@Data
@ExcelIgnoreUnannotated
public class PersonnelCnReportExcelVO {

    @ExcelProperty(value = "*人员属性(中石油、非中石油）", index = 0)
    private String personnelAttribute;

    @ExcelProperty(value = "*企业名称\n（人员属性为“非中石油”时，必，填报人事关系所在单位名称）", index = 1)
    private String enterpriseName;

    @ExcelProperty(value = "*姓名", index = 2)
    private String name;

    @ExcelProperty(value = "*血型", index = 3)
    private String bloodType;

    @ExcelProperty(value = "*性别", index = 4)
    private String sexLabel;

    @ExcelProperty(value = "*年龄", index = 5)
    private Integer age;

    @ExcelProperty(value = "*身份证号码", index = 6)
    private String chinaIdNo;

    @ExcelProperty(value = "出生年月", index = 7)
    private String birthYearMonth;

    @ExcelProperty(value = "*护照号码", index = 8)
    private String passportNo;

    @ExcelProperty(value = "*人员是否在项目所在国家", index = 9)
    private String inProjectCountryLabel;

    @ExcelProperty(value = "*国内手机号", index = 10)
    private String domesticPhone;

    @ExcelProperty(value = "*所在营地\n（如果人员在项目所在国家，必须填写所在营地，并与营地信息中营地名称保持一致）", index = 11)
    private String reportedCampName;

    @ExcelProperty(value = "所在国地区（州/直辖市）", index = 12)
    private String hostCountryRegion;

    @ExcelProperty(value = "所在国城市", index = 13)
    private String hostCountryCity;

    @ExcelProperty(value = "*部门名称", index = 14)
    private String departmentName;

    @ExcelProperty(value = "*职位", index = 15)
    private String cnPosition;

    @ExcelProperty(value = "国内常住省（直辖市）", index = 16)
    private String domesticProvince;

    @ExcelProperty(value = "市、区县、街道、小区等具体地址", index = 17)
    private String domesticAddress;

    @ExcelProperty(value = "*人事关系所在单位", index = 18)
    private String hrAffiliatedUnit;

    @ExcelProperty(value = "出国日期", index = 19)
    @DateTimeFormat("yyyy-MM-dd")
    private LocalDate departureAbroadDate;

    @ExcelProperty(value = "*轮休周期", index = 20)
    private String rotationCycle;

    @ExcelProperty(value = "备注", index = 21)
    private String remarks;

    private Long employeeId;
    private String chineseName;
    private String englishName;
    private Integer sex;
    private LocalDate birthDate;
    private Boolean isInProjectCountry;

}
