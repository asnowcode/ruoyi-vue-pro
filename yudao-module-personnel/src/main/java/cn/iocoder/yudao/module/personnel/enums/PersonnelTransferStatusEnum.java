package cn.iocoder.yudao.module.personnel.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum PersonnelTransferStatusEnum implements ArrayValuable<String> {
    PENDING("PENDING", "待处理"),
    ACCEPTED("ACCEPTED", "已接收"),
    REJECTED("REJECTED", "已驳回"),
    CANCELLED("CANCELLED", "已撤回");

    public static final String[] ARRAYS = Arrays.stream(values()).map(PersonnelTransferStatusEnum::getStatus).toArray(String[]::new);
    private final String status;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }
}
