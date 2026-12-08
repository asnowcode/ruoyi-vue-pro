package cn.iocoder.yudao.module.personnel.service.employee;

import cn.iocoder.yudao.module.personnel.PersonnelV2TestSupport;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageReqVO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.ByteArrayInputStream;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;

class PersonnelEmployeeExportTest extends PersonnelV2TestSupport {
    @Test
    void exportUsesAllMatchingRowsRegardlessOfPageSizeAndPageNumber() throws Exception {
        for (int i = 1; i <= 105; i++) { insert("E" + i); }
        var request = new PersonnelEmployeePageReqVO(); request.setPageSize(1); request.setPageNo(99);
        var response = new MockHttpServletResponse(); service.exportRoster(request, response);
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals(106, workbook.getSheetAt(0).getLastRowNum());
        }
        scope(true, Set.of(), Set.of(), true);
        assertServiceException(() -> service.exportRoster(request, new MockHttpServletResponse()), EMPLOYEE_SUPERVISOR_EXPORT_DENIED);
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

}
