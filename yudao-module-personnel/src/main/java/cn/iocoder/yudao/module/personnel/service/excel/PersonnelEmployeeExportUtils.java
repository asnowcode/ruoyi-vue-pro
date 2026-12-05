package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.excel.core.handler.ColumnWidthMatchStyleStrategy;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelDeptSummaryRespVO;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelDeptSummaryRespVO.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.fesod.sheet.FesodSheet;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

public final class PersonnelEmployeeExportUtils {

    private static final List<String> ROSTER_HEADERS = List.of("员工工号", "中文姓名", "英文姓名", "性别", "出生日期", "血型", "国籍",
            "中国身份证号", "当地身份证号", "护照号", "护照有效期", "联系电话", "电子邮箱", "所属部门 / 路", "所属厂区", "片区",
            "承包商", "分包商", "合同号", "岗位 / 职位", "现场经理", "排班状态", "本班次到达日期", "休假日期", "工作地点", "居住营地",
            "体检情况", "海外防恐培训", "尼日尔工作立项", "工服尺码", "备注", "在职状态");
    private static final List<String> TEAM_HEADERS = List.of("员工工号", "中文姓名", "英文姓名", "性别", "国籍", "所属部门 / 路",
            "所属厂区", "片区", "岗位 / 职位", "排班状态", "联系电话", "工作地点", "居住营地");

    private PersonnelEmployeeExportUtils() {
    }

    public static void writeRoster(HttpServletResponse response, List<PersonnelEmployeeDO> employees,
                                   Map<Long, String> paths, boolean sensitive) throws IOException {
        List<Integer> columns = IntStream.range(0, ROSTER_HEADERS.size())
                .filter(index -> sensitive || index < 7 || index > 9).boxed().toList();
        List<List<Object>> rows = new ArrayList<>();
        for (PersonnelEmployeeDO employee : employees) {
            List<Object> values = Arrays.asList(employee.getEmployeeNo(), employee.getChineseName(), employee.getEnglishName(),
                    label("system_user_sex", employee.getSex()), employee.getBirthDate(), employee.getBloodType(), label("personnel_nationality", employee.getNationality()),
                    employee.getChinaIdNo(), employee.getLocalIdNo(), employee.getPassportNo(), employee.getPassportEndDate(),
                    employee.getPhoneNo(), employee.getEmail(), paths.get(employee.getDeptId()), label("personnel_plant", employee.getPlant()), employee.getArea(),
                    employee.getCompany(), employee.getContractor(), employee.getContractNo(), employee.getPosition(), employee.getSiteManager(),
                    label("personnel_duty_status", employee.getDutyStatus()), employee.getShiftArrivalDate(), employee.getVacationDate(), employee.getWorkLocation(),
                    employee.getLivingCamp(), employee.getMedicalCheckup(), employee.getOverseasSecurityTraining(),
                    employee.getNigerWorkApprovalStatus(), employee.getUniformSize(), employee.getRemarks(), label("personnel_employment_status", employee.getEmploymentStatus()));
            rows.add(columns.stream().map(index -> text(values.get(index))).toList());
        }
        ExcelUtils.write(response, sensitive ? "人员花名册-明文.xlsx" : "人员花名册.xlsx", "人员花名册",
                columns.stream().map(index -> List.of(ROSTER_HEADERS.get(index))).toList(), rows);
    }

