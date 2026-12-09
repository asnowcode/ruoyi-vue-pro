package cn.iocoder.yudao.module.personnel.controller.admin.employee;

import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.service.employee.PersonnelEmployeeService;
import cn.iocoder.yudao.module.personnel.service.excel.PersonnelImportService;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.idempotent.core.annotation.Idempotent;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.mockito.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PersonnelEmployeeControllerTest extends BaseMockitoUnitTest {
    @InjectMocks private PersonnelEmployeeController controller;
    @Mock private PersonnelEmployeeService employeeService;
    @Mock private PersonnelImportService importService;
    @Mock private cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver scopeResolver;

    @Test
    void summaryAndImportUseTheV2ShapeAndExactParameters() throws Exception {
        var summary = new PersonnelSummaryRespVO(); summary.setTotalActiveCount(15);
        when(employeeService.getSummary(50102L, "PLANT_1", "Goumeri")).thenReturn(summary);
        assertSame(summary, controller.getSummary(50102L, "PLANT_1", "Goumeri").getData());
        assertEquals(Set.of("onDutyCount", "onDutyChineseCount", "onDutyNigerienCount", "onDutyInternationalCount",
                        "onLeaveCount", "onLeaveChineseCount", "onLeaveNigerienCount", "onLeaveInternationalCount",
                        "onHoldCount", "totalActiveCount", "pendingTransferCount", "overdueTransferCount",
                        "plants", "areas", "sections"),
                Arrays.stream(PersonnelSummaryRespVO.class.getDeclaredFields()).filter(f -> !f.isSynthetic())
                        .map(java.lang.reflect.Field::getName).collect(java.util.stream.Collectors.toSet()));
        var file = new MockMultipartFile("file", new byte[]{1}); var preview = new PersonnelImportPreviewRespVO();
        when(importService.previewImport(file)).thenReturn(preview);
        assertSame(preview, controller.previewImport(file).getData());
        controller.commitImport(file, "a".repeat(64));
        verify(importService).commitImport(file, "a".repeat(64));
    }

    @Test
    void controllerHasOnlyV2EndpointsWithNativePermissionProtectionAndLimits() throws Exception {
        var methods = PersonnelEmployeeController.class.getDeclaredMethods();
        var paths = new HashSet<String>();
        for (var method : methods) {
            if (method.isSynthetic()) {
                continue;
            }
            assertNotNull(method.getAnnotation(PreAuthorize.class));
            for (var annotation : method.getAnnotations()) {
                if (annotation instanceof org.springframework.web.bind.annotation.GetMapping get) { paths.addAll(List.of(get.value())); }
                if (annotation instanceof org.springframework.web.bind.annotation.PutMapping put) { paths.addAll(List.of(put.value())); }
                if (annotation instanceof org.springframework.web.bind.annotation.PostMapping post) { paths.addAll(List.of(post.value())); }
                if (annotation instanceof org.springframework.web.bind.annotation.DeleteMapping delete) { paths.addAll(List.of(delete.value())); }
            }
        }
        assertEquals(Set.of("/page", "/get", "/summary", "/create", "/update", "/demobilize", "/reactivate", "/delete",
                "/import/preview", "/import/commit", "/import/template", "/export"), paths);
        assertNotNull(PersonnelEmployeeController.class.getMethod("getEmployeePage", PersonnelEmployeePageReqVO.class).getAnnotation(RateLimiter.class));
        assertNotNull(PersonnelEmployeeController.class.getMethod("commitImport", org.springframework.web.multipart.MultipartFile.class, String.class).getAnnotation(Idempotent.class));
        assertEquals("@ss.hasPermission('personnel:employee:update')", PersonnelEmployeeController.class
                .getMethod("updateEmployee", PersonnelEmployeeUpdateReqVO.class).getAnnotation(PreAuthorize.class).value());
    }

    @Test
    void pageReadAuditIsConditionalSoOnlySupervisorPagingIsLogged() throws Exception {
        // R1 finding M：花名册翻页审计只针对 personnel_field_supervisor，其余角色高频读不写 operate log
        var audit = PersonnelEmployeeController.class
                .getMethod("getEmployeePage", PersonnelEmployeePageReqVO.class).getAnnotation(com.mzt.logapi.starter.annotation.LogRecord.class);
        assertFalse(audit.condition().isEmpty());
        assertEquals("{{#supervisorAudit ?: false}}", audit.condition());
        var req = new PersonnelEmployeePageReqVO();
        com.mzt.logapi.context.LogRecordContext.clear();
        try {
            // 生产环境由 @LogRecord 切面压栈；直调控制器需自建同名 span
            com.mzt.logapi.context.LogRecordContext.putEmptySpan();
            when(scopeResolver.resolve()).thenReturn(new cn.iocoder.yudao.module.personnel.service.security.PersonnelScope(
                    java.util.List.of(), java.util.List.of(), false, false, false));
            controller.getEmployeePage(req);
            assertNull(com.mzt.logapi.context.LogRecordContext.getVariable("supervisorAudit"));
            when(scopeResolver.resolve()).thenReturn(new cn.iocoder.yudao.module.personnel.service.security.PersonnelScope(
                    java.util.List.of(), java.util.List.of(), false, true, false));
            controller.getEmployeePage(req);
            assertEquals(Boolean.TRUE, com.mzt.logapi.context.LogRecordContext.getVariable("supervisorAudit"));
        } finally {
            com.mzt.logapi.context.LogRecordContext.clear();
        }
    }

    @Test
    void pageCannotBypassHundredRowLimit() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator(); var req = new PersonnelEmployeePageReqVO();
            req.setPageSize(101); assertFalse(validator.validate(req).isEmpty());
            req.setPageSize(-1); assertFalse(validator.validate(req).isEmpty());
            req.setPageSize(100); assertTrue(validator.validate(req).isEmpty());
            req.setMinAge(55); req.setMaxAge(50); assertFalse(validator.validate(req).isEmpty());
        }
    }
    @Test
    void clockResponseUsesIsoStringsWithThePlatformJsonSerializer() {
        var clock = new cn.iocoder.yudao.module.personnel.util.PersonnelClock(java.time.Clock.fixed(
                java.time.Instant.parse("2026-12-07T23:30:00Z"), java.time.ZoneOffset.UTC));
        var clockController = new cn.iocoder.yudao.module.personnel.controller.admin.clock.PersonnelClockController();
        org.springframework.test.util.ReflectionTestUtils.setField(clockController, "clock", clock);
        var response = clockController.now().getData();
        assertEquals("2026-12-08", response.watDate());
        assertEquals("2026-12-08T00:30", response.watDateTime());
        assertEquals("Africa/Niamey", response.timezone());
        var json = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(response);
        assertTrue(json.contains("\"watDateTime\":\"2026-12-08T00:30\""));
    }

}
