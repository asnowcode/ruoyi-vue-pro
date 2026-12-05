package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import com.fasterxml.jackson.annotation.JsonAutoDetect;

import static com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility.ANY;
import static com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility.NONE;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.ArrayList;
import java.util.List;

@Data
public class PersonnelDeptSummaryRespVO {

    private Long deptId;
    private String deptName;
    private List<Member> records = new ArrayList<>();
    private Stats grandStats = new Stats();
    private List<Plant> plants = new ArrayList<>();
    private List<TeamCompare> teamCompare = new ArrayList<>();
    private List<Offsite> offsite = List.of();

    @Data
    @JsonAutoDetect(fieldVisibility = ANY, getterVisibility = NONE)
    public static class Stats {
        private int dTot;
        private int dCn;
        private int dNi;
        private int dIn;
        private int vTot;
        private int vCn;
        private int vNi;
        private int vIn;
        private int all;
        private int pct;
        private int standby;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Member extends PersonnelEmployeePageRespVO {
        private String deptName;
        private Long teamId;
        private String teamName;
    }

    @Data
    public static class Plant {
        private String plantId;
        private String plantLabel;
        private Stats stats = new Stats();
        private List<Area> areas = new ArrayList<>();
    }

    @Data
    public static class Area {
        private String plantId;
        private String plantLabel;
        private String area;
        private Stats stats = new Stats();
        private List<Team> teams = new ArrayList<>();
    }

    @Data
    public static class Team {
        private Long teamId;
        private String area;
        private String teamName;
        private Stats stats = new Stats();
        private List<Member> members = new ArrayList<>();
    }

    @Data
    public static class TeamCompare {
        private Long teamId;
        private String teamName;
        private Stats plant1 = new Stats();
        private Stats plant2 = new Stats();
        private Stats total = new Stats();
    }

    @Data
    public static class Offsite {
        private String id;
        private String label;
        private int count;
        private String note;
    }
}