    public static void writeDeptSummary(HttpServletResponse response, PersonnelDeptSummaryRespVO summary) throws IOException {
        List<List<String>> headers = new ArrayList<>();
        headers.add(List.of("厂区 / 片区", "厂区 / 片区"));
        headers.add(List.of("团队 / 汇总项", "团队 / 汇总项"));
        for (String group : List.of("在岗", "休假")) {
            for (String bucket : List.of("合计", "Chinese", "Nigerien", "International")) {
                headers.add(List.of(group, bucket));
            }
        }
        for (String label : List.of("合计", "在岗占比 %", "待命")) {
            headers.add(List.of(label, label));
        }
        List<List<Object>> rows = new ArrayList<>();
        Map<Long, List<Member>> teams = new LinkedHashMap<>();
        for (Plant plant : summary.getPlants()) {
            rows.add(summaryRow(plant.getPlantLabel(), "厂区合计", plant.getStats()));
        }
        rows.add(summaryRow(summary.getDeptName(), "现场总数", summary.getGrandStats()));
        for (Plant plant : summary.getPlants()) {
            for (Area area : plant.getAreas()) {
                String label = plant.getPlantLabel() + " / " + area.getArea();
                rows.add(summaryRow(label, "片区小计", area.getStats()));
                for (Team team : area.getTeams()) {
                    rows.add(summaryRow(label, team.getTeamName(), team.getStats()));
                    teams.computeIfAbsent(team.getTeamId(), key -> new ArrayList<>()).addAll(team.getMembers());
                }
            }
        }
        Set<String> names = new HashSet<>();
        try (var writer = FesodSheet.write(response.getOutputStream()).autoCloseStream(false)
                .registerWriteHandler(new ColumnWidthMatchStyleStrategy()).build()) {
            writer.write(rows, FesodSheet.writerSheet(0, sheetName("合并总表", names)).head(headers).build());
            int sheetIndex = 1;
            for (List<Member> members : teams.values()) {
                List<List<Object>> detail = new ArrayList<>();
                for (Member member : members) {
                    detail.add(Arrays.asList(member.getEmployeeNo(), member.getChineseName(), member.getEnglishName(),
                            label("system_user_sex", member.getSex()), label("personnel_nationality", member.getNationality()), member.getDeptPath(),
                            label("personnel_plant", member.getPlant()), member.getArea(), member.getPosition(),
                            label("personnel_duty_status", member.getDutyStatus()), member.getPhoneNo(), member.getWorkLocation(), member.getLivingCamp()));
                }
                writer.write(detail, FesodSheet.writerSheet(sheetIndex++, sheetName(members.getFirst().getTeamName(), names))
                        .head(TEAM_HEADERS.stream().map(List::of).toList()).build());
            }
        }
        response.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8(summary.getDeptName() + "人员情况.xlsx"));
        response.setContentType("application/vnd.ms-excel;charset=UTF-8");
    }

    private static List<Object> summaryRow(String area, String label, Stats stats) {
        return List.of(area, label, stats.getDTot(), stats.getDCn(), stats.getDNi(), stats.getDIn(),
                stats.getVTot(), stats.getVCn(), stats.getVNi(), stats.getVIn(), stats.getAll(), stats.getPct(), stats.getStandby());
    }

    private static String label(String dictType, Object value) {
        if (value == null) {
            return "";
        }
        if ("personnel_plant".equals(dictType) && "UNASSIGNED".equals(value)) {
            return "未分配厂区";
        }
        String label = DictFrameworkUtils.parseDictDataLabel(dictType, value.toString());
        if (label == null && "system_user_sex".equals(dictType) && "0".equals(value.toString())) {
            return "未知";
        }
        return label == null ? value.toString() : label;
    }

    private static Object text(Object value) {
        return value == null ? "" : value.toString();
    }

    static String sheetName(String raw, Set<String> used) {
        String base = raw.replaceAll("[\\[\\]:*?/\\\\\\p{Cntrl}]", "").replaceAll("^[\\s']+|[\\s']+$", "");
        if (base.isEmpty()) {
            base = "团队";
        }
        String name = truncate(base, 31).replaceAll("[\\s']+$", "");
        for (int index = 2; !used.add(name.toLowerCase(Locale.ROOT)); index++) {
            String suffix = " (" + index + ")";
            name = truncate(base, 31 - suffix.length()) + suffix;
        }
        return name;
    }

    private static String truncate(String value, int length) {
        if (value.length() <= length) {
            return value;
        }
        int end = Character.isHighSurrogate(value.charAt(length - 1)) ? length - 1 : length;
        return value.substring(0, end);
    }
}
