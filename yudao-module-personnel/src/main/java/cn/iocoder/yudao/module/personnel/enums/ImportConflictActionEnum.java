package cn.iocoder.yudao.module.personnel.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ImportConflictActionEnum implements ArrayValuable<String> {

    SKIP("SKIP", "跳过"),
    BIND_EMPLOYEE("BIND_EMPLOYEE", "绑定已有员工"),
    FORCE_CREATE("FORCE_CREATE", "强制新增");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ImportConflictActionEnum::getAction).toArray(String[]::new);

    private final String action;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
