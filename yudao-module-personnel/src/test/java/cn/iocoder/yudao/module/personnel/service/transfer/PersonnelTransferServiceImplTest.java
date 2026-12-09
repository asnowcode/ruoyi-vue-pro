package cn.iocoder.yudao.module.personnel.service.transfer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.personnel.PersonnelV2TestSupport;
import cn.iocoder.yudao.module.personnel.controller.admin.transfer.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.transfer.PersonnelTransferDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.transfer.PersonnelTransferMapper;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScope;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import java.util.*;
import java.util.concurrent.*;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Import({PersonnelTransferServiceImpl.class, PersonnelTransferServiceImplTest.Transactions.class})
class PersonnelTransferServiceImplTest extends PersonnelV2TestSupport {
    @Resource private PersonnelTransferService transfers;
    @MockitoBean private NotifyMessageSendApi notifyApi;
    @MockitoSpyBean private PersonnelTransferMapper mapperSpy;

    @TestConfiguration
    @EnableTransactionManagement
    static class Transactions { }

    private PersonnelTransferCreateReqVO create(Long... ids) {
        var req = new PersonnelTransferCreateReqVO();
        req.setEmployeeIds(List.of(ids)); req.setTargetArea("Koulele");
        req.setTargetWorkLocation("Koulele-CPF"); req.setReason("运行支援");
        return req;
    }

    private PersonnelTransferActionReqVO accept(Long... ids) {
        var req = new PersonnelTransferActionReqVO(); req.setIds(List.of(ids)); return req;
    }

    private PersonnelTransferRejectReqVO reject(Long id) {
        var req = new PersonnelTransferRejectReqVO(); req.setId(id); req.setRejectReason("未到达"); return req;
    }

    private PersonnelTransferPageReqVO page(String tab) {
        var req = new PersonnelTransferPageReqVO(); req.setTab(tab); return req;
    }

    @Test
    void createBatchRetainsSourceAndAcceptUpdatesOnlySpatialFieldsAndNotifiesDistinctRecipients() {
        var first = insert("E1"); var second = insert("E2");
        first.setDutyStatus("ON_LEAVE"); employeeMapper.updateById(first);
        var batch = transfers.createBatchTransfer(create(second.getId(), first.getId()));
        var rows = transferMapper.selectList();
        assertEquals(2, rows.size());
        assertTrue(rows.stream().allMatch(row -> batch.equals(row.getBatchNo()) && "PENDING".equals(row.getStatus())));
        assertEquals("Goumeri", employeeMapper.selectById(first.getId()).getArea());
        assertServiceException(() -> transfers.createBatchTransfer(create(first.getId())), TRANSFER_ACTIVE_DUPLICATE);
        when(adminUserApi.getActiveUserIdsByRoleCode("personnel_area_chief_goumeri")).thenReturn(Set.of(8L, 7L));
        when(adminUserApi.getActiveUserIdsByRoleCode("personnel_area_chief_koulele")).thenReturn(Set.of(8L, 9L));
        scope(false, Set.of(102L), Set.of("PLANT_2"), false);
        transfers.acceptTransfer(accept(rows.get(1).getId(), rows.get(0).getId()));
        var saved = employeeMapper.selectById(first.getId());
        assertEquals("Koulele", saved.getArea()); assertEquals("PLANT_2", saved.getPlant());
        assertEquals("Koulele-CPF", saved.getWorkLocation()); assertEquals("ON_LEAVE", saved.getDutyStatus());
        assertEquals(first.getPhoneNo(), saved.getPhoneNo());
        assertTrue(transferMapper.selectList().stream().allMatch(row -> "ACCEPTED".equals(row.getStatus())
                && row.getReceiverUserId() == 7L && clock.now().equals(row.getHandledAt())));
        var messages = ArgumentCaptor.forClass(NotifySendSingleToUserReqDTO.class);
        verify(notifyApi, times(6)).sendSingleMessageToAdmin(messages.capture());
        assertEquals(Set.of(7L, 8L, 9L), messages.getAllValues().stream().map(NotifySendSingleToUserReqDTO::getUserId).collect(java.util.stream.Collectors.toSet()));
        assertTrue(messages.getAllValues().stream().allMatch(msg -> "personnel_transfer_accepted".equals(msg.getTemplateCode())
                && msg.getTemplateParams().keySet().containsAll(List.of("employeeName", "employeeNo", "sourceArea", "targetArea", "targetWorkLocation", "reason"))));
        assertServiceException(() -> transfers.acceptTransfer(accept(rows.getFirst().getId())), TRANSFER_NOT_PENDING);
        assertServiceException(() -> transfers.rejectTransfer(reject(rows.getFirst().getId())), TRANSFER_NOT_PENDING);
    }

