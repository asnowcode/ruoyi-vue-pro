package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import lombok.Data;
import java.util.List;
import java.util.ArrayList;
import jakarta.validation.constraints.*;

@Data
public class PersonnelImportPreviewRespVO {
    private boolean valid;
    private String fileSha256;
    private int createCount;
    private int updateCount;
    private List<Issue> errors = new ArrayList<>();
    private List<Issue> warnings = new ArrayList<>();

    @Data
    @lombok.AllArgsConstructor
    public static class Issue {
        private int rowIndex;
        private String code;
        private String message;
    }
}
