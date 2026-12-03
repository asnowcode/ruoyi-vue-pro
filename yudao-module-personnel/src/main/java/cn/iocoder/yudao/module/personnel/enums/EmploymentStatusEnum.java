package cn.iocoder.yudao.module.personnel.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum EmploymentStatusEnum implements ArrayValuable<String> {

    ACTIVE("ACTIVE", "在职"),
    DEMOBILIZED("DEMOBILIZED", "已撤场");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(EmploymentStatusEnum::getStatus).toArray(String[]::new);

    private final String status;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
