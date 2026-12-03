package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "管理后台 - 导入原子提交结果，失败时整批回滚")
public class PersonnelImportCommitRespVO {
    private boolean success;
    private int created;
    private int updated;
    private int skipped;
    private List<Conflict> conflicts = new ArrayList<>();

    @Data
    public static class Conflict {
        private Integer rowIndex;
        private String reason;
    }
}
