package cn.iocoder.yudao.module.personnel.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum EntryTypeEnum implements ArrayValuable<String> {

    SINGLE("SINGLE", "单次入境"),
    DOUBLE("DOUBLE", "两次入境"),
    MULTIPLE("MULTIPLE", "多次入境");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(EntryTypeEnum::getType).toArray(String[]::new);

    private final String type;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
