package cn.iocoder.yudao.module.personnel.util;

import cn.hutool.core.util.StrUtil;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class PersonnelCodeNormalizeUtils {

    private PersonnelCodeNormalizeUtils() {
    }

    public static String normalizeNaturalKey(String value) {
        if (value == null) {
            return null;
        }
        return StrUtil.emptyToNull(value.replaceAll("[\\s\\p{Z}-]+", "").toUpperCase(Locale.ROOT));
    }

    public static String normalizeNationality(String value) {
        String nationality = StrUtil.trimToNull(value);
        if (nationality == null) {
            return null;
        }
        return switch (nationality.toUpperCase(Locale.ROOT)) {
            case "中国", "中方", "CHINA", "CN", "CHINESE" -> "Chinese";
            default -> nationality;
        };
    }

    public static LocalDate birthDateFromChinaId(String value) {
        String id = normalizeNaturalKey(value);
        if (id == null || !id.matches("[0-9]{17}[0-9X]")) {
            return null;
        }
        return LocalDate.parse(id.substring(6, 14), DateTimeFormatter.BASIC_ISO_DATE);
    }

}
