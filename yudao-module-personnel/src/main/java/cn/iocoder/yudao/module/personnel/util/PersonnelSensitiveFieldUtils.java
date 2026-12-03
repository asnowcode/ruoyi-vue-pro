package cn.iocoder.yudao.module.personnel.util;

import cn.hutool.core.util.StrUtil;

public final class PersonnelSensitiveFieldUtils {

    private PersonnelSensitiveFieldUtils() {
    }

    public static String keepStoredIfMasked(String submitted, String stored) {
        return submitted != null && submitted.contains("*") ? stored : StrUtil.trimToNull(submitted);
    }

}
