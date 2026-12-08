package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageRespVO;
import cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.*;
import java.util.stream.IntStream;

public final class PersonnelEmployeeExportUtils {
    private PersonnelEmployeeExportUtils() { }

    public static void writeRoster(HttpServletResponse response, List<PersonnelEmployeePageRespVO> employees) throws IOException {
        var headers = IntStream.range(0, 25).mapToObj(i -> List.of(
                RosterGeneralExcelAdapter.CHINESE_HEADERS.get(i), RosterGeneralExcelAdapter.ENGLISH_HEADERS.get(i))).toList();
        List<List<Object>> rows = new ArrayList<>();
        for (var employee : employees) {
            rows.add(Arrays.asList(employee.getDepartmentName(), employee.getSectionName(), employee.getEmployeeNo(),
                    employee.getChineseName(), employee.getEnglishName(), employee.getSex(), text(employee.getBirthDate()),
                    employee.getAge(), employee.getBloodType(), employee.getNationality(), employee.getPassportNo(),
                    text(employee.getPassportEndDate()), employee.getPhoneNo(), employee.getEmail(), employee.getArea(),
                    employee.getWorkLocation(), employee.getCompany(), employee.getPersonnelType(), employee.getContractNo(),
                    employee.getPosition(), employee.getSiteManager(), employee.getDutyStatus(), text(employee.getShiftArrivalDate()),
                    text(employee.getVacationDate()), employee.getRemarks()));
        }
        ExcelUtils.write(response, "人员花名册.xlsx", "人员花名册", headers, rows);
    }

    public static void writeTemplate(HttpServletResponse response) throws IOException {
        writeRoster(response, List.of());
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString();
    }
}
