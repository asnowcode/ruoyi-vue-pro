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
