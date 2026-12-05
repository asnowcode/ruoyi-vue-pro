package cn.iocoder.yudao.module.personnel.util;

import cn.hutool.core.util.StrUtil;

import java.text.Normalizer;
import java.time.DateTimeException;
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
        // NFKC folds full-width letters/digits so Ｅ－12 and E-12 collide on the same key
        return StrUtil.emptyToNull(Normalizer.normalize(value, Normalizer.Form.NFKC)
                .replaceAll("[\\s\\p{Z}\\p{Pd}]+", "").toUpperCase(Locale.ROOT));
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

    public static String normalizeDutyStatus(String value) {
        String status = StrUtil.trimToNull(value);
        if (status == null) {
            return null;
        }
        return switch (status.toUpperCase(Locale.ROOT)) {
            case "ON_DUTY", "ON DUTY", "当班", "在岗" -> "ON_DUTY";
            case "ON_LEAVE", "ON LEAVE", "休假", "休假中" -> "ON_LEAVE";
            case "STANDBY", "待命" -> "STANDBY";
            default -> status;
        };
    }

    public static String normalizeNationalityBucket(String value) {
        String nationality = normalizeNationality(value);
        if (nationality == null) {
            return "International";
        }
        return switch (nationality.toUpperCase(Locale.ROOT)) {
            case "CHINESE" -> "Chinese";
            case "NIGERIEN", "NIGER", "NE", "尼日尔", "尼方" -> "Nigerien";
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
