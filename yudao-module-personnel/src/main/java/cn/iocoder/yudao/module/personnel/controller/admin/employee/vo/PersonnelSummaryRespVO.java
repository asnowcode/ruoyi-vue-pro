package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import lombok.Data;
import java.util.List;
import java.util.ArrayList;
import jakarta.validation.constraints.*;

@Data
public class PersonnelSummaryRespVO {
    private long onDutyCount;
    private long onDutyChineseCount;
    private long onDutyNigerienCount;
    private long onDutyInternationalCount;
    private long onLeaveCount;
    private long onLeaveChineseCount;
    private long onLeaveNigerienCount;
    private long onLeaveInternationalCount;
    private long onHoldCount;
    private long totalActiveCount;
    private long pendingTransferCount;
    private long overdueTransferCount;
    private List<Group> plants = new ArrayList<>();
    private List<Group> areas = new ArrayList<>();
    private List<Group> sections = new ArrayList<>();

    @Data
    public static class Group {
        private String plant;
        private String area;
        private Long deptId;
        private String sectionName;
        private long onDutyCount;
        private long onDutyChineseCount;
        private long onDutyNigerienCount;
        private long onDutyInternationalCount;
        private long onLeaveCount;
        private long onLeaveChineseCount;
        private long onLeaveNigerienCount;
        private long onLeaveInternationalCount;
        private long onHoldCount;
        private long totalActiveCount;
    }
}
