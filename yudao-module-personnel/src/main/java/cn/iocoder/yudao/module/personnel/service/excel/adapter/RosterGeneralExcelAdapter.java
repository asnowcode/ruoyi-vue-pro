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

    public static final java.util.List<String> CHINESE_HEADERS = java.util.List.of(
            "*所属部门", "Section（路）", "*员工工号", "*中文姓名", "*英文姓名", "*性别", "*出生日期", "年龄（自动计算）",
            "血型", "*国籍", "*护照号 / ID信息", "护照有效期", "*联系电话（默认+227）", "*电子邮箱", "*片区",
            "*工作地点", "*所属公司", "*人员类别", "合同号", "*岗位", "现场经理", "持证情况", "*排班状态", "本次航班到达日期", "休假日期", "备注");
    public static final java.util.List<String> ENGLISH_HEADERS = java.util.List.of(
            "*Department", "Section", "*Employee No.", "*Chinese Name", "*English Name", "*Sex", "*Birth Date", "Age (Auto)",
            "Blood Type", "*Nationality", "*Passport No. / ID No.", "Passport End Date", "*Phone No. (Default +227)", "*Email", "*Area",
            "*Work Location", "*Company", "*Personnel Type", "Contract No.", "*Position", "Site Manager", "Certificates", "*Duty Status",
            "Arrival Date of This Shift", "Vacation Date", "Remarks");
    /** 导入模板标准 25 列（含持证情况，无 Section（路）列，导入时由岗位自动映射对应组/路） */
    public static final java.util.List<String> IMPORT_CHINESE_HEADERS = java.util.List.of(
            "*所属部门", "*员工工号", "*中文姓名", "*英文姓名", "*性别", "*出生日期", "年龄（自动计算）",
            "血型", "*国籍", "*护照号 / ID信息", "护照有效期", "*联系电话（默认+227）", "*电子邮箱", "*片区",
            "*工作地点", "*所属公司", "*人员类别", "合同号", "*岗位", "现场经理", "持证情况", "*排班状态", "本次航班到达日期", "休假日期", "备注");
    public static final java.util.List<String> IMPORT_ENGLISH_HEADERS = java.util.List.of(
            "*Department", "*Employee No.", "*Chinese Name", "*English Name", "*Sex", "*Birth Date", "Age (Auto)",
            "Blood Type", "*Nationality", "*Passport No. / ID No.", "Passport End Date", "*Phone No. (Default +227)", "*Email", "*Area",
            "*Work Location", "*Company", "*Personnel Type", "Contract No.", "*Position", "Site Manager", "Certificates", "*Duty Status",
            "Arrival Date of This Shift", "Vacation Date", "Remarks");

    private static final Pattern SPACE_PATTERN = Pattern.compile("[\\s\\p{Z}]+");
    private static final Set<String> VALID_BLOOD_TYPES = Set.of(
            "A", "B", "AB", "O", "UNKNOWN");
    private static final String[] AREA_HEADERS = {"Area", "Location", "片区", "入场大区"};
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
        employee.setPersonnelType(PersonnelCodeNormalizeUtils.normalizePersonnelType(get(normalized, "Personnel Type", "人员类别")));
        employee.setPosition(get(normalized, "Position", "岗位", "岗位 / 职位", "职位"));
        if (hasNormalizedHeader(normalized, DUTY_HEADERS)) {
            String raw = get(normalized, DUTY_HEADERS);
            String code = PersonnelCodeNormalizeUtils.normalizeDutyStatus(raw);
            if (raw == null || !PersonnelCodeNormalizeUtils.dutyStatusAliases(code).contains(raw.toUpperCase(Locale.ROOT))) {
                throw new IllegalArgumentException("排班状态无效");
            }
            employee.setDutyStatus(code);
        }
        employee.setShiftArrivalDate(date(get(normalized, "Arrival Date of This Shift", "本班次到达日期", "本次航班到达日期")));
        employee.setVacationDate(date(get(normalized, "Vacation Date", "休假日期")));
        employee.setWorkLocation(get(normalized, "Work Location", "工作地点"));
        employee.setContractNo(get(normalized, "Contract No.", "Contract No", "合同号"));
        employee.setCompany(get(normalized, "Company", "所属公司", "原公司", "承包商", "公司"));
        employee.setPassportNo(get(normalized, "Passport No. / ID No.", "护照号 / ID信息", "Passport No.", "Passport No", "护照号", "护照号码"));
        employee.setPassportEndDate(date(get(normalized, "Passport End Date", "护照有效期", "护照有效期截止日")));
        employee.setPhoneNo(get(normalized, "Phone No. (Default +227)", "联系电话（默认+227）", "Phone No.", "Phone No", "联系电话", "工作/当地联系电话"));
        employee.setEmail(get(normalized, "Email", "电子邮箱"));
        employee.setRemarks(get(normalized, "Remarks", "备注"));
        employee.setSiteManager(get(normalized, "Site Manager", "现场经理"));
        employee.setCertificates(get(normalized, "Certificates", "持证情况", "持证"));
        return employee;
    }

    public static Integer sex(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (Ascii.toLowerCase(raw.trim())) {
            case "1", "m", "male", "男" -> 1;
            case "2", "f", "female", "女" -> 2;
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
        return header == null ? "" : Ascii.toLowerCase(SPACE_PATTERN.matcher(header).replaceAll(" ").trim().replaceFirst("^\\*+", "").trim());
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
