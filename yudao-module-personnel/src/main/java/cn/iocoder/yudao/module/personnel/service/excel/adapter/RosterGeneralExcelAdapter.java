package cn.iocoder.yudao.module.personnel.service.excel.adapter;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.util.PersonnelCodeNormalizeUtils;
import com.google.common.base.Ascii;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;

public class RosterGeneralExcelAdapter {

    private static final String[] AREA_HEADERS = {"Area", "Location"};
    private static final String[] PLANT_HEADERS = {"Plant", "所属厂区"};

    public boolean isHeader(Map<Integer, String> row) {
        var headers = row.values().stream().map(RosterGeneralExcelAdapter::normalizeHeader).toList();
        return headers.contains(normalizeHeader("Nationality")) && headers.contains(normalizeHeader("English Name"));
    }

    public PersonnelEmployeeDO adapt(Map<String, String> row) {
        PersonnelEmployeeDO employee = new PersonnelEmployeeDO();
        employee.setEmployeeNo(value(row, "Employee No.", "Employee No", "Employee Number"));
        employee.setChineseName(value(row, "Chinese Name"));
        employee.setEnglishName(value(row, "English Name"));
        employee.setNationality(PersonnelCodeNormalizeUtils.normalizeNationality(value(row, "Nationality")));
        employee.setArea(value(row, AREA_HEADERS));
        employee.setPlant(value(row, PLANT_HEADERS));
        employee.setPosition(value(row, "Position"));
        if (row.keySet().stream().map(RosterGeneralExcelAdapter::normalizeHeader)
                .anyMatch(header -> java.util.List.of("duty status", "排班/当班状态", "status").contains(header))) {
            employee.setDutyStatus(PersonnelCodeNormalizeUtils.normalizeDutyStatus(
                    value(row, "Duty Status", "排班/当班状态", "Status")));
        }
        employee.setShiftArrivalDate(date(value(row, "Arrival Date of This Shift")));
        employee.setVacationDate(date(value(row, "Vacation Date")));
        employee.setWorkLocation(value(row, "Work Location"));
        employee.setLivingCamp(value(row, "Living Camp", "LivingCamp"));
        employee.setContractNo(value(row, "Contract No."));
        employee.setContractor(value(row, "Contractor"));
        employee.setCompany(value(row, "Company"));
        employee.setMedicalCheckup(value(row, "Medical Check-up"));
        employee.setOverseasSecurityTraining(value(row, "Oversees Security Training", "Overseas Security Training"));
        employee.setNigerWorkApprovalStatus(value(row, "Approval Status For Working at Niger"));
        employee.setPassportNo(value(row, "Passport No."));
        employee.setPassportEndDate(date(value(row, "Passport End Date")));
        employee.setPhoneNo(value(row, "Phone No."));
        String id = value(row, "China I.D. No.", "I.D. No.");
        if ("Chinese".equals(employee.getNationality())) {
            employee.setChinaIdNo(id);
        } else {
            employee.setLocalIdNo(id);
        }
        employee.setRemarks(value(row, "Remarks"));
        employee.setUniformSize(value(row, "Uniform Size"));
        employee.setSiteManager(value(row, "Site Manager"));
        return employee;
    }

    public boolean hasAreaHeader(Map<String, String> row) {
        return hasHeader(row, AREA_HEADERS);
    }

    public boolean hasPlantHeader(Map<String, String> row) {
        return hasHeader(row, PLANT_HEADERS);
    }

    public static boolean hasHeader(Map<String, String> row, String... headers) {
        for (String header : headers) {
            String normalized = normalizeHeader(header);
            for (String key : row.keySet()) {
                if (normalized.equals(normalizeHeader(key))) {
                    return true;
                }
            }
        }
        return false;
    }

    public static String value(Map<String, String> row, String... headers) {
        for (String header : headers) {
            String normalized = normalizeHeader(header);
            for (var cell : row.entrySet()) {
                if (normalized.equals(normalizeHeader(cell.getKey()))) {
                    String value = StrUtil.trimToNull(cell.getValue());
                    if (value != null) {
                        return value;
                    }
                }
            }
        }
        return null;
    }

    public static String normalizeHeader(String header) {
        return header == null ? "" : Ascii.toLowerCase(header.replaceAll("[\\s\\p{Z}]+", " ").trim());
    }

    public static LocalDate date(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.replace('/', '-').replace('.', '-');
        return LocalDate.parse(normalized, DateTimeFormatter.ofPattern("uuuu-M-d")
                .withResolverStyle(java.time.format.ResolverStyle.STRICT));
    }

}
