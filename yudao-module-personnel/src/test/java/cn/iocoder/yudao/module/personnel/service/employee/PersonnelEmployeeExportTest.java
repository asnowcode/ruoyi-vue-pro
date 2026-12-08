package cn.iocoder.yudao.module.personnel.service.employee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageReqVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.service.excel.PersonnelEmployeeExportUtils;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import com.mzt.logapi.starter.annotation.LogRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.personnel.enums.LogRecordConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PersonnelEmployeeExportTest extends BaseMockitoUnitTest {

    @InjectMocks private PersonnelEmployeeServiceImpl service;
    @Mock private PersonnelEmployeeMapper employeeMapper;
    @Mock private PersonnelAccessGuard accessGuard;
    @Mock private DeptApi deptApi;
    @Mock private cn.iocoder.yudao.module.infra.api.config.ConfigApi configApi;

    @ParameterizedTest
    @CsvSource({"false,10001,1", "true,10001,1", "false,10000,10001", "true,10000,10001"})
    void rosterCapRejectsOverflowBeforeOutput(boolean sensitive, long total, int loaded) throws Exception {
        when(employeeMapper.selectEmployeePage(any(), isNull())).thenReturn(
                new PageResult<>(Collections.nCopies(loaded, new PersonnelEmployeeDO()), total));
        var response = new MockHttpServletResponse();

        var error = assertThrows(ServiceException.class, () -> {
            if (sensitive) service.exportSensitiveEmployees(new PersonnelEmployeePageReqVO(), response);
            else service.exportEmployees(new PersonnelEmployeePageReqVO(), response);
        });

        assertEquals(EMPLOYEE_EXPORT_LIMIT_EXCEEDED.getCode(), error.getCode());
        assertEquals(0, response.getContentAsByteArray().length);
        assertNull(response.getHeader("Content-Disposition"));
        verify(employeeMapper).selectEmployeePage(argThat(req -> req.getPageNo() == 1 && req.getPageSize() == 10_001), isNull());
    }

    @ParameterizedTest
    @CsvSource({"false,0", "true,0", "false,10000", "true,10000"})
    void rosterCapAllowsEmptyAndExactLimit(boolean sensitive, int count) throws Exception {
        when(employeeMapper.selectEmployeePage(any(), isNull())).thenReturn(new PageResult<>(
                Collections.nCopies(count, new PersonnelEmployeeDO().setDeptId(12L)), (long) count));
        if (count > 0) {
            when(deptApi.getParentDeptList(12L)).thenReturn(List.of());
            when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Synthetic"));
        }
        var response = new MockHttpServletResponse();
        try (var writer = mockStatic(PersonnelEmployeeExportUtils.class)) {
            if (sensitive) service.exportSensitiveEmployees(new PersonnelEmployeePageReqVO(), response);
            else service.exportEmployees(new PersonnelEmployeePageReqVO(), response);
            writer.verify(() -> PersonnelEmployeeExportUtils.writeRoster(eq(response), argThat(rows -> rows.size() == count), anyMap(), eq(sensitive)));
        }
    }

    @Test
    void summaryCapStopsAt10001RowsBeforeOutput() {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Synthetic"));
        when(deptApi.getChildDeptList(12L)).thenReturn(List.of());
        when(deptApi.getParentDeptList(12L)).thenReturn(List.of());
        when(employeeMapper.selectActiveByDepartments(Set.of(12L), 10_001))
                .thenReturn(Collections.nCopies(10_001, new PersonnelEmployeeDO()));
        var response = new MockHttpServletResponse();

        var error = assertThrows(ServiceException.class, () -> service.exportDeptSummary(12L, response));

        assertEquals(EMPLOYEE_EXPORT_LIMIT_EXCEEDED.getCode(), error.getCode());
        assertEquals(0, response.getContentAsByteArray().length);
        verify(employeeMapper).selectActiveByDepartments(Set.of(12L), 10_001);
        verify(accessGuard).assertDepartmentScope(12L);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0, 10000})
    void summaryCapAllowsEmptyAndExactLimit(int count) throws Exception {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Synthetic"));
        when(deptApi.getChildDeptList(12L)).thenReturn(List.of());
        when(deptApi.getParentDeptList(12L)).thenReturn(List.of());
        when(employeeMapper.selectActiveByDepartments(Set.of(12L), 10_001)).thenReturn(Collections.nCopies(count,
                new PersonnelEmployeeDO().setDeptId(12L).setDutyStatus("ON_DUTY_DAY").setPlant("PLANT_1")));
        var response = new MockHttpServletResponse();
        try (var writer = mockStatic(PersonnelEmployeeExportUtils.class);
             var dictionaries = mockStatic(cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils.class)) {
            dictionaries.when(() -> cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils
                    .parseDictDataLabel("personnel_plant", "PLANT_1")).thenReturn("一厂");
            service.exportDeptSummary(12L, response);
            writer.verify(() -> PersonnelEmployeeExportUtils.writeDeptSummary(eq(response),
                    argThat(summary -> summary.getRecords().size() == count && summary.getGrandStats().getDTot() == count)));
        }
    }

    @ParameterizedTest
    @CsvSource({"roster", "summary"})
    void defaultAndSummaryExportPermissionsAreEnforcedInService(String endpoint) {
        String permission = "summary".equals(endpoint) ? "personnel:employee:export-dept-summary" : "personnel:employee:export";
        doThrow(new ServiceException(EMPLOYEE_WRITE_ACCESS_DENIED)).when(accessGuard).assertPermission(permission);
        var response = new MockHttpServletResponse();
        var error = assertThrows(ServiceException.class, () -> {
            if ("summary".equals(endpoint)) service.exportDeptSummary(12L, response);
            else service.exportEmployees(new PersonnelEmployeePageReqVO(), response);
        });
        assertEquals(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), error.getCode());
        verifyNoInteractions(employeeMapper);
        assertEquals(0, response.getContentAsByteArray().length);
    }

    @Test
    void exportAuditUsesNumericBizNosAndDedicatedSubtypes() throws Exception {
        var roster = PersonnelEmployeeServiceImpl.class.getMethod("exportEmployees", PersonnelEmployeePageReqVO.class,
                jakarta.servlet.http.HttpServletResponse.class).getAnnotation(LogRecord.class);
        var sensitive = PersonnelEmployeeServiceImpl.class.getMethod("exportSensitiveEmployees", PersonnelEmployeePageReqVO.class,
                jakarta.servlet.http.HttpServletResponse.class).getAnnotation(LogRecord.class);
        var summary = PersonnelEmployeeServiceImpl.class.getMethod("exportDeptSummary", Long.class,
                jakarta.servlet.http.HttpServletResponse.class).getAnnotation(LogRecord.class);
        assertEquals(0L, Long.parseLong(roster.bizNo()));
        assertEquals(0L, Long.parseLong(sensitive.bizNo()));
        assertEquals("{{#deptId}}", summary.bizNo());
        assertEquals(PERSONNEL_EMPLOYEE_EXPORT_SUB_TYPE, roster.subType());
        assertEquals(PERSONNEL_EMPLOYEE_EXPORT_SENSITIVE_SUB_TYPE, sensitive.subType());
        assertEquals(PERSONNEL_EMPLOYEE_EXPORT_DEPT_SUMMARY_SUB_TYPE, summary.subType());
        assertEquals(PERSONNEL_EMPLOYEE_TYPE, summary.type());
    }
}
