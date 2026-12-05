package cn.iocoder.yudao.module.personnel.controller.admin.employee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageReqVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.service.employee.PersonnelEmployeeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PersonnelEmployeeControllerTest extends BaseMockitoUnitTest {

    @InjectMocks private PersonnelEmployeeController controller;
    @Mock private PersonnelEmployeeService service;

    @ParameterizedTest
    @CsvSource({"previewImport, false, false, false", "previewImport, true, false, false",
            "previewImport, false, true, false", "previewImport, true, true, true",
            "commitImport, false, false, false", "commitImport, true, false, false",
            "commitImport, false, true, false", "commitImport, true, true, true"})
    void importEndpointsRequireImportAndSensitiveQueryPermissions(String methodName, boolean canImport,
                                                                  boolean canQuerySensitive, boolean allowed) {
        var method = Arrays.stream(PersonnelEmployeeController.class.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(methodName)).findFirst().orElseThrow();
        var security = mock(SecurityFrameworkService.class);
        when(security.hasPermission(anyString())).thenAnswer(invocation -> switch ((String) invocation.getArgument(0)) {
            case "personnel:employee:import" -> canImport;
            case "personnel:employee:query-sensitive" -> canQuerySensitive;
            default -> false;
        });
        var context = new StandardEvaluationContext();
        context.setBeanResolver((evaluationContext, beanName) -> security);
        var expression = new SpelExpressionParser().parseExpression(method.getAnnotation(PreAuthorize.class).value());
        assertEquals(allowed, expression.getValue(context, Boolean.class));
    }

    @ParameterizedTest
    @CsvSource({"exportSensitiveEmployees,false,false,false", "exportSensitiveEmployees,true,false,false",
            "exportSensitiveEmployees,false,true,false", "exportSensitiveEmployees,true,true,true",
            "exportEmployees,false,false,false", "exportEmployees,true,false,true",
            "exportDeptSummary,false,false,false", "exportDeptSummary,true,false,true"})
    void exportPermissionExpressionsRequireTheirOwnPermissions(String name, boolean export, boolean querySensitive, boolean allowed) {
        var method = Arrays.stream(PersonnelEmployeeController.class.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(name)).findFirst().orElseThrow();
        var security = mock(SecurityFrameworkService.class);
        when(security.hasPermission(anyString())).thenAnswer(call ->
                "personnel:employee:query-sensitive".equals(call.getArgument(0)) ? querySensitive : export);
        var context = new StandardEvaluationContext();
        context.setBeanResolver((evaluationContext, beanName) -> security);
        assertEquals(allowed, new SpelExpressionParser().parseExpression(method.getAnnotation(PreAuthorize.class).value())
                .getValue(context, Boolean.class));
    }

    @Test
    void exportEndpointsDelegateTheirExactRequests() throws Exception {
        var request = new PersonnelEmployeePageReqVO();
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        controller.exportEmployees(request, response);
        controller.exportSensitiveEmployees(request, response);
        controller.exportDeptSummary(12L, response);
        verify(service).exportEmployees(request, response);
        verify(service).exportSensitiveEmployees(request, response);
        verify(service).exportDeptSummary(12L, response);
    }

    @Test
    void summaryUsesQueryPermissionAndReturnsServiceShape() throws Exception {
        var summary = new cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelDeptSummaryRespVO();
        when(service.getDeptSummary(12L)).thenReturn(summary);
        assertEquals(summary, controller.getDeptSummary(12L).getData());
        assertEquals("@ss.hasPermission('personnel:employee:query')",
                PersonnelEmployeeController.class.getMethod("getDeptSummary", Long.class)
                        .getAnnotation(PreAuthorize.class).value());
    }

    @Test
    void pageResolvesEachDistinctDepartmentOncePerRequest() {
        PersonnelEmployeePageReqVO req = new PersonnelEmployeePageReqVO();
        when(service.getEmployeePage(req)).thenReturn(new PageResult<>(List.of(
                new PersonnelEmployeeDO().setId(1L).setDeptId(12L),
                new PersonnelEmployeeDO().setId(2L).setDeptId(12L),
                new PersonnelEmployeeDO().setId(3L).setDeptId(13L)), 3L));
        when(service.getDeptPath(12L)).thenReturn("Company / Team");
        when(service.getDeptPath(13L)).thenReturn("Company / Other");

        var response = controller.getEmployeePage(req).getData();

        assertEquals(List.of("Company / Team", "Company / Team", "Company / Other"),
                response.getList().stream().map(employee -> employee.getDeptPath()).toList());
        verify(service).getDeptPath(12L);
        verify(service).getDeptPath(13L);

        when(service.getDeptPath(12L)).thenReturn("Renamed / Team");
        assertEquals("Renamed / Team", controller.getEmployeePage(req).getData().getList().getFirst().getDeptPath());
        verify(service, times(2)).getDeptPath(12L);
    }
}
