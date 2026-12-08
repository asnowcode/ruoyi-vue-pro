package cn.iocoder.yudao.module.personnel.service.visa;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelTestScopes;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.personnel.controller.admin.visa.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.visa.PersonnelEmployeeVisaPermitDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.visa.PersonnelEmployeeVisaPermitMapper;
import cn.iocoder.yudao.module.personnel.framework.datapermission.PersonnelDataPermissionRule;
import cn.iocoder.yudao.module.personnel.job.VisaPermitExpiryAlertJob;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({PersonnelVisaPermitServiceImpl.class, PersonnelAccessGuard.class,
        cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionAnnotationAdvisor.class,
        org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration.class,
        PersonnelVisaPermitServiceImplTest.PermissionTestConfiguration.class})
class PersonnelVisaPermitServiceImplTest extends BaseDbUnitTest {

    @Resource private PersonnelVisaPermitService service;
    @Resource private PersonnelEmployeeMapper employeeMapper;
    @MockitoSpyBean private PersonnelEmployeeVisaPermitMapper permitMapper;
    @Resource private javax.sql.DataSource dataSource;
    @MockitoBean private PermissionCommonApi permissionApi;
    @MockitoBean private PersonnelScopeResolver scopeResolver;
    @MockitoBean private AdminUserApi adminUserApi;
    @MockitoBean private NotifyMessageSendApi notifyApi;

    @BeforeEach
    void setUp() {
        when(scopeResolver.resolve()).thenAnswer(invocation -> PersonnelTestScopes.resolve(permissionApi));
        login();
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setAll(true));
        when(adminUserApi.getActiveUserIdsByRoleCode("personnel_hr")).thenReturn(Set.of(11L));
        when(permissionApi.getDeptDataPermission(11L)).thenReturn(new DeptDataPermissionRespDTO().setAll(true));
        when(notifyApi.sendSingleMessageToAdmin(any())).thenReturn(100L);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void categoriesCoexistAndSnapshotRemainsWhenEmployeePassportChanges() {
        PersonnelEmployeeDO employee = employee();
        for (String category : List.of("ENTRY_VISA", "RESIDENCE_PERMIT", "WORK_PERMIT")) {
            PersonnelVisaPermitSaveReqVO req = request(employee.getId(), category, 90, true);
            Long id = service.createVisaPermit(req);
            assertEquals("PASS1234", permitMapper.selectById(id).getPassportNoSnapshot());
            assertEquals("VALID", permitMapper.selectById(id).getProcessStatus());
            assertCode(VISA_PERMIT_CURRENT_DUPLICATE.getCode(), () -> service.createVisaPermit(req));
        }
        assertEquals(3, service.getVisaPermitListByEmployee(employee.getId()).size());
        employee.setPassportNo("NEW1234");
        employeeMapper.updateById(employee);
        PersonnelEmployeeVisaPermitDO first = service.getVisaPermitListByEmployee(employee.getId()).getFirst();
        service.updateVisaPermit(BeanUtils.toBean(first, PersonnelVisaPermitSaveReqVO.class));
        assertEquals("PASS1234", permitMapper.selectById(first.getId()).getPassportNoSnapshot());
    }

    @ParameterizedTest
    @ValueSource(ints = {60, 30, 0, -1})
    void promoteSwitchesCurrentWithinCategoryAndRecomputesStatus(int days) {
        PersonnelEmployeeDO employee = employee();
        Long old = service.createVisaPermit(request(employee.getId(), "WORK_PERMIT", 90, true));
        Long otherCategory = service.createVisaPermit(request(employee.getId(), "ENTRY_VISA", 90, true));
        Long next = service.createVisaPermit(request(employee.getId(), "WORK_PERMIT", days, false));
        PersonnelEmployeeVisaPermitDO permit = permitMapper.selectById(next);
        permit.setLastAlertThreshold(60);
        permitMapper.updateById(permit);
        service.promoteVisaPermit(next);
        assertFalse(permitMapper.selectById(old).getIsCurrent());
        assertTrue(permitMapper.selectById(otherCategory).getIsCurrent());
        permit = permitMapper.selectById(next);
        assertTrue(permit.getIsCurrent());
        assertNull(permit.getLastAlertThreshold());
        assertEquals(days < 0 ? "EXPIRED" : days <= 30 ? "EXPIRING" : "VALID", permit.getProcessStatus());
    }

