package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import cn.iocoder.yudao.module.personnel.enums.ImportConflictActionEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "管理后台 - 重传文件的导入提交载荷")
public class PersonnelImportCommitReqVO {

    @NotBlank
    @Pattern(regexp = "[a-f0-9]{64}")
    private String fileSha256;

    @NotNull
    @Size(min = 1, max = 5000)
    @Valid
    private List<@NotNull ExpectedRow> expectedRows;

    @NotNull
    @Size(max = 5000)
    @Valid
    private List<@NotNull Resolution> resolutions = new ArrayList<>();

    @Data
    public static class ExpectedRow {
        @NotNull @Positive
        private Integer rowIndex;
        @NotBlank
        private String status;
        private Long employeeId;
        @Schema(description = "预检返回的完整 ISO 时间串，禁止转换为 Date 或毫秒")
        private String employeeUpdateTime;
        private String cnProfileUpdateTime;
    }

    @Data
    public static class Resolution {
        @NotNull @Positive
        private Integer rowIndex;
        @NotNull
        private ImportConflictActionEnum action;
        @Positive
        private Long targetEmployeeId;
    }

}
