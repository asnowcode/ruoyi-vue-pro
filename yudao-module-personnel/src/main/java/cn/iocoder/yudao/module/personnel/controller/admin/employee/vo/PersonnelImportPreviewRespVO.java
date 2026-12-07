package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "管理后台 - 无状态导入预检结果")
public class PersonnelImportPreviewRespVO {

    private String fileSha256;
    private List<Row> rows = new ArrayList<>();

    @Data
    public static class Row {
        @Schema(description = "Excel 行号，从 1 开始")
        private Integer rowIndex;
        @Schema(description = "CREATE / UPDATE / INVALID / CONFLICT_NEED_REVIEW / IDENTITY_LOCKED_SKIP")
        private String status;
        private String reason;
        private String employeeNo;
        private String chineseName;
        private String englishName;
        private String nationality;
        private String deptName;
        private Long employeeId;
        @Schema(description = "ISO LocalDateTime，原样回传以保留亚毫秒精度")
        private String employeeUpdateTime;
        private String cnProfileUpdateTime;
        private List<Candidate> candidates = new ArrayList<>();
    }

    @Data
    public static class Candidate {
        private Long employeeId;
        @Schema(description = "仅脱敏姓名，不包含原始证件号码")
        private String summary;
        @Schema(description = "非敏感区分摘要（工号/岗位/公司）")
        private String detail;
        @Schema(description = "ISO LocalDateTime，原样回传以保留亚毫秒精度")
        private String employeeUpdateTime;
        private String cnProfileUpdateTime;
    }

}