    @Test
    void promotionUpdatesAuditFieldsOnBothDemotedAndPromotedPermits() {
        PersonnelEmployeeDO employee = employee();
        Long old = service.createVisaPermit(request(employee.getId(), "WORK_PERMIT", 90, true));
        Long next = service.createVisaPermit(request(employee.getId(), "WORK_PERMIT", 7, false));
        var originalTime = java.time.LocalDateTime.of(2000, 1, 1, 0, 0);
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        jdbc.update("UPDATE personnel_employee_visa_permit SET update_time = ?, updater = 'previous' WHERE id IN (?, ?)",
                originalTime, old, next);

        service.promoteVisaPermit(next);

        for (Long id : List.of(old, next)) {
            PersonnelEmployeeVisaPermitDO saved = permitMapper.selectById(id);
            assertAll("permit " + id,
                    () -> assertTrue(saved.getUpdateTime().isAfter(originalTime)),
                    () -> assertEquals("7", saved.getUpdater()));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPLYING", "CANCELLED", "NO_EXPIRY"})
    void promoteRejectsPermitsThatCannotReceiveExpiryAlerts(String state) {
        PersonnelEmployeeDO employee = employee();
        Long current = service.createVisaPermit(request(employee.getId(), "WORK_PERMIT", 90, true));
        PersonnelVisaPermitSaveReqVO req = request(employee.getId(), "WORK_PERMIT", 7, false);
        if ("NO_EXPIRY".equals(state)) {
            req.setExpiryDate(null);
        } else {
            req.setProcessStatus(state);
        }
        Long target = service.createVisaPermit(req);
        assertCode(VISA_PERMIT_CURRENT_INVALID.getCode(), () -> service.promoteVisaPermit(target));
        assertTrue(permitMapper.selectById(current).getIsCurrent());
        assertFalse(permitMapper.selectById(target).getIsCurrent());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void updateCannotChangeCurrentFlag(boolean current) {
        Long id = service.createVisaPermit(request(employee().getId(), "WORK_PERMIT", 90, current));
        PersonnelVisaPermitSaveReqVO req = BeanUtils.toBean(permitMapper.selectById(id), PersonnelVisaPermitSaveReqVO.class);
        req.setIsCurrent(!current);
        service.updateVisaPermit(req);
        assertEquals(current, permitMapper.selectById(id).getIsCurrent());
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPLYING", "CANCELLED"})
    void updateCannotDisableExpiryAlertsForCurrentPermit(String state) {
        Long id = service.createVisaPermit(request(employee().getId(), "WORK_PERMIT", 7, true));
        PersonnelVisaPermitSaveReqVO req = BeanUtils.toBean(permitMapper.selectById(id), PersonnelVisaPermitSaveReqVO.class);
        req.setProcessStatus(state);
        assertCode(VISA_PERMIT_CURRENT_INVALID.getCode(), () -> service.updateVisaPermit(req));
        assertEquals("EXPIRING", permitMapper.selectById(id).getProcessStatus());
    }

    @Test
    void createCurrentPermitRequiresExpiryDate() {
        PersonnelVisaPermitSaveReqVO req = request(employee().getId(), "WORK_PERMIT", 7, true);
        req.setExpiryDate(null);
        assertCode(VISA_PERMIT_CURRENT_INVALID.getCode(), () -> service.createVisaPermit(req));
        assertTrue(permitMapper.selectList().isEmpty());
    }

    @Test
    void concurrentPromotionsSerializeOnParentEvenWithNoPriorCurrentPermit() throws Exception {
        PersonnelEmployeeDO employee = employee();
        Long first = service.createVisaPermit(request(employee.getId(), "WORK_PERMIT", 10, false));
        Long second = service.createVisaPermit(request(employee.getId(), "WORK_PERMIT", 90, false));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var futures = List.of(first, second).stream().map(id -> executor.submit(() -> {
                login();
                try {
                    assertTrue(start.await(5, TimeUnit.SECONDS));
                    service.promoteVisaPermit(id);
                } finally {
                    tearDown();
                }
                return null;
            })).toList();
            start.countDown();
            for (var future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }
        }
        assertEquals(1, service.getVisaPermitListByEmployee(employee.getId()).stream()
                .filter(PersonnelEmployeeVisaPermitDO::getIsCurrent).count());
    }

    @Test
    void expiryEditRecomputesStatusAndActuallyClearsThresholdInDatabase() {
        PersonnelEmployeeDO employee = employee();
        Long id = service.createVisaPermit(request(employee.getId(), "WORK_PERMIT", 15, true));
        service.scanAndNotifyExpiringPermits();
        PersonnelEmployeeVisaPermitDO permit = permitMapper.selectById(id);
        assertEquals(15, permit.getLastAlertThreshold());
        PersonnelVisaPermitSaveReqVO req = BeanUtils.toBean(permit, PersonnelVisaPermitSaveReqVO.class);
        req.setExpiryDate(today().minusDays(1));
        service.updateVisaPermit(req);
        assertEquals("EXPIRED", permitMapper.selectById(id).getProcessStatus());
        assertNull(permitMapper.selectById(id).getLastAlertThreshold());
        service.scanAndNotifyExpiringPermits();
        assertEquals(0, permitMapper.selectById(id).getLastAlertThreshold());
        req.setExpiryDate(null);
        assertCode(VISA_PERMIT_CURRENT_INVALID.getCode(), () -> service.updateVisaPermit(req));
        assertEquals(today().minusDays(1), permitMapper.selectById(id).getExpiryDate());
        assertEquals(0, permitMapper.selectById(id).getLastAlertThreshold());
    }

    @Test
    void passOneRefreshesBeforeRecipientLookupAndIgnoresHistoryAndInactiveEmployees() {
        PersonnelEmployeeDO active = employee();
        PersonnelEmployeeVisaPermitDO current = insertPermit(active.getId(), 5, true);
        PersonnelEmployeeVisaPermitDO history = insertPermit(active.getId(), -1, false);
        PersonnelEmployeeDO inactive = employee();
        inactive.setEmploymentStatus("DEMOBILIZED");
        employeeMapper.updateById(inactive);
        PersonnelEmployeeVisaPermitDO inactivePermit = insertPermit(inactive.getId(), -1, true);
        when(adminUserApi.getActiveUserIdsByRoleCode("personnel_hr")).thenThrow(new IllegalStateException("role service down"));
        assertThrows(IllegalStateException.class, () -> service.scanAndNotifyExpiringPermits());
        assertEquals("EXPIRING", permitMapper.selectById(current.getId()).getProcessStatus());
        assertEquals("VALID", permitMapper.selectById(history.getId()).getProcessStatus());
        assertEquals("VALID", permitMapper.selectById(inactivePermit.getId()).getProcessStatus());
    }

    @Test
    void passOneDoesNotOverwriteStatusAfterConcurrentExpiryEdit() {
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee().getId(), 5, true);
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        List<PersonnelEmployeeVisaPermitDO> snapshot = permitMapper.selectList();
        doAnswer(invocation -> {
            jdbc.update("UPDATE personnel_employee_visa_permit SET expiry_date = ?, process_status = 'VALID' WHERE id = ?",
                    today().plusDays(90), permit.getId());
            return snapshot;
        }).when(permitMapper).selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));

        var result = service.scanAndNotifyExpiringPermits();

        PersonnelEmployeeVisaPermitDO saved = permitMapper.selectById(permit.getId());
        assertEquals(today().plusDays(90), saved.getExpiryDate());
        assertEquals("VALID", saved.getProcessStatus());
        assertEquals(0, result.refreshed());
        assertEquals(0, result.sentOk());
        verify(notifyApi, never()).sendSingleMessageToAdmin(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPLYING", "CANCELLED", "HISTORY"})
    void passOnePreservesConcurrentHumanStatusAndCurrentChanges(String change) {
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee().getId(), 5, true);
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        List<PersonnelEmployeeVisaPermitDO> snapshot = permitMapper.selectList();
        doAnswer(invocation -> {
            if ("HISTORY".equals(change)) {
                jdbc.update("UPDATE personnel_employee_visa_permit SET is_current = false WHERE id = ?", permit.getId());
            } else {
                jdbc.update("UPDATE personnel_employee_visa_permit SET process_status = ? WHERE id = ?", change, permit.getId());
            }
            return snapshot;
        }).when(permitMapper).selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));

