package cn.iocoder.yudao.module.personnel.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum PermitProcessStatusEnum implements ArrayValuable<String> {

    APPLYING("APPLYING", "办理中"),
    VALID("VALID", "有效"),
    EXPIRING("EXPIRING", "即将到期"),
    EXPIRED("EXPIRED", "已过期"),
    CANCELLED("CANCELLED", "已取消");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(PermitProcessStatusEnum::getStatus).toArray(String[]::new);

    private final String status;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
