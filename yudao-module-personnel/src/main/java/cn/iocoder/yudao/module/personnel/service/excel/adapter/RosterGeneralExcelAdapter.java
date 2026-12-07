package cn.iocoder.yudao.module.personnel.service.excel.adapter;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.util.PersonnelCodeNormalizeUtils;
import com.google.common.base.Ascii;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class RosterGeneralExcelAdapter {

    private static final Pattern SPACE_PATTERN = Pattern.compile("[\\s\\p{Z}]+");
    private static final Set<String> VALID_BLOOD_TYPES = Set.of(
            "A", "B", "AB", "O", "A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-", "UNKNOWN");
    private static final String[] AREA_HEADERS = {"Area", "Location", "片区", "入场大区"};
    private static final String[] PLANT_HEADERS = {"Plant", "所属厂区"};
    private static final String[] DUTY_HEADERS = {"Duty Status", "排班/当班状态", "排班状态", "Status"};

    public boolean isHeader(Map<Integer, String> row) {
        var headers = row.values().stream().map(RosterGeneralExcelAdapter::normalizeHeader).toList();
        boolean hasNat = headers.contains(normalizeHeader("Nationality"))
                || headers.contains(normalizeHeader("*Nationality"))
                || headers.contains(normalizeHeader("国籍"))
                || headers.contains(normalizeHeader("*国籍"));
        boolean hasName = headers.contains(normalizeHeader("English Name"))
                || headers.contains(normalizeHeader("*English Name"))
                || headers.contains(normalizeHeader("英文姓名"))
                || headers.contains(normalizeHeader("*英文姓名"))
                || headers.contains(normalizeHeader("Chinese Name"))
                || headers.contains(normalizeHeader("*Chinese Name"))
                || headers.contains(normalizeHeader("中文姓名"))
                || headers.contains(normalizeHeader("*中文姓名"));
        return hasNat && hasName;
    }

    public PersonnelEmployeeDO adapt(Map<String, String> row) {
        Map<String, String> normalized = normalizeRow(row);
        PersonnelEmployeeDO employee = new PersonnelEmployeeDO();
        employee.setEmployeeNo(get(normalized, "Employee No.", "Employee No", "Employee Number", "员工工号", "工号"));
        employee.setChineseName(get(normalized, "Chinese Name", "*Chinese Name", "中文姓名", "*中文姓名"));
        employee.setEnglishName(get(normalized, "English Name", "*English Name", "英文姓名", "*英文姓名"));
        employee.setSex(sex(get(normalized, "Sex", "Gender", "性别")));
        employee.setBirthDate(date(get(normalized, "Birth Date", "出生日期")));
        employee.setBloodType(bloodType(get(normalized, "Blood Type", "血型")));
        employee.setNationality(PersonnelCodeNormalizeUtils.normalizeNationality(
                get(normalized, "Nationality", "*Nationality", "国籍", "*国籍")));
        employee.setArea(get(normalized, AREA_HEADERS));
        employee.setPlant(get(normalized, PLANT_HEADERS));
        employee.setPosition(get(normalized, "Position", "岗位", "岗位 / 职位", "职位"));
        if (hasNormalizedHeader(normalized, DUTY_HEADERS)) {
            employee.setDutyStatus(PersonnelCodeNormalizeUtils.normalizeDutyStatus(get(normalized, DUTY_HEADERS)));
        }
        employee.setShiftArrivalDate(date(get(normalized, "Arrival Date of This Shift", "本班次到达日期")));
        employee.setVacationDate(date(get(normalized, "Vacation Date", "休假日期")));
        employee.setWorkLocation(get(normalized, "Work Location", "工作地点"));
        employee.setLivingCamp(get(normalized, "Living Camp", "LivingCamp", "居住营地"));
        employee.setContractNo(get(normalized, "Contract No.", "Contract No", "合同号"));
        employee.setContractor(get(normalized, "Contractor", "合同公司", "分包商"));
        employee.setCompany(get(normalized, "Company", "所属公司", "原公司", "承包商", "公司"));
        employee.setMedicalCheckup(get(normalized, "Medical Check-up", "体检情况"));
        employee.setOverseasSecurityTraining(get(normalized, "Oversees Security Training", "Overseas Security Training", "海外防恐培训"));
        employee.setNigerWorkApprovalStatus(get(normalized, "Approval Status For Working at Niger", "尼日尔工作立项"));
        employee.setPassportNo(get(normalized, "Passport No.", "Passport No", "护照号", "护照号码"));
        employee.setPassportEndDate(date(get(normalized, "Passport End Date", "护照有效期", "护照有效期截止日")));
        employee.setPhoneNo(get(normalized, "Phone No.", "Phone No", "联系电话", "工作/当地联系电话"));
        employee.setEmail(get(normalized, "Email", "电子邮箱"));
        String chinaId = get(normalized, "China I.D. No.", "中国身份证号");
        String localId = get(normalized, "Local I.D. No.", "当地身份证号", "当地/外籍身份证号");
        String fallbackId = get(normalized, "I.D. No.");
        if ("Chinese".equals(employee.getNationality())) {
            employee.setChinaIdNo(chinaId != null ? chinaId : fallbackId);
            employee.setLocalIdNo(localId);
        } else {
            employee.setLocalIdNo(localId != null ? localId : (chinaId != null ? chinaId : fallbackId));
        }
        employee.setRemarks(get(normalized, "Remarks", "备注"));
        employee.setUniformSize(get(normalized, "Uniform Size", "工服尺码"));
        employee.setSiteManager(get(normalized, "Site Manager", "现场经理"));
        return employee;
    }

    public static Integer sex(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (Ascii.toLowerCase(raw.trim())) {
            case "1", "m", "male", "男" -> 1;
            case "2", "f", "female", "女" -> 2;
            case "0", "unknown", "未知" -> 0;
            default -> throw new IllegalArgumentException("性别无效");
        };
    }

    public static String bloodType(String raw) {
        if (raw == null) {
            return null;
        }
        String normalized = raw.replace("型", "").trim().toUpperCase(Locale.ROOT);
        if ("未知".equals(normalized)) {
            return "UNKNOWN";
        }
        if (VALID_BLOOD_TYPES.contains(normalized)) {
            return normalized;
        }
        throw new IllegalArgumentException("血型无效");
    }

    public boolean hasAreaHeader(Map<String, String> row) {
        return hasHeader(row, AREA_HEADERS);
    }

    public boolean hasPlantHeader(Map<String, String> row) {
        return hasHeader(row, PLANT_HEADERS);
    }

    public static boolean hasHeader(Map<String, String> row, String... headers) {
        return hasNormalizedHeader(normalizeRow(row), headers);
    }

    public static String value(Map<String, String> row, String... headers) {
        return get(normalizeRow(row), headers);
    }

    public static Map<String, String> normalizeRow(Map<String, String> row) {
        if (row instanceof NormalizedRowMap) {
            return row;
        }
        NormalizedRowMap normalized = new NormalizedRowMap();
        for (var cell : row.entrySet()) {
            String key = normalizeHeader(cell.getKey());
            String val = StrUtil.trimToNull(cell.getValue());
            if (!normalized.containsKey(key) || normalized.get(key) == null) {
                normalized.put(key, val);
            }
        }
        return normalized;
    }

    private static final class NormalizedRowMap extends LinkedHashMap<String, String> {
    }

    private static boolean hasNormalizedHeader(Map<String, String> normalized, String... headers) {
        for (String header : headers) {
            if (normalized.containsKey(normalizeHeader(header))) {
                return true;
            }
        }
        return false;
    }

    private static String get(Map<String, String> normalized, String... headers) {
        for (String header : headers) {
            String val = normalized.get(normalizeHeader(header));
            if (val != null) {
                return val;
            }
        }
        return null;
    }

    public static String normalizeHeader(String header) {
        return header == null ? "" : Ascii.toLowerCase(SPACE_PATTERN.matcher(header).replaceAll(" ").trim());
    }

    public static LocalDate date(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.endsWith(" 00:00:00") || trimmed.endsWith("T00:00:00")) {
            trimmed = trimmed.substring(0, trimmed.length() - 9).trim();
        }
        String normalized = trimmed.replace('/', '-').replace('.', '-');
        return LocalDate.parse(normalized, DateTimeFormatter.ofPattern("uuuu-M-d")
                .withResolverStyle(java.time.format.ResolverStyle.STRICT));
    }

}