        var result = service.scanAndNotifyExpiringPermits();

        PersonnelEmployeeVisaPermitDO saved = permitMapper.selectById(permit.getId());
        assertEquals("HISTORY".equals(change) ? "VALID" : change, saved.getProcessStatus());
        assertEquals(!"HISTORY".equals(change), saved.getIsCurrent());
        assertEquals(0, result.refreshed());
        assertEquals(0, result.sentOk());
        assertNull(saved.getLastAlertThreshold());
        verify(notifyApi, never()).sendSingleMessageToAdmin(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {60, 30, 15, 7, 0, -3})
    void everyThresholdIncludingOverdueSendsOnceAcrossConsecutiveRuns(int days) {
        PersonnelEmployeeDO employee = employee();
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee.getId(), days, true);
        var first = service.scanAndNotifyExpiringPermits();
        var second = service.scanAndNotifyExpiringPermits();
        assertEquals(1, first.sentOk());
        assertEquals(1, first.alerts());
        assertEquals(0, second.sentOk());
        assertEquals(0, second.alerts());
        assertEquals(Math.max(days, 0), permitMapper.selectById(permit.getId()).getLastAlertThreshold());
        ArgumentCaptor<NotifySendSingleToUserReqDTO> message = ArgumentCaptor.forClass(NotifySendSingleToUserReqDTO.class);
        verify(notifyApi).sendSingleMessageToAdmin(message.capture());
        assertEquals("personnel_visa_expiry_alert", message.getValue().getTemplateCode());
        assertEquals(Set.of("employeeName", "permitCategory", "permitNo", "expiryDate", "daysRemaining"),
                message.getValue().getTemplateParams().keySet());
        assertEquals((long) days, message.getValue().getTemplateParams().get("daysRemaining"));
        assertEquals("Test Employee", message.getValue().getTemplateParams().get("employeeName"));
    }

    @Test
    void concurrentScansSendTheSameThresholdOnlyOnce() throws Exception {
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee().getId(), 30, true);
        permitMapper.updateById(new PersonnelEmployeeVisaPermitDO().setId(permit.getId()).setProcessStatus("EXPIRING"));
        CountDownLatch bothScansRead = new CountDownLatch(2);
        when(adminUserApi.getActiveUserIdsByRoleCode("personnel_hr")).thenAnswer(invocation -> {
            bothScansRead.countDown();
            assertTrue(bothScansRead.await(5, TimeUnit.SECONDS));
            return Set.of(11L);
        });
        try (var executor = Executors.newFixedThreadPool(2)) {
            var futures = java.util.stream.IntStream.range(0, 2).mapToObj(index -> executor.submit(() -> {
                login();
                try {
                    return service.scanAndNotifyExpiringPermits();
                } finally {
                    tearDown();
                }
            })).toList();
            int sentOk = 0;
            for (var future : futures) {
                sentOk += future.get(15, TimeUnit.SECONDS).sentOk();
            }
            assertEquals(1, sentOk);
        }
        verify(notifyApi).sendSingleMessageToAdmin(any());
        assertEquals(30, permitMapper.selectById(permit.getId()).getLastAlertThreshold());
    }

    @Test
    void progressesOnlyToSmallerThresholdAndDoesNotSendOutsideSixtyDays() {
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee().getId(), 61, true);
        assertEquals(0, service.scanAndNotifyExpiringPermits().sentOk());
        for (int days : new int[]{60, 30, 15, 7, 0}) {
            permit.setExpiryDate(today().plusDays(days));
            permitMapper.updateById(permit);
            assertEquals(1, service.scanAndNotifyExpiringPermits().alerts());
            assertEquals(0, service.scanAndNotifyExpiringPermits().alerts());
        }
        permit.setExpiryDate(today().plusDays(45));
        permitMapper.updateById(permit);
        assertEquals(0, service.scanAndNotifyExpiringPermits().sentOk());
        verify(notifyApi, times(5)).sendSingleMessageToAdmin(any());
    }

    @Test
    void recipientFailureDoesNotStopOthersAndAtLeastOneSuccessAdvancesThreshold() {
        PersonnelEmployeeDO employee = employee();
        employee.setSiteManagerUserId(12L);
        employeeMapper.updateById(employee);
        when(adminUserApi.getUser(12L)).thenReturn(new AdminUserRespDTO().setId(12L).setStatus(0));
        when(notifyApi.sendSingleMessageToAdmin(argThat(req -> req != null && req.getUserId().equals(11L))))
                .thenThrow(new IllegalStateException("send failed"));
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee.getId(), 7, true);
        var result = service.scanAndNotifyExpiringPermits();
        assertEquals(1, result.sentOk());
        assertEquals(1, result.failed());
        assertEquals(1, result.alerts());
        assertTrue(result.toString().startsWith("WARN"));
        assertEquals(7, permitMapper.selectById(permit.getId()).getLastAlertThreshold());
        verify(notifyApi).sendSingleMessageToAdmin(argThat(req -> req.getUserId().equals(12L)));
    }

    @Test
    void failedPermitTransactionRollsBackAndContinuesWithNextPermit() {
        PersonnelEmployeeDO firstEmployee = employee();
        PersonnelEmployeeVisaPermitDO first = insertPermit(firstEmployee.getId(), 7, true);
        first.setPermitNo("FIRST");
        permitMapper.updateById(first);
        PersonnelEmployeeDO secondEmployee = employee();
        PersonnelEmployeeVisaPermitDO second = insertPermit(secondEmployee.getId(), 7, true);
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        jdbc.execute("ALTER TABLE personnel_employee_visa_permit ADD CONSTRAINT test_threshold_failure "
                + "CHECK (id <> " + first.getId() + " OR last_alert_threshold IS NULL)");
        when(notifyApi.sendSingleMessageToAdmin(any())).thenAnswer(invocation -> {
            // Model the notify insert joining the permit transaction with an observable database write.
            NotifySendSingleToUserReqDTO message = invocation.getArgument(0);
            Long employeeId = "FIRST".equals(message.getTemplateParams().get("permitNo"))
                    ? firstEmployee.getId() : secondEmployee.getId();
            employeeMapper.updateById(new PersonnelEmployeeDO().setId(employeeId).setRemarks("sent"));
            return 100L;
        });
        try {
            var result = service.scanAndNotifyExpiringPermits();
            assertEquals(1, result.failed());
            assertEquals(1, result.sentOk());
            assertEquals(1, result.alerts());
            assertNull(permitMapper.selectById(first.getId()).getLastAlertThreshold());
            assertEquals(7, permitMapper.selectById(second.getId()).getLastAlertThreshold());
            assertNull(employeeMapper.selectById(firstEmployee.getId()).getRemarks());
            assertEquals("sent", employeeMapper.selectById(secondEmployee.getId()).getRemarks());
            clearInvocations(notifyApi);
            doReturn(100L).when(notifyApi).sendSingleMessageToAdmin(any());
            assertEquals(1, service.scanAndNotifyExpiringPermits().failed());
            verify(notifyApi).sendSingleMessageToAdmin(any());
        } finally {
            jdbc.execute("ALTER TABLE personnel_employee_visa_permit DROP CONSTRAINT test_threshold_failure");
        }
        var retry = service.scanAndNotifyExpiringPermits();
        assertEquals(1, retry.sentOk());
        assertEquals(7, permitMapper.selectById(first.getId()).getLastAlertThreshold());
    }

    @Test
    void allFailedSendsRetryAndDoNotPreventStatusRefreshOrOtherPermits() {
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee().getId(), -1, true);
        when(notifyApi.sendSingleMessageToAdmin(any())).thenThrow(new IllegalStateException("send failed"));
        var result = service.scanAndNotifyExpiringPermits();
        assertEquals(1, result.refreshed());
        assertEquals(1, result.failed());
        assertEquals(0, result.alerts());
        assertEquals("EXPIRED", permitMapper.selectById(permit.getId()).getProcessStatus());
        assertNull(permitMapper.selectById(permit.getId()).getLastAlertThreshold());
        assertEquals(1, service.scanAndNotifyExpiringPermits().failed());
        verify(notifyApi, times(2)).sendSingleMessageToAdmin(any());
    }

    @Test
    void disabledTemplateIsNotCountedAsASuccessAndMissingHrIsReported() {
        PersonnelEmployeeDO employee = employee();
        employee.setSiteManagerUserId(12L);
        employeeMapper.updateById(employee);
        when(adminUserApi.getActiveUserIdsByRoleCode("personnel_hr")).thenReturn(Set.of());
        when(adminUserApi.getUser(12L)).thenReturn(new AdminUserRespDTO().setId(12L).setStatus(0));
        when(notifyApi.sendSingleMessageToAdmin(any())).thenReturn(null);
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee.getId(), 0, true);
        var result = service.scanAndNotifyExpiringPermits();
        assertEquals(0, result.sentOk());
        assertEquals(1, result.failed());
        assertTrue(result.missingHr());
        assertTrue(result.toString().startsWith("WARN"));
        assertNull(permitMapper.selectById(permit.getId()).getLastAlertThreshold());
    }

    @Test
    void hrAlertsRespectEachRecipientsDeptScopeResolvedOncePerScan() {
        when(adminUserApi.getActiveUserIdsByRoleCode("personnel_hr")).thenReturn(Set.of(11L, 13L, 14L, 15L));
        when(permissionApi.getDeptDataPermission(11L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(Set.of(12L)));
        when(permissionApi.getDeptDataPermission(13L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(Set.of(99L)));
        when(permissionApi.getDeptDataPermission(14L)).thenReturn(new DeptDataPermissionRespDTO().setAll(true));
        when(permissionApi.getDeptDataPermission(15L)).thenReturn(new DeptDataPermissionRespDTO().setSelf(true));
        for (int i = 0; i < 2; i++) {
            PersonnelEmployeeDO employee = employee();
            employee.setDeptId(99L);
            employeeMapper.updateById(employee);
            insertPermit(employee.getId(), 7, true);
        }

        var result = service.scanAndNotifyExpiringPermits();

        assertEquals(4, result.sentOk());
        assertEquals(2, result.alerts());
        verify(notifyApi, times(2)).sendSingleMessageToAdmin(argThat(req -> req.getUserId().equals(13L)));
        verify(notifyApi, times(2)).sendSingleMessageToAdmin(argThat(req -> req.getUserId().equals(14L)));
        verify(notifyApi, never()).sendSingleMessageToAdmin(argThat(req -> Set.of(11L, 15L).contains(req.getUserId())));
        for (long userId : new long[]{11L, 13L, 14L, 15L}) {
            verify(permissionApi).getDeptDataPermission(userId);
        }
    }

    @Test
    void alertUsesEmployeeDetailsCommittedAfterScanStarts() {
        PersonnelEmployeeDO employee = employee();
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setSiteManagerUserId(12L));
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee.getId(), 7, true);
        when(adminUserApi.getActiveUserIdsByRoleCode("personnel_hr")).thenReturn(Set.of(11L, 14L));
        when(permissionApi.getDeptDataPermission(11L)).thenAnswer(invocation -> {
            employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId())
                    .setDeptId(99L).setSiteManagerUserId(13L).setChineseName("Current Name"));
            return new DeptDataPermissionRespDTO().setDeptIds(Set.of(12L));
        });
        when(permissionApi.getDeptDataPermission(14L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(Set.of(99L)));
        when(adminUserApi.getUser(12L)).thenReturn(new AdminUserRespDTO().setId(12L).setStatus(0));
        when(adminUserApi.getUser(13L)).thenReturn(new AdminUserRespDTO().setId(13L).setStatus(0));

        var result = service.scanAndNotifyExpiringPermits();

        assertEquals(2, result.sentOk());
        ArgumentCaptor<NotifySendSingleToUserReqDTO> messages = ArgumentCaptor.forClass(NotifySendSingleToUserReqDTO.class);
        verify(notifyApi, times(2)).sendSingleMessageToAdmin(messages.capture());
        assertEquals(Set.of(13L, 14L), messages.getAllValues().stream()
                .map(NotifySendSingleToUserReqDTO::getUserId).collect(java.util.stream.Collectors.toSet()));
        messages.getAllValues().forEach(message -> assertEquals("Current Name", message.getTemplateParams().get("employeeName")));
        verify(permissionApi).getDeptDataPermission(11L);
        verify(permissionApi).getDeptDataPermission(14L);
        assertEquals(7, permitMapper.selectById(permit.getId()).getLastAlertThreshold());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DEMOBILIZED", "DELETED"})
    void alertSkipsEmployeeWhoLeftAfterScanStarts(String change) {
        PersonnelEmployeeDO employee = employee();
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee.getId(), 7, true);
        when(permissionApi.getDeptDataPermission(11L)).thenAnswer(invocation -> {
            if ("DELETED".equals(change)) {
                employeeMapper.deleteById(employee.getId());
            } else {
                employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setEmploymentStatus(change));
            }
            return new DeptDataPermissionRespDTO().setAll(true);
        });

        var result = service.scanAndNotifyExpiringPermits();

        assertEquals(0, result.sentOk());
        assertEquals(0, result.alerts());
        verify(notifyApi, never()).sendSingleMessageToAdmin(any());
        assertNull(permitMapper.selectById(permit.getId()).getLastAlertThreshold());
    }

    @Test
    void allHrScopeLookupsFailReportsMissingHrWithNoEmployees() {
        when(permissionApi.getDeptDataPermission(11L)).thenThrow(new IllegalStateException("scope lookup failed"));

        var result = service.scanAndNotifyExpiringPermits();

        assertTrue(result.missingHr());
        assertTrue(result.toString().startsWith("WARN"));
        assertEquals(0, result.sentOk());
        assertEquals(0, result.alerts());
        verify(notifyApi, never()).sendSingleMessageToAdmin(any());
    }

    @Test
    void allHrScopeLookupsFailReportsMissingHrAndKeepsThresholdUnset() {
        when(permissionApi.getDeptDataPermission(11L)).thenThrow(new IllegalStateException("scope lookup failed"));
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee().getId(), 7, true);

        var result = service.scanAndNotifyExpiringPermits();

        assertTrue(result.missingHr());
        assertTrue(result.toString().startsWith("WARN"));
        assertEquals(0, result.sentOk());
        assertEquals(0, result.alerts());
        verify(notifyApi, never()).sendSingleMessageToAdmin(any());
        assertNull(permitMapper.selectById(permit.getId()).getLastAlertThreshold());
    }

    @Test
    void failingHrScopeLookupSkipsOnlyThatRecipient() {
        when(adminUserApi.getActiveUserIdsByRoleCode("personnel_hr")).thenReturn(Set.of(11L, 14L));
        when(permissionApi.getDeptDataPermission(11L)).thenThrow(new IllegalStateException("scope lookup failed"));
        when(permissionApi.getDeptDataPermission(14L)).thenReturn(new DeptDataPermissionRespDTO().setAll(true));
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee().getId(), 7, true);

        var result = service.scanAndNotifyExpiringPermits();

        assertEquals(1, result.sentOk());
        assertEquals(1, result.alerts());
        verify(notifyApi).sendSingleMessageToAdmin(argThat(req -> req.getUserId().equals(14L)));
        verify(notifyApi, never()).sendSingleMessageToAdmin(argThat(req -> req.getUserId().equals(11L)));
        assertEquals(7, permitMapper.selectById(permit.getId()).getLastAlertThreshold());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void outOfScopeHrLeavesThresholdUnsetUnlessSiteManagerReceivesAlert(boolean hasManager) {
        PersonnelEmployeeDO employee = employee();
        employee.setDeptId(99L);
        if (hasManager) {
            employee.setSiteManagerUserId(12L);
            when(adminUserApi.getUser(12L)).thenReturn(new AdminUserRespDTO().setId(12L).setStatus(0));
        }
        employeeMapper.updateById(employee);
        when(permissionApi.getDeptDataPermission(11L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(Set.of(12L)));
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee.getId(), 7, true);

        var result = service.scanAndNotifyExpiringPermits();

        assertEquals(hasManager ? 1 : 0, result.sentOk());
        assertEquals(hasManager ? 1 : 0, result.alerts());
        assertEquals(0, result.failed());
        assertEquals(hasManager ? 7 : null, permitMapper.selectById(permit.getId()).getLastAlertThreshold());
        verify(notifyApi, never()).sendSingleMessageToAdmin(argThat(req -> req.getUserId().equals(11L)));
        if (hasManager) {
            verify(notifyApi).sendSingleMessageToAdmin(argThat(req -> req.getUserId().equals(12L)));
        }
    }

    @Test
    void managerRecipientsAreEnabledAndDeduplicatedWithHr() {
        PersonnelEmployeeDO employee = employee();
        employee.setSiteManagerUserId(11L);
        employeeMapper.updateById(employee);
        when(adminUserApi.getUser(11L)).thenReturn(new AdminUserRespDTO().setId(11L).setStatus(0));
        insertPermit(employee.getId(), 15, true);
        assertEquals(1, service.scanAndNotifyExpiringPermits().sentOk());
        PersonnelEmployeeDO other = employee();
        other.setSiteManagerUserId(12L);
        employeeMapper.updateById(other);
        when(adminUserApi.getUser(12L)).thenReturn(new AdminUserRespDTO().setId(12L).setStatus(1));
        insertPermit(other.getId(), 7, true);
        assertEquals(1, service.scanAndNotifyExpiringPermits().sentOk());
        verify(notifyApi, never()).sendSingleMessageToAdmin(argThat(req -> req.getUserId().equals(12L)));
    }

    @Test
    void tenantOneRunCannotReadOrRefreshOrNotifyTenantTwo() {
        PersonnelEmployeeVisaPermitDO own = insertPermit(employee().getId(), 7, true);
        TenantContextHolder.setTenantId(2L);
        PersonnelEmployeeVisaPermitDO foreign = insertPermit(employee().getId(), -1, true);
        TenantContextHolder.setTenantId(1L);
        assertEquals(1, service.scanAndNotifyExpiringPermits().sentOk());
        assertEquals("EXPIRING", permitMapper.selectById(own.getId()).getProcessStatus());
        assertEquals(List.of(own.getId()), service.getVisaPermitPage(new PersonnelVisaPermitPageReqVO())
                .getList().stream().map(PersonnelEmployeeVisaPermitDO::getId).toList());
        assertCode(VISA_PERMIT_NOT_EXISTS.getCode(), () -> service.promoteVisaPermit(foreign.getId()));
        TenantContextHolder.setTenantId(2L);
        assertEquals("VALID", permitMapper.selectById(foreign.getId()).getProcessStatus());
        assertNull(permitMapper.selectById(foreign.getId()).getLastAlertThreshold());
        verify(notifyApi, times(1)).sendSingleMessageToAdmin(any());
    }

    @Test
    void permitReadsAndScanRetainTenantFiltering() {
        PersonnelEmployeeDO employee = employee();
        insertPermit(employee.getId(), 7, true);
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(Set.of(99L)).setSelf(false));
        login();
        assertEquals(1, service.getVisaPermitListByEmployee(employee.getId()).size());
        assertEquals(1L, service.getVisaPermitPage(new PersonnelVisaPermitPageReqVO()).getTotal());
        assertEquals(1, service.scanAndNotifyExpiringPermits().sentOk());
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.createVisaPermit(request(employee.getId(), "ENTRY_VISA", 20, false)));
    }

    @Test
    void departmentScopeGuardsPermitWritesAndEmployeeLinkCannotChange() {
        PersonnelEmployeeDO owned = employee();
        owned.setSiteManagerUserId(7L);
        employeeMapper.updateById(owned);
        PersonnelEmployeeDO other = employee();
        other.setDeptId(99L);
        employeeMapper.updateById(other);
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setSelf(true).setDeptIds(Set.of(12L)));
        login();
        PersonnelVisaPermitSaveReqVO req = request(owned.getId(), "WORK_PERMIT", 30, false);
        Long id = service.createVisaPermit(req);
        req.setId(id);
        req.setEmployeeId(other.getId());
        assertCode(VISA_PERMIT_EMPLOYEE_IMMUTABLE.getCode(), () -> service.updateVisaPermit(req));
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.createVisaPermit(request(other.getId(), "WORK_PERMIT", 30, false)));
        req.setEmployeeId(owned.getId());
        service.updateVisaPermit(req);
        service.promoteVisaPermit(id);
        service.deleteVisaPermit(id);
        assertTrue(service.getVisaPermitListByEmployee(owned.getId()).isEmpty());
    }

    @Test
    void serviceValidatesEnumsAndLengthsAndRequiresTenantForScanning() {
        PersonnelVisaPermitSaveReqVO req = request(employee().getId(), "INVALID", 1, false);
        assertThrows(ConstraintViolationException.class, () -> service.createVisaPermit(req));
        req.setPermitCategory("WORK_PERMIT");
        req.setPermitNo(" ");
        assertThrows(ConstraintViolationException.class, () -> service.createVisaPermit(req));
        req.setPermitNo("P1");
        req.setEntryType("INVALID");
        assertThrows(ConstraintViolationException.class, () -> service.createVisaPermit(req));
        TenantContextHolder.clear();
        assertThrows(NullPointerException.class, () -> service.scanAndNotifyExpiringPermits());
    }

    @Test
    void responseMasksSnapshotAndSerializesSnowflakesAsStringsAndJobMatchesSeed() throws Exception {
        var mapper = JsonMapper.builder().addModule(new YudaoJacksonAutoConfiguration().timestampSupportModuleBean()).build();
        PersonnelVisaPermitRespVO response = new PersonnelVisaPermitRespVO();
        response.setId(9_007_199_254_740_992L);
        response.setEmployeeId(9_007_199_254_740_993L);
        response.setPassportNoSnapshot("AB123456");
        var json = mapper.readTree(mapper.writeValueAsString(response));
        assertTrue(json.get("id").isString());
        assertTrue(json.get("employeeId").isString());
        assertEquals("AB****56", json.get("passportNoSnapshot").asString());
        assertEquals("visaPermitExpiryAlertJob", VisaPermitExpiryAlertJob.class
                .getAnnotation(org.springframework.stereotype.Component.class).value());
        assertNotNull(VisaPermitExpiryAlertJob.class.getMethod("execute", String.class)
                .getAnnotation(cn.iocoder.yudao.framework.tenant.core.job.TenantJob.class));
    }

    private static void login() {
        TenantContextHolder.setTenantId(1L);
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue()),
                new org.springframework.mock.web.MockHttpServletRequest());
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Africa/Niamey"));
    }

    private PersonnelEmployeeDO employee() {
        PersonnelEmployeeDO employee = new PersonnelEmployeeDO();
        employee.setDeptId(12L);
        employee.setEnglishName("Test Employee");
        employee.setNationality("Chinese");
        employee.setPassportNo("PASS1234");
        // The schema's natural key is unique; individual fixtures need separate passport numbers.
        if (!employeeMapper.selectList().isEmpty()) {
            employee.setPassportNo(null);
        }
        employeeMapper.insert(employee);
        return employee;
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANCELLED", "APPLYING"})
    void scanLeavesCancelledAndApplyingCurrentPermitsAlone(String status) {
        PersonnelEmployeeDO employee = employee();
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee.getId(), 5, true);
        permitMapper.updateById(new PersonnelEmployeeVisaPermitDO().setId(permit.getId()).setProcessStatus(status));

        var result = service.scanAndNotifyExpiringPermits();

        assertEquals(status, permitMapper.selectById(permit.getId()).getProcessStatus());
        assertEquals(0, result.refreshed());
        assertEquals(0, result.sentOk());
        verify(notifyApi, never()).sendSingleMessageToAdmin(any());
    }

    @Test
    void expiryEditKeepsAnExplicitApplyingStatus() {
        PersonnelEmployeeDO employee = employee();
        Long id = service.createVisaPermit(request(employee.getId(), "WORK_PERMIT", 400, false));
        PersonnelVisaPermitSaveReqVO req = BeanUtils.toBean(permitMapper.selectById(id), PersonnelVisaPermitSaveReqVO.class);
        req.setProcessStatus("APPLYING");
        req.setExpiryDate(today().plusDays(700));

        service.updateVisaPermit(req);

        assertEquals("APPLYING", permitMapper.selectById(id).getProcessStatus());
    }

    @Test
    void updateClearsOptionalFieldsLeftEmpty() {
        PersonnelEmployeeDO employee = employee();
        PersonnelVisaPermitSaveReqVO create = request(employee.getId(), "WORK_PERMIT", 400, false);
        create.setRemarks("old remark");
        create.setAttachmentUrl("http://a");
        create.setIssueDate(today());
        Long id = service.createVisaPermit(create);
        PersonnelVisaPermitSaveReqVO req = BeanUtils.toBean(permitMapper.selectById(id), PersonnelVisaPermitSaveReqVO.class);
        req.setRemarks(null);
        req.setAttachmentUrl(null);
        req.setIssueDate(null);
        req.setPermitNo(null);

        service.updateVisaPermit(req);

        PersonnelEmployeeVisaPermitDO saved = permitMapper.selectById(id);
        assertNull(saved.getRemarks());
        assertNull(saved.getAttachmentUrl());
        assertNull(saved.getIssueDate());
        assertNull(saved.getPermitNo());
        assertEquals("Niger", saved.getIssuingCountry());
    }

    private PersonnelVisaPermitSaveReqVO request(Long employeeId, String category, int days, boolean current) {
        PersonnelVisaPermitSaveReqVO req = new PersonnelVisaPermitSaveReqVO();
        req.setEmployeeId(employeeId);
        req.setPermitCategory(category);
        req.setExpiryDate(today().plusDays(days));
        req.setIsCurrent(current);
        req.setProcessStatus("VALID");
        req.setPermitNo("PERMIT1");
        return req;
    }

    private PersonnelEmployeeVisaPermitDO insertPermit(Long employeeId, int days, boolean current) {
        PersonnelEmployeeVisaPermitDO permit = BeanUtils.toBean(request(employeeId, "WORK_PERMIT", days, current), PersonnelEmployeeVisaPermitDO.class);
        permit.setProcessStatus("VALID");
        DataPermissionUtils.executeIgnore(() -> permitMapper.insert(permit));
        return permit;
    }

    private void assertCode(Integer code, org.junit.jupiter.api.function.Executable action) {
        assertEquals(code, assertThrows(ServiceException.class, action).getCode());
    }

    @TestConfiguration(proxyBeanMethods = false)
    @org.springframework.context.annotation.EnableAspectJAutoProxy(proxyTargetClass = true)
    static class PermissionTestConfiguration {
        @Bean
        @Lazy(false)
        TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }

        @Bean
        @Lazy(false)
        DataPermissionRuleHandler permissionHandler(MybatisPlusInterceptor interceptor, PersonnelScopeResolver scopeResolver) {
            DataPermissionRuleHandler handler = new DataPermissionRuleHandler(new DataPermissionRuleFactoryImpl(
                    List.of(new PersonnelDataPermissionRule(scopeResolver))));
            MyBatisUtils.addInterceptor(interceptor, new DataPermissionInterceptor(handler), 0);
            return handler;
        }
    }
}
