package cn.iocoder.yudao.module.pms.enums.pm.project;

import lombok.AllArgsConstructor;
import lombok.Getter;
import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum PmsProjectHealthStatusEnum {
    PLANNING(1, "planning"), IN_PROGRESS(2, "in_progress"), AT_RISK(3, "at_risk"), COMPLETED(4, "completed");
    private final int status;
    private final String value;

    public static PmsProjectHealthStatusEnum fromValue(String value) {
        return Arrays.stream(values()).filter(s -> s.value.equals(value)).findFirst().orElse(null);
    }
    public static String toValue(Integer status) {
        return Arrays.stream(values()).filter(s -> Integer.valueOf(s.status).equals(status))
                .findFirst().orElse(PLANNING).value;
    }
}