    @Test
    void rejectCancelAndForceCancelKeepEmployeeInSourceAndAreFinal() {
        for (String action : List.of("reject", "cancel", "force")) {
            var employee = insert(action); var row = pending(employee);
            switch (action) {
                case "reject" -> transfers.rejectTransfer(reject(row.getId()));
                case "cancel" -> transfers.cancelTransfer(row.getId());
                default -> transfers.forceCancelTransfer(reject(row.getId()));
            }
            var saved = transferMapper.selectById(row.getId());
            assertEquals("reject".equals(action) ? "REJECTED" : "CANCELLED", saved.getStatus());
            assertNotNull(saved.getRejectReason()); assertEquals("Goumeri", employeeMapper.selectById(employee.getId()).getArea());
            assertServiceException(() -> transfers.acceptTransfer(accept(row.getId())), TRANSFER_NOT_PENDING);
            assertServiceException(() -> transfers.cancelTransfer(row.getId()), TRANSFER_NOT_PENDING);
            assertServiceException(() -> transfers.forceCancelTransfer(reject(row.getId())), TRANSFER_NOT_PENDING);
        }
        // Design line 491: reject, cancel and force-cancel all send the rejected template.
        var messages = ArgumentCaptor.forClass(NotifySendSingleToUserReqDTO.class);
        verify(notifyApi, times(3)).sendSingleMessageToAdmin(messages.capture());
        assertTrue(messages.getAllValues().stream().allMatch(msg -> "personnel_transfer_rejected".equals(msg.getTemplateCode())
                && msg.getTemplateParams().get("rejectReason") != null));
    }

