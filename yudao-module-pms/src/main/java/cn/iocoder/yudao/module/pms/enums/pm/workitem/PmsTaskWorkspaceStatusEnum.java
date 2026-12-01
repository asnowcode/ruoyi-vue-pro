package cn.iocoder.yudao.module.pms.enums.pm.workitem;

import lombok.AllArgsConstructor;
import lombok.Getter;
import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum PmsTaskWorkspaceStatusEnum {
    BACKLOG("backlog", 1), TODO("todo", 1), IN_PROGRESS("in_progress", 2), REVIEW("review", 2), DONE("done", 3);

    private final String value;
    private final int statusType;

    public String getSystemCode() { return name(); }

    public static boolean isWorkspaceCode(String code) {
        return Arrays.stream(values()).anyMatch(s -> s.name().equals(code));
    }
}
