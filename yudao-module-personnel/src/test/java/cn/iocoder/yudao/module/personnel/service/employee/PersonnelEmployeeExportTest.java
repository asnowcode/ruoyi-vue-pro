package cn.iocoder.yudao.module.personnel.service.employee;

import cn.iocoder.yudao.module.personnel.PersonnelV2TestSupport;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageReqVO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.ByteArrayInputStream;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;

class PersonnelEmployeeExportTest extends PersonnelV2TestSupport {    @Test
    void exportUsesAllMatchingRowsRegardlessOfPageSizeAndPageNumber() throws Exception {
        for (int i = 1; i <= 105; i++) { insert("E" + i); }
        var request = new PersonnelEmployeePageReqVO(); request.setPageSize(1); request.setPageNo(99);
        var response = new MockHttpServletResponse(); service.exportRoster(request, response);
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            var sheet = workbook.getSheetAt(0);
            assertEquals(106, sheet.getLastRowNum());
            assertEquals(25, sheet.getRow(0).getLastCellNum());
            assertEquals("*所属部门", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("*Department", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("PE1", sheet.getRow(2).getCell(10).getStringCellValue());
            assertEquals("1974-12-08", sheet.getRow(2).getCell(6).getStringCellValue());
            assertEquals("+22712345678", sheet.getRow(2).getCell(12).getStringCellValue());
        }
        scope(true, Set.of(), Set.of(), true);
        assertServiceException(() -> service.exportRoster(request, new MockHttpServletResponse()), EMPLOYEE_SUPERVISOR_EXPORT_DENIED);
    }

    @Test
    void templateContainsOnlyTwoBilingualHeaderRows() throws Exception {
        var response = new MockHttpServletResponse();
        cn.iocoder.yudao.module.personnel.service.excel.PersonnelEmployeeExportUtils.writeTemplate(response);
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            var sheet = workbook.getSheetAt(0);
            assertEquals(1, sheet.getLastRowNum());
            assertEquals(25, sheet.getRow(0).getLastCellNum());
            assertEquals(25, sheet.getRow(1).getLastCellNum());
            assertEquals("*所属部门", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("*Department", sheet.getRow(1).getCell(0).getStringCellValue());
        }
    }
    @Test
    void exportRejectsMoreThanTenThousandRowsBeforeWritingResponse() {
        jdbc.update("INSERT INTO personnel_employee (id, dept_id, employee_no, english_name, sex, birth_date, nationality, passport_no, "
                + "phone_no, email, area, work_location, company, personnel_type, position, duty_status, tenant_id) "
                + "SELECT X, 50103, CONCAT('E', X), 'Test', 1, DATE '1990-01-01', 'Nigerien', CONCAT('P', X), "
                + "'+22712345678', 'test@example.com', 'Goumeri', 'CPF', 'CPTDC', 'OWN_DIRECT', 'Engineer', 'ON_DUTY_DAY', 1 "
                + "FROM SYSTEM_RANGE(1, 10001)");
        var response = new MockHttpServletResponse();
        assertServiceException(() -> service.exportRoster(new PersonnelEmployeePageReqVO(), response), EMPLOYEE_EXPORT_LIMIT_EXCEEDED);
        assertEquals(0, response.getContentAsByteArray().length);
    }

    @Test
    void exportWritesTemplateLabelsInsteadOfRawCodesAndStillReimports() throws Exception {
        insert("E1");
        var response = new MockHttpServletResponse();
        service.exportRoster(new PersonnelEmployeePageReqVO(), response);
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            var row = workbook.getSheetAt(0).getRow(2);
            assertEquals("男", row.getCell(5).getStringCellValue());
            assertEquals("自有/直编", row.getCell(17).getStringCellValue());
            assertEquals("在岗（白班）", row.getCell(21).getStringCellValue());
        }
        var file = new MockMultipartFile("file", "roster.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", response.getContentAsByteArray());
        var preview = importService.previewImport(file);
        assertTrue(preview.isValid(), preview.getErrors().toString());
        assertEquals(1, preview.getUpdateCount());
    }

    @Test
    void downloadHeadersAreSetBeforeTheBodyIsWritten() throws Exception {
        // A real servlet container silently drops headers set after the first body byte commits the response.
        var response = new MockHttpServletResponse() {
            private boolean bodyWritten;

            @Override
            public jakarta.servlet.ServletOutputStream getOutputStream() {
                return new jakarta.servlet.ServletOutputStream() {
                    @Override
                    public void write(int b) {
                        bodyWritten = true;
                    }

                    @Override
                    public boolean isReady() {
                        return true;
                    }

                    @Override
                    public void setWriteListener(jakarta.servlet.WriteListener writeListener) {
                    }
                };
            }

            @Override
            public void addHeader(String name, String value) {
                assertFalse(bodyWritten, name + " must be set before the body is written");
                super.addHeader(name, value);
            }

            @Override
            public void setContentType(String type) {
                assertFalse(bodyWritten, "Content-Type must be set before the body is written");
                super.setContentType(type);
            }
        };
        cn.iocoder.yudao.module.personnel.service.excel.PersonnelEmployeeExportUtils.writeTemplate(response);
        // the filename is UTF-8 percent-encoded by the house helper
        assertTrue(response.getHeader("Content-Disposition").startsWith("attachment;filename="));
        assertTrue(response.getHeader("Content-Disposition").endsWith(".xlsx"));
        assertEquals("application/vnd.ms-excel;charset=UTF-8", response.getContentType());
    }

}
