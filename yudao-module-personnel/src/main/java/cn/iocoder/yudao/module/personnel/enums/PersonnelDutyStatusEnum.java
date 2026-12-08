package cn.iocoder.yudao.module.personnel.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum PersonnelDutyStatusEnum implements ArrayValuable<String> {
    ON_DUTY_DAY("ON_DUTY_DAY", "在岗（白班）"),
    ON_DUTY_NIGHT("ON_DUTY_NIGHT", "在岗（夜班）"),
    ON_LEAVE("ON_LEAVE", "休假"),
    ON_HOLD("ON_HOLD", "待命");

    public static final String[] ARRAYS = Arrays.stream(values()).map(PersonnelDutyStatusEnum::getStatus).toArray(String[]::new);
    private final String status;
    private final String name;

    public boolean isOnDuty() {
        return this == ON_DUTY_DAY || this == ON_DUTY_NIGHT;
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }
}
