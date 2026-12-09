package cn.iocoder.yudao.module.personnel.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum PersonnelTypeEnum implements ArrayValuable<String> {
    OWN_DIRECT("OWN_DIRECT", "自有/直编"),
    DEPT_MANAGED_CONTRACTOR("DEPT_MANAGED_CONTRACTOR", "部门直管承包商"),
    PURE_CONTRACTOR("PURE_CONTRACTOR", "纯承包商/属地管理");

    public static final String[] ARRAYS = Arrays.stream(values()).map(PersonnelTypeEnum::getType).toArray(String[]::new);
    private final String type;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }
}
