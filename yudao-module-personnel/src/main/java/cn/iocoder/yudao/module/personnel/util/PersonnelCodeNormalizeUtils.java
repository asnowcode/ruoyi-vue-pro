package cn.iocoder.yudao.module.personnel.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;

import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.List;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.EMPLOYEE_PLANT_INVALID;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.EMPLOYEE_PHONE_FORMAT_INVALID;

public final class PersonnelCodeNormalizeUtils {

    private PersonnelCodeNormalizeUtils() {
    }

    public static String normalizeNaturalKey(String value) {
        if (value == null) {
            return null;
        }
        // NFKC folds full-width letters/digits so Ｅ－12 and E-12 collide on the same key
        return StrUtil.emptyToNull(Normalizer.normalize(value, Normalizer.Form.NFKC)
                .replaceAll("[\\s\\p{Z}\\p{Pd}]+", "").toUpperCase(Locale.ROOT));
    }

    public static String normalizeNationality(String value) {
        String nationality = StrUtil.trimToNull(value);
        if (nationality == null) {
            return null;
        }
        String folded = Normalizer.normalize(Normalizer.normalize(nationality, Normalizer.Form.NFKC), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[\\s\\p{Z}]+", " ").replaceAll("\\s*([()])\\s*", "$1")
                .toUpperCase(Locale.ROOT);
        return switch (folded) {
            case "中国", "中方", "CHINA", "CN", "CHINESE", "CHINE", "CHINOIS", "CHINOISE", "中国 (CHINESE)", "中国(CHINESE)" -> "Chinese";
            case "尼日尔", "尼方", "NIGER", "NE", "NIGERIEN", "NIGERIENNE", "尼日尔 (NIGERIEN)", "尼日尔(NIGERIEN)" -> "Nigerien";
            case "巴基斯坦", "PAKISTAN", "PAKISTANI", "PK", "巴基斯坦 (PAKISTANI)", "巴基斯坦(PAKISTANI)" -> "Pakistani";
            case "印度", "INDIA", "INDIAN", "IN", "INDE", "INDIEN", "INDIENNE", "印度 (INDIAN)", "印度(INDIAN)" -> "Indian";
            case "尼日利亚", "NIGERIA", "NIGERIAN", "NG", "尼日利亚 (NIGERIAN)", "尼日利亚(NIGERIAN)" -> "Nigerian";
            case "苏丹", "SUDAN", "SUDANESE", "SD", "苏丹 (SUDANESE)", "苏丹(SUDANESE)" -> "Sudanese";
            case "埃及", "EGYPT", "EGYPTIAN", "EGYPTIANS", "EG", "EGYPTE", "EGYPTIEN", "EGYPTIENNE", "埃及 (EGYPTIAN)", "埃及(EGYPTIAN)" -> "Egyptian";
            default -> nationality;
        };
    }

    public static void normalizeCodes(PersonnelEmployeeDO employee,
            List<cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO> areas) {
        employee.setNationality(normalizeNationality(employee.getNationality()));
        if (employee.getDutyStatus() != null) {
            employee.setDutyStatus(normalizeDutyStatus(employee.getDutyStatus()));
        }
        String area = StrUtil.trimToNull(employee.getArea());
        employee.setArea(area == null ? null : areas.stream().map(dict -> dict.getValue())
                .filter(value -> value.equalsIgnoreCase(area)).findFirst().orElse(area));
    }

    public static String resolvePlant(String value, List<DictDataRespDTO> plants) {
        String plant = StrUtil.trimToNull(value);
        if (plant == null) {
            return null;
        }
        List<DictDataRespDTO> enabled = plants.stream()
                .filter(dict -> !CommonStatusEnum.DISABLE.getStatus().equals(dict.getStatus())).toList();
        for (DictDataRespDTO dict : enabled) {
            if (plant.equalsIgnoreCase(StrUtil.trim(dict.getValue()))) {
                return dict.getValue();
            }
        }
        for (DictDataRespDTO dict : enabled) {
            if (plant.equalsIgnoreCase(StrUtil.trim(dict.getLabel()))) {
                return dict.getValue();
            }
        }
        throw exception(EMPLOYEE_PLANT_INVALID);
    }

    public static String plantLabel(String plant) {
        if (plant == null) {
            return "";
        }
        if ("UNASSIGNED".equals(plant)) {
            return "未分配厂区";
        }
        String label = DictFrameworkUtils.parseDictDataLabel("personnel_plant", plant);
        return label == null ? plant : label;
    }

    public static List<String> dutyStatusAliases(String status) {
        return switch (status) {
            case "ON_DUTY", "ON_DUTY_DAY" -> List.of("ON_DUTY_DAY", "ON DUTY DAY", "在岗（白班）", "在岗(白班)", "白班",
                    "ON_DUTY", "ON DUTY", "当班", "在岗", "在岗(ONDUTY)", "在岗 (ONDUTY)", "在岗（白班）(ON DUTY - DAY)");
            case "ON_DUTY_NIGHT" -> List.of("ON_DUTY_NIGHT", "ON DUTY NIGHT", "在岗（夜班）", "在岗(夜班)", "夜班", "在岗（夜班）(ON DUTY - NIGHT)");
            case "ON_LEAVE" -> List.of("ON_LEAVE", "ON LEAVE", "ON_VACATION", "ON VACATION", "VACATION", "休假", "休假中", "休假(ONLEAVE)", "休假 (ONLEAVE)", "休假 (ON LEAVE)");
            case "ON_HOLD" -> List.of("ON_HOLD", "ON HOLD", "待命", "STANDBY", "待命 (ON HOLD)");
            default -> java.util.stream.Stream.of("ON_DUTY_DAY", "ON_DUTY_NIGHT", "ON_LEAVE")
                    .flatMap(code -> dutyStatusAliases(code).stream()).toList();
        };
    }

    public static String normalizeDutyStatus(String value) {
        String status = StrUtil.blankToDefault(StrUtil.trim(value), "").toUpperCase(Locale.ROOT);
        for (String canonical : List.of("ON_DUTY_DAY", "ON_DUTY_NIGHT", "ON_LEAVE", "ON_HOLD")) {
            if (dutyStatusAliases(canonical).contains(status)) {
                return canonical;
            }
        }
        return "ON_HOLD";
    }

    public static String normalizePhoneNo(String value) {
        String phone = value == null ? "" : value.replaceAll("[\\s\\p{Z}\\p{Pd}]+", "").replaceFirst("\\.0$", "");
        if (phone.startsWith("00")) {
            phone = "+" + phone.substring(2);
        } else if (phone.matches("227[0-9]{8}")) {
            phone = "+" + phone;
        } else if (phone.matches("[0-9]{7,15}")) {
            phone = "+227" + phone;
        }
        if (!phone.matches("\\+[0-9]{7,15}")) {
            throw exception(EMPLOYEE_PHONE_FORMAT_INVALID);
        }
        return phone;
    }

    public static String normalizeCompany(String value) {
        String company = StrUtil.trimToNull(value);
        return company != null && ("CPDGE".equalsIgnoreCase(company)
                || "CPTDC(北京富鼎)".equalsIgnoreCase(Normalizer.normalize(company, Normalizer.Form.NFKC)))
                ? "CPTDC" : company;
    }

    public static String normalizePersonnelType(String value) {
        String type = StrUtil.trimToNull(value);
        if (type == null) {
            return null;
        }
        String folded = Normalizer.normalize(type, Normalizer.Form.NFKC)
                .replaceAll("[\\s\\p{Z}]+", " ")
                .replaceAll("\\s*/\\s*", "/")
                .toUpperCase(Locale.ROOT);
        return switch (folded) {
            case "OWN_DIRECT", "OWN DIRECT", "自有/直编", "自有直编", "自有直管", "自有/直管" -> "OWN_DIRECT";
            case "DEPT_MANAGED_CONTRACTOR", "DEPT MANAGED CONTRACTOR", "部门直管承包商" -> "DEPT_MANAGED_CONTRACTOR";
            case "PURE_CONTRACTOR", "PURE CONTRACTOR", "纯承包商/属地管理", "纯承包商" -> "PURE_CONTRACTOR";
            default -> type;
        };
    }

    public static String normalizeNationalityBucket(String value) {
        String nationality = normalizeNationality(value);
        if (nationality == null) {
            return "International";
        }
        return switch (nationality.toUpperCase(Locale.ROOT)) {
            case "CHINESE" -> "Chinese";
            case "NIGERIEN" -> "Nigerien";
            default -> "International";
        };
    }

    public static LocalDate birthDateFromChinaId(String value) {
        String id = normalizeNaturalKey(value);
        if (id == null || !id.matches("[0-9]{17}[0-9X]")) {
            return null;
        }
        try {
            return LocalDate.parse(id.substring(6, 14), DateTimeFormatter.BASIC_ISO_DATE);
        } catch (DateTimeException e) {
            return null; // impossible date: caller falls back like a missing 18-digit ID
        }
    }

}