    @Test
    void maintainerTabsExcludeTransfersOutsideTheirEmployeeReadScope() {
        // R1 finding F：source/target 命中厂区还不够，涉及的员工必须在生产部子树且非纯承包商
        var inScope = insert("E1"); inScope.setDeptId(106L); employeeMapper.updateById(inScope);
        var pureContractor = insert("E2"); pureContractor.setDeptId(106L);
        pureContractor.setPersonnelType("PURE_CONTRACTOR"); employeeMapper.updateById(pureContractor);
        var outside = insert("E3"); // 管道部（102），生产子树之外
        var rowInScope = pendingFor(inScope, "Goumeri", "PLANT_1");
        var rowContractor = pendingFor(pureContractor, "Goumeri", "PLANT_1");
        var rowOutside = pendingFor(outside, "Goumeri", "PLANT_1");
        var read = new PersonnelScope.Scope(Set.of(106L), Set.of(), Set.of(), true);
        var write = new PersonnelScope.Scope(Set.of(106L), Set.of("PLANT_1"), Set.of(), true);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(read), List.of(write), true, false, false));
        assertEquals(1, transfers.getTransferPage(page("INCOMING")).getTotal());
        assertEquals(Set.of(rowInScope.getId()), transfers.getTransferPage(page("INCOMING")).getList().stream()
                .map(PersonnelTransferRespVO::getId).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void readOnlyTimelineVisibilitySurvivesHoldingAMaintainerRole() {
        // R1 finding F：双角色用户的只读时间线可见性不得被 `else if` 丢弃
        var employee = insert("E1"); // 管道部（102），人在 Niamey（source 侧无厂区）
        employee.setArea("Niamey"); employee.setPlant(null); employeeMapper.updateById(employee);
        var row = pendingFor(employee, "Koulele", "PLANT_2"); // source/target 都不含 PLANT_1，发起人也不是我
        row.setStatus("ACCEPTED"); transferMapper.updateById(row);
        var maintainerRead = new PersonnelScope.Scope(Set.of(101L), Set.of(), Set.of(), true);
        var maintainerWrite = new PersonnelScope.Scope(Set.of(101L), Set.of("PLANT_1"), Set.of(), true);
        var leaderRead = new PersonnelScope.Scope(Set.of(102L), Set.of(), Set.of(), true, true);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(
                List.of(maintainerRead, leaderRead), List.of(maintainerWrite), true, false, false));
        assertEquals(1, transfers.getTransferPage(page("TIMELINE")).getTotal());
        // 单一维护人角色不得借只读分支看到厂区之外的动迁
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(
                List.of(maintainerRead), List.of(maintainerWrite), true, false, false));
        assertEquals(0, transfers.getTransferPage(page("TIMELINE")).getTotal());
    }

    private PersonnelTransferDO pendingFor(PersonnelEmployeeDO employee, String targetArea, String targetPlant) {
        var row = new PersonnelTransferDO();
        row.setBatchNo("B1"); row.setEmployeeId(employee.getId()); row.setEmployeeNo(employee.getEmployeeNo());
        row.setEmployeeName(employee.getEnglishName()); row.setSourceArea(employee.getArea());
        row.setSourcePlant(employee.getPlant()); row.setSourceWorkLocation(employee.getWorkLocation());
        row.setTargetArea(targetArea); row.setTargetPlant(targetPlant); row.setTargetWorkLocation("Office");
        row.setReason("Rotation"); row.setStatus("PENDING");
        row.setInitiatorUserId(8L); row.setCreateTime(clock.now().minusHours(49));
        transferMapper.insert(row);
        return row;
    }

    @Test
    void sourceTargetInitiatorAdminAndSupervisorPermissionsAreEnforced() {
        var employee = insert("E1");
        scope(false, Set.of(102L), Set.of("PLANT_2"), false);
        assertServiceException(() -> transfers.createBatchTransfer(create(employee.getId())), TRANSFER_ACCESS_DENIED);
        scope(false, Set.of(102L), Set.of("PLANT_1"), false);
        transfers.createBatchTransfer(create(employee.getId())); var row = transferMapper.selectList().getFirst();
        assertServiceException(() -> transfers.acceptTransfer(accept(row.getId())), TRANSFER_ACCESS_DENIED);
        assertServiceException(() -> transfers.rejectTransfer(reject(row.getId())), TRANSFER_ACCESS_DENIED);
        assertServiceException(() -> transfers.forceCancelTransfer(reject(row.getId())), TRANSFER_ACCESS_DENIED);
        row.setInitiatorUserId(8L); transferMapper.updateById(row);
        assertServiceException(() -> transfers.cancelTransfer(row.getId()), TRANSFER_ACCESS_DENIED);
        scope(true, Set.of(), Set.of(), true);
        assertServiceException(() -> transfers.acceptTransfer(accept(row.getId())), EMPLOYEE_WRITE_ACCESS_DENIED);
        assertServiceException(() -> transfers.rejectTransfer(reject(row.getId())), EMPLOYEE_WRITE_ACCESS_DENIED);
        assertServiceException(() -> transfers.cancelTransfer(row.getId()), EMPLOYEE_WRITE_ACCESS_DENIED);
        assertServiceException(() -> transfers.forceCancelTransfer(reject(row.getId())), EMPLOYEE_WRITE_ACCESS_DENIED);
        assertServiceException(() -> transfers.createBatchTransfer(create(employee.getId())), EMPLOYEE_WRITE_ACCESS_DENIED);
    }

    @Test
    void niameyReceiverCanAcceptAnEmployeeOutsideTheirReadScopeAndClearsPlant() {
        var employee = insert("E1"); var row = pending(employee);
        var niamey = new PersonnelScope.Scope(Set.of(102L), Set.of(), Set.of("Niamey"), true);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(niamey), List.of(niamey), true, false, false));
        assertNull(employeeMapper.selectById(employee.getId()));
        transfers.acceptTransfer(accept(row.getId()));
        var saved = employeeMapper.selectById(employee.getId());
        assertEquals("Niamey", saved.getArea()); assertNull(saved.getPlant());
    }

    @Test
    void batchAcceptRollsBackEarlierRowsWhenLaterSourceChanged() {
        var first = insert("E1"); var second = insert("E2");
        var t1 = pending(first); var t2 = pending(second);
        second.setArea("Sokor"); employeeMapper.updateById(second);
        assertServiceException(() -> transfers.acceptTransfer(accept(t1.getId(), t2.getId())), TRANSFER_SOURCE_AREA_MISMATCH);
        assertEquals("Goumeri", employeeMapper.selectById(first.getId()).getArea());
        assertEquals("PENDING", transferMapper.selectById(t1.getId()).getStatus());
    }

    @Test
    void createAndAcceptRevalidateActiveStateAndMissingRowsAndTargetConfiguration() {
        var employee = insert("E1"); service.demobilizeEmployee(employee.getId());
        assertServiceException(() -> transfers.createBatchTransfer(create(employee.getId())), TRANSFER_EMPLOYEE_NOT_ACTIVE);
        assertServiceException(() -> transfers.createBatchTransfer(create(Long.MAX_VALUE)), EMPLOYEE_NOT_EXISTS);
        service.reactivateEmployee(employee.getId());
        var row = pending(employee);
        employee.setEmploymentStatus("DEMOBILIZED"); employeeMapper.updateById(employee);
        assertServiceException(() -> transfers.acceptTransfer(accept(row.getId())), TRANSFER_EMPLOYEE_NOT_ACTIVE);
        assertServiceException(() -> transfers.acceptTransfer(accept(Long.MAX_VALUE)), TRANSFER_NOT_EXISTS);
        employee.setEmploymentStatus("ACTIVE"); employeeMapper.updateById(employee);
        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(EMPLOYEE_AREA_LOCATION_MISMATCH))
                .when(topologyService).validateAreaLocation("Niamey", "Office");
        assertServiceException(() -> transfers.acceptTransfer(accept(row.getId())), EMPLOYEE_AREA_LOCATION_MISMATCH);
        assertEquals("PENDING", transferMapper.selectById(row.getId()).getStatus());
        assertEquals("Goumeri", employeeMapper.selectById(employee.getId()).getArea());
    }

    @Test
    void overdueIsStrictlyMoreThan48HoursAndOnlyPending() {
        var first = pending(insert("E1"));
        var second = pending(insert("E2")); second.setCreateTime(clock.now().minusHours(48)); transferMapper.updateById(second);
        var third = pending(insert("E3")); third.setStatus("REJECTED"); transferMapper.updateById(third);
        var rows = transfers.getTransferPage(page("TIMELINE")).getList();
        assertEquals(3, rows.size());
        assertTrue(rows.stream().filter(row -> row.getId().equals(first.getId())).findFirst().orElseThrow().getIsOverdue48h());
        assertFalse(rows.stream().filter(row -> row.getId().equals(second.getId())).findFirst().orElseThrow().getIsOverdue48h());
        assertFalse(rows.stream().filter(row -> row.getId().equals(third.getId())).findFirst().orElseThrow().getIsOverdue48h());
    }

    @Test
    void rolePagesFilterIncomingOutgoingTimelineAndTenant() {
        var employee = insert("E1"); transfers.createBatchTransfer(create(employee.getId()));
        var row = transferMapper.selectList().getFirst();
        scope(false, Set.of(102L), Set.of("PLANT_2"), false);
        assertEquals(1, transfers.getTransferPage(page("INCOMING")).getTotal());
        row.setInitiatorUserId(8L); transferMapper.updateById(row);
        assertEquals(0, transfers.getTransferPage(page("OUTGOING")).getTotal());
        var chief = new PersonnelScope.Scope(Set.of(), Set.of(), Set.of("Goumeri"), false, true);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(chief), List.of(), false, false, false));
        assertEquals(0, transfers.getTransferPage(page("TIMELINE")).getTotal());
        row.setStatus("ACCEPTED"); transferMapper.updateById(row);
        assertEquals(1, transfers.getTransferPage(page("TIMELINE")).getTotal());
        var filter = page("TIMELINE"); filter.setArea("Niamey");
        assertEquals(0, transfers.getTransferPage(filter).getTotal());
        when(scopeResolver.resolve()).thenReturn(PersonnelScope.NONE);
        assertEquals(0, transfers.getTransferPage(page("TIMELINE")).getTotal());
        scope(true, Set.of(), Set.of(), false); TenantContextHolder.setTenantId(2L);
        assertEquals(0, transfers.getTransferPage(page("TIMELINE")).getTotal());
    }

    @Test
    void transferPageTreatsBlankAreaAndStatusFiltersAsAbsent() {
        // R2-A: blank optional string filters (area=, status=) must behave as absent
        pending(insert("E1"));
        var empty = page("TIMELINE"); empty.setArea("");
        assertEquals(1, transfers.getTransferPage(empty).getTotal());
        var spaces = page("TIMELINE"); spaces.setArea("   ");
        assertEquals(1, transfers.getTransferPage(spaces).getTotal());
        assertEquals(1, transferMapper.selectTransferPage(page("TIMELINE"), "TIMELINE", "   ", "   ",
                7L, scopeResolver.resolve()).getTotal());
    }

    @Test
    void databaseDuplicatePendingConstraintBecomesBusinessError() {
        var employee = insert("E1");
        doThrow(new DuplicateKeyException("uk_pt_active_employee")).when(mapperSpy).insert(any(PersonnelTransferDO.class));
        assertServiceException(() -> transfers.createBatchTransfer(create(employee.getId())), TRANSFER_ACTIVE_DUPLICATE);
        assertEquals(0, transferMapper.selectList().size());
    }

    @Test
    void concurrentCreatesSerializeOnEmployeeAndReturnOneBusinessError() throws Exception {
        var employee = insert("E1");
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> attempt = () -> {
                TenantContextHolder.setTenantId(1L);
                SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(7L).setUserType(2), new MockHttpServletRequest());
                try {
                    assertTrue(start.await(10, TimeUnit.SECONDS));
                    transfers.createBatchTransfer(create(employee.getId())); return 0;
                } catch (ServiceException ex) {
                    return ex.getCode();
                } finally {
                    TenantContextHolder.clear(); org.springframework.security.core.context.SecurityContextHolder.clearContext();
                }
            };
            var first = executor.submit(attempt); var second = executor.submit(attempt); start.countDown();
            assertEquals(Set.of(0, TRANSFER_ACTIVE_DUPLICATE.getCode()), Set.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)));
        }
        assertEquals(1, transferMapper.selectList().size());
    }

    @Test
    void failedPendingCompareAndSetRollsBackEmployeeMove() {
        var employee = insert("E1"); var row = pending(employee);
        doReturn(0).when(mapperSpy).updateStatusFromPending(any(PersonnelTransferDO.class));
        assertServiceException(() -> transfers.acceptTransfer(accept(row.getId())), TRANSFER_NOT_PENDING);
        assertEquals("Goumeri", employeeMapper.selectById(employee.getId()).getArea());
        assertEquals("PENDING", transferMapper.selectById(row.getId()).getStatus());
        verifyNoInteractions(notifyApi);
    }

    @Test
    void sameAreaTransfersAndDuplicateRequestedIdsAreHandledOnce() {
        var employee = insert("E1"); var req = create(employee.getId(), employee.getId());
        req.setTargetArea("Goumeri"); req.setTargetWorkLocation("Workshop");
        transfers.createBatchTransfer(req);
        var row = transferMapper.selectList().getFirst();
        transfers.acceptTransfer(accept(row.getId(), row.getId()));
        assertEquals(1, transferMapper.selectList().size());
        assertEquals("Workshop", employeeMapper.selectById(employee.getId()).getWorkLocation());
        verify(notifyApi).sendSingleMessageToAdmin(any());
    }

    @Test
    void handleRejectsTransferWhoseEmployeeWasDeleted() {
        var employee = insert("E1"); var row = pending(employee);
        employeeMapper.deleteById(employee.getId());
        assertServiceException(() -> transfers.acceptTransfer(accept(row.getId())), EMPLOYEE_NOT_EXISTS);
        assertEquals("PENDING", transferMapper.selectById(row.getId()).getStatus());
        verifyNoInteractions(notifyApi);
    }

    @Test
    void hrRoleSeesHandledTimelineWithoutLeakingIncomingPendingQueue() {
        var pendingEmp = insert("HR1");
        pendingFor(pendingEmp, "Koulele", "PLANT_2");
        var acceptedEmp = insert("HR2");
        var accepted = pendingFor(acceptedEmp, "Niamey", null);
        accepted.setStatus("ACCEPTED");
        transferMapper.updateById(accepted);

        var hrRead = new PersonnelScope.Scope(Set.of(), Set.of(), Set.of(), false, true);
        var hrWrite = new PersonnelScope.Scope(Set.of(), Set.of(), Set.of(), false);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(
                List.of(hrRead), List.of(hrWrite), List.of(), true, false, false, true, false));

        assertEquals(0, transfers.getTransferPage(page("INCOMING")).getTotal());
        assertEquals(0, transfers.getTransferPage(page("OUTGOING")).getTotal());
        var timeline = transfers.getTransferPage(page("TIMELINE"));
        assertEquals(1, timeline.getTotal());
        assertEquals(accepted.getId(), timeline.getList().getFirst().getId());
        assertEquals(0, service.getSummary(null, null, null).getPendingTransferCount());
    }
}
