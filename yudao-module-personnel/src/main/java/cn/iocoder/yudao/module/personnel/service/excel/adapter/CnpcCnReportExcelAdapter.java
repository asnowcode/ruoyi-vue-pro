package cn.iocoder.yudao.module.personnel.service.excel.adapter;

import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.util.PersonnelCodeNormalizeUtils;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import static cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter.*;

public class CnpcCnReportExcelAdapter {

    public static final String ATTRIBUTE = "*人员属性(中石油、非中石油）";
    public static final String ENTERPRISE = "*企业名称\n（人员属性为“非中石油”时，必，填报人事关系所在单位名称）";
    public static final String CAMP = "*所在营地\n（如果人员在项目所在国家，必须填写所在营地，并与营地信息中营地名称保持一致）";

    public boolean isHeader(Map<Integer, String> row) {
        var headers = row.values().stream().map(RosterGeneralExcelAdapter::normalizeHeader).toList();
        return headers.contains(normalizeHeader(ATTRIBUTE)) && headers.contains(normalizeHeader("*身份证号码"));
    }

    public PersonnelEmployeeDO adaptEmployee(Map<String, String> row) {
        PersonnelEmployeeDO employee = new PersonnelEmployeeDO();
        employee.setNationality("Chinese");
        employee.setChineseName(value(row, "*姓名"));
        employee.setChinaIdNo(value(row, "*身份证号码"));
        employee.setPassportNo(value(row, "*护照号码"));
        employee.setBloodType(value(row, "*血型"));
        employee.setSex(switch (String.valueOf(value(row, "*性别"))) {
            case "男", "1" -> 1;
            case "女", "2" -> 2;
            case "未知", "0" -> 0;
            default -> throw new IllegalArgumentException("性别无效");
        });
        String month = value(row, "出生年月");
        YearMonth yearMonth = month == null ? null : YearMonth.parse(month.replace('/', '-').replace('.', '-'),
                DateTimeFormatter.ofPattern("uuuu-M"));
        LocalDate idBirthDate = PersonnelCodeNormalizeUtils.birthDateFromChinaId(employee.getChinaIdNo());
        if (idBirthDate != null && yearMonth != null && !YearMonth.from(idBirthDate).equals(yearMonth)) {
            throw new IllegalArgumentException("身份证出生日期与出生年月不一致");
        }
        employee.setBirthDate(idBirthDate != null ? idBirthDate : yearMonth == null ? null : yearMonth.atDay(1));
        return employee;
    }

    public PersonnelEmployeeCnProfileDO adaptProfile(Map<String, String> row) {
        PersonnelEmployeeCnProfileDO profile = new PersonnelEmployeeCnProfileDO();
        profile.setPersonnelAttribute(value(row, ATTRIBUTE));
        profile.setEnterpriseName(value(row, ENTERPRISE));
        profile.setDepartmentName(value(row, "*部门名称"));
        profile.setCnPosition(value(row, "*职位"));
        profile.setIsInProjectCountry(switch (String.valueOf(value(row, "*人员是否在项目所在国家"))) {
            case "是", "true", "1" -> true;
            case "否", "false", "0" -> false;
            default -> throw new IllegalArgumentException("是否在项目所在国家无效");
        });
        profile.setDomesticPhone(value(row, "*国内手机号"));
        profile.setReportedCampName(value(row, CAMP));
        profile.setHostCountryRegion(value(row, "所在国地区（州/直辖市）"));
        profile.setHostCountryCity(value(row, "所在国城市"));
        profile.setDomesticProvince(value(row, "国内常住省（直辖市）"));
        profile.setDomesticAddress(value(row, "市、区县、街道、小区等具体地址"));
        profile.setHrAffiliatedUnit(value(row, "*人事关系所在单位"));
        profile.setDepartureAbroadDate(date(value(row, "出国日期")));
        profile.setRotationCycle(value(row, "*轮休周期"));
        profile.setRemarks(value(row, "备注"));
        return profile;
    }

}
