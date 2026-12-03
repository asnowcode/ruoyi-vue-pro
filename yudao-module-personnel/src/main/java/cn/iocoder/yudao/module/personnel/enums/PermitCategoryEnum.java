package cn.iocoder.yudao.module.personnel.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum PermitCategoryEnum implements ArrayValuable<String> {

    ENTRY_VISA("ENTRY_VISA", "入境签证"),
    RESIDENCE_PERMIT("RESIDENCE_PERMIT", "居留证"),
    WORK_PERMIT("WORK_PERMIT", "工作许可");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(PermitCategoryEnum::getCategory).toArray(String[]::new);

    private final String category;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
