package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import lombok.Data;
import java.util.List;
import java.util.ArrayList;
import jakarta.validation.constraints.*;

@Data
public class PersonnelSummaryRespVO {
    private long onDutyCount;
    private long totalActiveCount;
    private long pendingTransferCount;
    private long overdueTransferCount;
    private List<Group> plants = new ArrayList<>();
    private List<Group> areas = new ArrayList<>();

    @Data
    public static class Group {
        private String plant;
        private String area;
        private long onDutyCount;
        private long totalActiveCount;
    }
}
