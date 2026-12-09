package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageRespVO;
import cn.iocoder.yudao.module.personnel.enums.PersonnelDutyStatusEnum;
import cn.iocoder.yudao.module.personnel.enums.PersonnelTypeEnum;
import cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.*;
import java.util.stream.IntStream;

public final class PersonnelEmployeeExportUtils {
    private PersonnelEmployeeExportUtils() { }

    public static void writeRoster(HttpServletResponse response, List<PersonnelEmployeePageRespVO> employees) throws IOException {
        var headers = IntStream.range(0, RosterGeneralExcelAdapter.CHINESE_HEADERS.size()).mapToObj(i -> List.of(
                RosterGeneralExcelAdapter.CHINESE_HEADERS.get(i), RosterGeneralExcelAdapter.ENGLISH_HEADERS.get(i))).toList();
        List<List<Object>> rows = new ArrayList<>();
        for (var employee : employees) {
            rows.add(Arrays.asList(employee.getDepartmentName(), employee.getSectionName(), employee.getEmployeeNo(),
                    employee.getChineseName(), employee.getEnglishName(), sexLabel(employee.getSex()), text(employee.getBirthDate()),
                    employee.getAge(), employee.getBloodType(), employee.getNationality(), employee.getPassportNo(),
                    text(employee.getPassportEndDate()), employee.getPhoneNo(), employee.getEmail(), employee.getArea(),
                    employee.getWorkLocation(), employee.getCompany(), typeLabel(employee.getPersonnelType()), employee.getContractNo(),
                    employee.getPosition(), employee.getSiteManager(), employee.getCertificates(), dutyLabel(employee.getDutyStatus()), text(employee.getShiftArrivalDate()),
                    text(employee.getVacationDate()), employee.getRemarks()));
        }
        ExcelUtils.write(response, "人员花名册.xlsx", "人员花名册", headers, rows);
    }

    public static void writeTemplate(HttpServletResponse response) throws IOException {
        var headers = IntStream.range(0, RosterGeneralExcelAdapter.IMPORT_CHINESE_HEADERS.size()).mapToObj(i -> List.of(
                RosterGeneralExcelAdapter.IMPORT_CHINESE_HEADERS.get(i),
                RosterGeneralExcelAdapter.IMPORT_ENGLISH_HEADERS.get(i))).toList();
        ExcelUtils.write(response, "人员花名册-导入模板.xlsx", "人员花名册", headers, List.of());
    }

    // 导出使用模板标签（与 dict 种子一致），而非内部代码；导入侧均接受这些标签。
    private static String sexLabel(Integer sex) {
        return sex == null ? "" : sex == 1 ? "男" : "女";
    }

    private static String typeLabel(String type) {
        if (type == null) {
            return "";
        }
        for (PersonnelTypeEnum value : PersonnelTypeEnum.values()) {
            if (value.getType().equals(type)) {
                return value.getName();
            }
        }
        return type;
    }

    private static String dutyLabel(String status) {
        if (status == null) {
            return "";
        }
        for (PersonnelDutyStatusEnum value : PersonnelDutyStatusEnum.values()) {
            if (value.getStatus().equals(status)) {
                return value.getName();
            }
        }
        return status;
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString();
    }
}
