package cn.iocoder.yudao.module.personnel.controller.admin.transfer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.personnel.controller.admin.transfer.vo.*;
import cn.iocoder.yudao.module.personnel.service.transfer.PersonnelTransferService;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.mockito.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PersonnelTransferControllerTest extends BaseMockitoUnitTest {
    @InjectMocks private PersonnelTransferController controller;
    @Mock private PersonnelTransferService service;

    @Test
    void routesDispatchExactFrontendParametersAndReturnShapes() {
        var create = new PersonnelTransferCreateReqVO(); when(service.createBatchTransfer(create)).thenReturn("batch");
        assertEquals("batch", controller.createTransfer(create).getData());
        var page = new PersonnelTransferPageReqVO(); var result = new PageResult<PersonnelTransferRespVO>(List.of(), 0L);
        when(service.getTransferPage(page)).thenReturn(result); assertSame(result, controller.getTransferPage(page).getData());
        var accept = new PersonnelTransferActionReqVO(); assertTrue(controller.acceptTransfer(accept).getData());
        verify(service).acceptTransfer(accept);
        var reject = new PersonnelTransferRejectReqVO(); assertTrue(controller.rejectTransfer(reject).getData());
        verify(service).rejectTransfer(reject);
        assertTrue(controller.cancelTransfer(7L).getData()); verify(service).cancelTransfer(7L);
        assertTrue(controller.forceCancelTransfer(reject).getData()); verify(service).forceCancelTransfer(reject);
    }

    @Test
    void sixRoutesHaveNativePermissionAndCancelUsesQueryParameter() throws Exception {
        assertEquals("/personnel/transfer", PersonnelTransferController.class.getAnnotation(RequestMapping.class).value()[0]);
        var routes = new HashSet<String>();
        for (var method : PersonnelTransferController.class.getDeclaredMethods()) {
            if (method.isSynthetic()) {
                continue;
            }
            var auth = method.getAnnotation(PreAuthorize.class); assertNotNull(auth);
            for (var annotation : method.getAnnotations()) {
                String path = annotation instanceof GetMapping get ? get.value()[0]
                        : annotation instanceof PostMapping post ? post.value()[0]
                        : annotation instanceof PutMapping put ? put.value()[0] : null;
                if (path != null) {
                    routes.add(path);
                    String permission = "/page".equals(path) ? "query" : path.substring(1);
                    assertEquals("@ss.hasPermission('personnel:transfer:" + permission + "')", auth.value());
                }
            }
        }
        assertEquals(Set.of("/create", "/page", "/accept", "/reject", "/cancel", "/force-cancel"), routes);
        assertNotNull(PersonnelTransferController.class.getMethod("cancelTransfer", Long.class).getParameters()[0].getAnnotation(RequestParam.class));
    }

    @Test
    void boundaryValidationRejectsEmptyIdsInvalidTabOversizedPagesAndMissingReason() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var create = new PersonnelTransferCreateReqVO(); assertFalse(validator.validate(create).isEmpty());
            create.setEmployeeIds(List.of(1L)); create.setTargetArea("Niamey"); create.setTargetWorkLocation("Office"); create.setReason("Rotation");
            assertTrue(validator.validate(create).isEmpty());
            create.setEmployeeIds(List.of(-1L)); assertFalse(validator.validate(create).isEmpty());
            var action = new PersonnelTransferActionReqVO(); action.setIds(List.of()); assertFalse(validator.validate(action).isEmpty());
            var reject = new PersonnelTransferRejectReqVO(); reject.setId(1L); reject.setRejectReason(" "); assertFalse(validator.validate(reject).isEmpty());
            var page = new PersonnelTransferPageReqVO(); assertTrue(validator.validate(page).isEmpty());
            page.setTab("ALL"); assertFalse(validator.validate(page).isEmpty());
            page.setTab("TIMELINE"); page.setPageSize(101); assertFalse(validator.validate(page).isEmpty());
            page.setPageSize(-1); assertFalse(validator.validate(page).isEmpty());
        }
    }

    @Test
    void responseUsesContractNamesAndAuditBusinessNumbersAreNumericExpressions() throws Exception {
        var response = new PersonnelTransferRespVO(); response.setInitiatorUserId(7L); response.setSourceArea("Goumeri");
        response.setTargetArea("Niamey"); response.setIsOverdue48h(true);
        var json = JsonUtils.toJsonString(response);
        assertTrue(json.contains("\"isOverdue48h\":true")); assertTrue(json.contains("\"initiatorUserId\":7"));
        assertTrue(json.contains("\"sourceArea\":\"Goumeri\"")); assertTrue(json.contains("\"targetArea\":\"Niamey\""));
        var auditCount = 0;
        for (var method : cn.iocoder.yudao.module.personnel.service.transfer.PersonnelTransferServiceImpl.class.getDeclaredMethods()) {
            var audit = method.getAnnotation(LogRecord.class);
            if (audit != null) {
                auditCount++; assertTrue(Set.of("0", "{{#id}}", "{{#req.id}}",
                        "{{#req.ids.size() > 1 ? '0' : #req.ids[0]}}").contains(audit.bizNo()));
            }
        }
        assertEquals(5, auditCount);
        // R1 finding N：批量接收（多 id）记 bizNo="0"，单条仍记 transferId
        var acceptAudit = cn.iocoder.yudao.module.personnel.service.transfer.PersonnelTransferServiceImpl.class
                .getMethod("acceptTransfer", PersonnelTransferActionReqVO.class).getAnnotation(LogRecord.class);
        assertEquals("{{#req.ids.size() > 1 ? '0' : #req.ids[0]}}", acceptAudit.bizNo());
    }
}
