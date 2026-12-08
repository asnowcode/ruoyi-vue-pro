package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageRespVO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.ByteArrayInputStream;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PersonnelEmployeeExportUtilsTest {
    @Test
    void rosterHasTwentyFiveBilingualColumnsAndPlainPassport() throws Exception {
        var employee = new PersonnelEmployeePageRespVO(); employee.setDepartmentName("生产部"); employee.setSectionName("运行路");
        employee.setEmployeeNo("E1"); employee.setPassportNo("PA1234567"); employee.setAge(52);
        employee.setBirthDate(java.time.LocalDate.of(1974, 12, 8)); employee.setPhoneNo("+22712345678");
        var response = new MockHttpServletResponse(); PersonnelEmployeeExportUtils.writeRoster(response, List.of(employee));
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            var sheet = workbook.getSheetAt(0); assertEquals(25, sheet.getRow(0).getLastCellNum());
            assertEquals("*所属部门", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("*Department", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("PA1234567", sheet.getRow(2).getCell(10).getStringCellValue());
            assertEquals("1974-12-08", sheet.getRow(2).getCell(6).getStringCellValue());
            assertEquals("+22712345678", sheet.getRow(2).getCell(12).getStringCellValue());
        }
    }

    @Test
    void templateContainsOnlyTwoHeaderRows() throws Exception {
        var response = new MockHttpServletResponse(); PersonnelEmployeeExportUtils.writeTemplate(response);
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals(1, workbook.getSheetAt(0).getLastRowNum());
            assertEquals(25, workbook.getSheetAt(0).getRow(1).getLastCellNum());
        }
    }
}
