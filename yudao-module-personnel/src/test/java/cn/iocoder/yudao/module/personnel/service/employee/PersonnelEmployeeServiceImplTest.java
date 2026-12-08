package cn.iocoder.yudao.module.personnel.service.employee;

import cn.iocoder.yudao.module.personnel.PersonnelV2TestSupport;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScope;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PersonnelEmployeeServiceImplTest extends PersonnelV2TestSupport {
    @Test
    void canonicalCreateAndDuplicateNumber() {
        var req = request(" e-1 "); req.setCompany("CPDGE"); req.setNationality("中国(Chinese)");
        var saved = employeeMapper.selectById(service.createEmployee(req));
        assertEquals("E1", saved.getEmployeeNo()); assertEquals("Chinese", saved.getNationality());
        assertEquals("CPTDC", saved.getCompany()); assertEquals("+22712345678", saved.getPhoneNo());
        assertEquals("PLANT_1", saved.getPlant()); assertEquals("ACTIVE", saved.getEmploymentStatus());
        assertServiceException(() -> service.createEmployee(req), EMPLOYEE_NO_DUPLICATE);
    }

    @Test
    void updateStaticFieldsDuringPendingButRejectLocationAndAreaAndNumber() {
        var old = insert("E1"); pending(old);
        var req = BeanUtils.toBean(old, PersonnelEmployeeUpdateReqVO.class);
        req.setPhoneNo("87654321"); req.setDutyStatus("ON_LEAVE");
        service.updateEmployee(req);
        assertEquals("+22787654321", employeeMapper.selectById(old.getId()).getPhoneNo());
        req.setWorkLocation("Office"); // a valid location in the mock topology
        assertServiceException(() -> service.updateEmployee(req), EMPLOYEE_HAS_PENDING_TRANSFER);
        req.setWorkLocation("CPF"); req.setArea("Sokor");
        assertServiceException(() -> service.updateEmployee(req), EMPLOYEE_AREA_DIRECT_EDIT_FORBIDDEN);
        req.setArea("Goumeri"); req.setEmployeeNo("E2");
        assertServiceException(() -> service.updateEmployee(req), EMPLOYEE_NO_IMMUTABLE);
    }

    @Test
    void bothStoredAndTargetScopesAreRequired() {
        var old = insert("E1");
        var req = BeanUtils.toBean(old, PersonnelEmployeeUpdateReqVO.class);
        scope(false, Set.of(50103L), Set.of("PLANT_2"), false);
        assertServiceException(() -> service.updateEmployee(req), EMPLOYEE_WRITE_OUT_OF_SCOPE);
        scope(false, Set.of(50103L), Set.of("PLANT_1"), false);
        req.setDeptId(50104L);
        assertServiceException(() -> service.updateEmployee(req), EMPLOYEE_WRITE_OUT_OF_SCOPE);
        assertEquals(50103L, employeeMapper.selectById(old.getId()).getDeptId());
    }

    @Test
    void demobilizeDisablesAccountAndDefaultPageExcludesEmployee() {
        var old = insert("E1"); old.setUserId(99L); employeeMapper.updateById(old);
        service.demobilizeEmployee(old.getId());
        verify(adminUserApi).disableUserAndRevokeTokens(99L);
        var req = new PersonnelEmployeePageReqVO();
        assertEquals(0, service.getEmployeePage(req).getTotal());
        req.setIncludeDemobilized(true);
        assertEquals(1, service.getEmployeePage(req).getTotal());
        service.reactivateEmployee(old.getId());
        assertEquals("ACTIVE", employeeMapper.selectById(old.getId()).getEmploymentStatus());
    }

    @Test
    void pendingBlocksDemobilizeDeleteAndReactivate() {
        var old = insert("E1"); pending(old);
        assertServiceException(() -> service.demobilizeEmployee(old.getId()), EMPLOYEE_HAS_PENDING_TRANSFER);
        assertServiceException(() -> service.deleteEmployee(old.getId()), EMPLOYEE_HAS_PENDING_TRANSFER);
        assertServiceException(() -> service.reactivateEmployee(old.getId()), EMPLOYEE_HAS_PENDING_TRANSFER);
        verifyNoInteractions(adminUserApi);
    }

    @Test
    void deleteRequiresAdministratorAndHidesDeletedRowsFromSummary() {
        var old = insert("E1");
        scope(false, Set.of(50103L), Set.of("PLANT_1"), false);
        assertServiceException(() -> service.deleteEmployee(old.getId()), EMPLOYEE_WRITE_ACCESS_DENIED);
        scope(true, Set.of(), Set.of(), false);
        service.deleteEmployee(old.getId());
        assertServiceException(() -> service.getEmployee(old.getId()), EMPLOYEE_NOT_EXISTS);
        assertEquals(0, service.getSummary(null, null, null).getTotalActiveCount());
    }

    @Test
    void summaryIsAnAggregateWithFourDutyStatesAndPendingCounts() {
        var first = insert("E1"); pending(first);
        var second = insert("E2"); second.setArea("Niamey"); second.setDutyStatus("ON_LEAVE");
        employeeMapper.updateById(second);
        var third = insert("E3"); third.setDutyStatus("ON_DUTY_NIGHT"); employeeMapper.updateById(third);
        var fourth = insert("E4"); fourth.setDutyStatus("ON_HOLD"); employeeMapper.updateById(fourth);
        var summary = service.getSummary(null, null, null);
        assertEquals(4, summary.getTotalActiveCount()); assertEquals(2, summary.getOnDutyCount());
        assertEquals(1, summary.getPendingTransferCount()); assertEquals(1, summary.getOverdueTransferCount());
        assertEquals(2, summary.getAreas().size());
        assertEquals(3, service.getSummary(null, null, "Goumeri").getTotalActiveCount());
        assertEquals(0, service.getSummary(999L, null, null).getTotalActiveCount());
    }

    @Test
    void scopedReadsAndSummaryFailClosedAndIgnoreDoesNotBypassTenant() {
        var old = insert("E1");
        when(scopeResolver.resolve()).thenReturn(PersonnelScope.NONE);
        assertEquals(0, service.getEmployeePage(new PersonnelEmployeePageReqVO()).getTotal());
        assertEquals(0, service.getSummary(null, null, null).getTotalActiveCount());
        assertServiceException(() -> service.getEmployee(old.getId()), EMPLOYEE_NOT_EXISTS);
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(2L);
        assertNull(DataPermissionUtils.executeIgnore(() -> employeeMapper.selectById(old.getId())));
    }

    @Test
    void pageCalculatesAgeVacationAndPendingWithSqlFiltering() {
        var old = insert("E1"); old.setShiftArrivalDate(LocalDate.of(2026, 10, 8)); employeeMapper.updateById(old); pending(old);
        var req = new PersonnelEmployeePageReqVO(); req.setVacationAlertOnly(true); req.setMinAge(50); req.setMaxAge(55);
        var page = service.getEmployeePage(req);
        assertEquals(1, page.getTotal());
        var row = page.getList().getFirst();
        assertEquals(52, row.getAge()); assertTrue(row.isHasPendingTransfer());
        assertEquals(TODAY, row.getExpectedVacationDate()); assertEquals("WARNING", row.getVacationAlertLevel());
        old.setShiftArrivalDate(LocalDate.of(2026, 10, 7)); employeeMapper.updateById(old);
        assertEquals("OVERDUE", service.getEmployee(old.getId()).getVacationAlertLevel());
        old.setDutyStatus("ON_LEAVE"); employeeMapper.updateById(old);
        assertEquals(0, service.getEmployeePage(req).getTotal());
        assertNull(service.getEmployee(old.getId()).getExpectedVacationDate());
        assertEquals("NORMAL", service.getEmployee(old.getId()).getVacationAlertLevel());
        req.setVacationAlertOnly(false); req.setMinAge(53);
        assertEquals(0, service.getEmployeePage(req).getTotal());
    }

    @Test
    void vacationAlertOnlyFilterMatchesTheRowLevelAtChineseMonthEnds() {
        // R1 finding D: SQL cutoff (today-2m+7d) 与行级 plusMonths 规则不重合
        when(clock.today()).thenReturn(LocalDate.of(2027, 2, 21));
        var warning = insert("E1");
        warning.setShiftArrivalDate(LocalDate.of(2026, 12, 31)); employeeMapper.updateById(warning);
        var normal = insert("E2");
        normal.setShiftArrivalDate(LocalDate.of(2027, 3, 6)); employeeMapper.updateById(normal);
        var req = new PersonnelEmployeePageReqVO(); req.setVacationAlertOnly(true);
        var page = service.getEmployeePage(req);
        assertEquals("WARNING", service.getEmployee(warning.getId()).getVacationAlertLevel());
        assertEquals("NORMAL", service.getEmployee(normal.getId()).getVacationAlertLevel());
        // 12-31 + 2 个月 = 02-28 = today+7：行级 WARNING，必须出现在筛选结果里
        assertEquals(1, page.getTotal());
        assertEquals(warning.getId(), page.getList().getFirst().getId());
        // 行级 NORMAL 的 03-06 行不得靠错误的 cutoff 混进筛选结果
        assertFalse(page.getList().stream().anyMatch(row -> row.getId().equals(normal.getId())));
    }

    @Test
    void summaryCountsFollowTransferVisibilityNotTheRosterFilter() {
        // R1 finding G：转入方的 PENDING 动迁必须计入目标片区/厂区过滤，且只读角色拿不到计数
        var employee = insert("E1");
        employee.setDeptId(50108L); employeeMapper.updateById(employee);
        var row = pending(employee); // targetArea=Niamey, createTime=now-49h, initiator=7L
        // Niamey 维护人：员工仍在 Goumeri，但转入 Niamey 的单据要计入其待确认/滞留计数
        var niameyRead = new PersonnelScope.Scope(Set.of(50108L), Set.of(), Set.of("Niamey"), true);
        var niameyWrite = new PersonnelScope.Scope(Set.of(50108L), Set.of(), Set.of("Niamey"), true);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(niameyRead), List.of(niameyWrite), true, false, false));
        assertEquals(1, service.getSummary(null, null, null).getPendingTransferCount());
        assertEquals(1, service.getSummary(null, null, null).getOverdueTransferCount());
        // 管理员按目标片区过滤时同样计入转入单
        scope(true, Set.of(), Set.of(), false);
        assertEquals(1, service.getSummary(null, null, "Niamey").getPendingTransferCount());
        // 片长只读角色（矩阵只允许看 ACCEPTED 时间线）不得拿到 PENDING 计数
        var chief = new PersonnelScope.Scope(Set.of(), Set.of(), Set.of("Goumeri"), false);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(chief), List.of(), false, false, false));
        assertEquals(0, service.getSummary(null, null, null).getPendingTransferCount());
        assertEquals(0, service.getSummary(null, null, null).getOverdueTransferCount());
    }

    @Test
    void summaryPlantFilterCountsTransfersTargetingThatPlant() {
        var employee = insert("E1");
        var row = new cn.iocoder.yudao.module.personnel.dal.dataobject.transfer.PersonnelTransferDO();
        row.setBatchNo("B1"); row.setEmployeeId(employee.getId()); row.setEmployeeNo(employee.getEmployeeNo());
        row.setEmployeeName(employee.getEnglishName());
        row.setSourceArea("Niamey"); row.setSourceWorkLocation("Office"); // source 侧无厂区
        row.setTargetArea("Koulele"); row.setTargetPlant("PLANT_2"); row.setTargetWorkLocation("Koulele-CPF");
        row.setReason("Rotation"); row.setStatus("PENDING");
        row.setInitiatorUserId(8L); row.setCreateTime(clock.now().minusHours(49));
        transferMapper.insert(row);
        scope(true, Set.of(), Set.of(), false);
        assertEquals(1, service.getSummary(null, "PLANT_2", null).getPendingTransferCount());
        assertEquals(0, service.getSummary(null, "PLANT_1", null).getPendingTransferCount());
    }

    @Test
    void summaryTreatsBlankPlantAndAreaFiltersAsAbsent() {
        // R2-A: roster page sends plant=&area= when filters are empty; blank must not filter out pending/overdue transfers
        var employee = insert("E1");
        pending(employee);
        var empty = service.getSummary(null, "", "");
        assertEquals(1, empty.getTotalActiveCount());
        assertEquals(1, empty.getPendingTransferCount());
        assertEquals(1, empty.getOverdueTransferCount());
        var spaces = service.getSummary(null, "   ", "   ");
        assertEquals(1, spaces.getPendingTransferCount());
        assertEquals(1, spaces.getOverdueTransferCount());
    }

    @Test
    void departmentFilterExpandsChildrenAndResponseUsesParentDepartmentAndSection() {
        var old = insert("E1"); old.setDeptId(50108L); employeeMapper.updateById(old);
        when(deptApi.getChildDeptList(50102L)).thenReturn(List.of(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50108L)));
        when(deptApi.getDept(50108L)).thenReturn(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50108L).setName("运行路"));
        when(deptApi.getParentDeptList(50108L)).thenReturn(List.of(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50102L).setName("生产部")));
        var req = new PersonnelEmployeePageReqVO(); req.setDeptId(50102L);
        var row = service.getEmployeePage(req).getList().getFirst();
        assertEquals("生产部", row.getDepartmentName()); assertEquals("运行路", row.getSectionName());
        assertEquals(old.getPassportNo(), row.getPassportNo());
    }

    @Test
    void formUpdateWithoutSectionKeepsTheStoredSection() {
        var req = request("E1"); req.setDeptId(50108L); req.setPosition("Supervisor");
        Long id = service.createEmployee(req);
        assertEquals(50108L, employeeMapper.selectById(id).getDeptId());

        var update = BeanUtils.toBean(employeeMapper.selectById(id), PersonnelEmployeeUpdateReqVO.class);
        update.setDeptId(50102L); // the form submitted 生产部 without picking a Section
        service.updateEmployee(update);
        assertEquals(50108L, employeeMapper.selectById(id).getDeptId());
    }

    @Test
    void duplicateKeyRaceOnCreateMapsToEmployeeNoDuplicate() {
        var mapper = mock(PersonnelEmployeeMapper.class);
        when(mapper.selectListByEmployeeNos(any())).thenReturn(List.of());
        when(mapper.insert(any(PersonnelEmployeeDO.class)))
                .thenThrow(new org.springframework.dao.DuplicateKeyException("uk_pe_employee_no"));
        ReflectionTestUtils.setField(service, "employeeMapper", mapper);
        try {
            assertServiceException(() -> service.createEmployee(request("E1")), EMPLOYEE_NO_DUPLICATE);
        } finally {
            ReflectionTestUtils.setField(service, "employeeMapper", employeeMapper);
        }
    }

    @Test
    void futureBirthAndMissingChineseNameAreRejected() {
        var req = request("E1"); req.setBirthDate(TODAY.plusDays(1));
        assertEquals(400, assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.createEmployee(req)).getCode());
        req.setBirthDate(TODAY); req.setChineseName(null);
        assertThrows(jakarta.validation.ConstraintViolationException.class, () -> service.createEmployee(req));
    }

    @Test
    void niameyDerivesNullPlantAndSupervisorCannotWrite() {
        var req = request("E1"); req.setArea("Niamey");
        assertNull(employeeMapper.selectById(service.createEmployee(req)).getPlant());
        scope(true, Set.of(), Set.of(), true);
        assertServiceException(() -> service.createEmployee(request("E2")), EMPLOYEE_WRITE_ACCESS_DENIED);
    }
    @Test
    void createRejectsCompanyRootAndDepartmentsOutsideThePersonnelTree() {
        when(deptApi.getDept(50101L)).thenReturn(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO()
                .setId(50101L).setName("尼日尔公司").setParentId(0L));
        var req = request("E1"); req.setDeptId(50101L);
        assertEquals(400, assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.createEmployee(req)).getCode());
        assertTrue(employeeMapper.selectList().isEmpty());
    }

    @Test
    void updateClearsNullableOptionalFields() {
        var req = request("E100");
        req.setNationality("Nigerien");
        req.setPostId(12L);
        req.setChineseName("旧中文名");
        req.setBloodType("A");
        req.setPassportEndDate(LocalDate.of(2030, 1, 1));
        req.setContractNo("C-001");
        req.setSiteManager("Mgr");
        req.setShiftArrivalDate(LocalDate.of(2026, 10, 1));
        req.setVacationDate(LocalDate.of(2026, 12, 1));
        req.setRemarks("old remark");
        Long id = service.createEmployee(req);

        var old = employeeMapper.selectById(id);
        old.setUserId(88L);
        employeeMapper.updateById(old);

        var upd = BeanUtils.toBean(old, PersonnelEmployeeUpdateReqVO.class);
        upd.setPostId(null);
        upd.setChineseName(null);
        upd.setBloodType(null);
        upd.setPassportEndDate(null);
        upd.setContractNo(null);
        upd.setSiteManager(null);
        upd.setShiftArrivalDate(null);
        upd.setVacationDate(null);
        upd.setRemarks(null);
        service.updateEmployee(upd);

        var after = employeeMapper.selectById(id);
        assertNull(after.getPostId());
        assertNull(after.getChineseName());
        assertNull(after.getBloodType());
        assertNull(after.getPassportEndDate());
        assertNull(after.getContractNo());
        assertNull(after.getSiteManager());
        assertNull(after.getShiftArrivalDate());
        assertNull(after.getVacationDate());
        assertNull(after.getRemarks());
        assertEquals(88L, after.getUserId());
        assertEquals("ACTIVE", after.getEmploymentStatus());
    }

    @Test
    void demobilizeAndReactivateAdvanceUpdaterAndUpdateTime() {
        var emp = insert("E200");
        LocalDateTime oldTime = LocalDateTime.of(2025, 1, 1, 0, 0);
        jdbc.update("UPDATE personnel_employee SET updater = '999', update_time = ? WHERE id = ?", oldTime, emp.getId());

        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(77L).setUserType(UserTypeEnum.ADMIN.getValue()), new MockHttpServletRequest());
        when(permissionApi.hasAnyPermissions(eq(77L), any(String.class))).thenReturn(true);
        service.demobilizeEmployee(emp.getId());
        var afterDemob = employeeMapper.selectById(emp.getId());
        assertEquals("DEMOBILIZED", afterDemob.getEmploymentStatus());
        assertEquals("77", afterDemob.getUpdater());
        assertTrue(afterDemob.getUpdateTime().isAfter(oldTime));

        LocalDateTime secondOldTime = LocalDateTime.of(2025, 1, 2, 0, 0);
        jdbc.update("UPDATE personnel_employee SET updater = '888', update_time = ? WHERE id = ?", secondOldTime, emp.getId());
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(78L).setUserType(UserTypeEnum.ADMIN.getValue()), new MockHttpServletRequest());
        when(permissionApi.hasAnyPermissions(eq(78L), any(String.class))).thenReturn(true);
        service.reactivateEmployee(emp.getId());
        var afterReactivate = employeeMapper.selectById(emp.getId());
        assertEquals("ACTIVE", afterReactivate.getEmploymentStatus());
        assertEquals("78", afterReactivate.getUpdater());
        assertTrue(afterReactivate.getUpdateTime().isAfter(secondOldTime));
    }

}
