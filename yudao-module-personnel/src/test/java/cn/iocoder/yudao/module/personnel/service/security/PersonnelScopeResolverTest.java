package cn.iocoder.yudao.module.personnel.service.security;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PersonnelScopeResolverTest extends BaseMockitoUnitTest {
    @InjectMocks private PersonnelScopeResolver resolver;
    @Mock private PermissionCommonApi permissionApi;
    @Mock private DeptApi deptApi;

    @ParameterizedTest
    @ValueSource(strings = {"personnel_admin", "personnel_plant1_maintainer", "personnel_plant2_maintainer",
            "personnel_niamey_maintainer", "personnel_area_chief_goumeri", "personnel_area_chief_sokor",
            "personnel_area_chief_jaouro", "personnel_area_chief_dibeilla", "personnel_area_chief_koulele", "personnel_area_chief_niamey", "personnel_dept_leader", "personnel_field_supervisor", "unknown"})
    void roleMatrixAndRequestCache(String role) {
        String userDept = role.endsWith("_maintainer") ? "101" : "102";
        LoginUser user = new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, userDept));
        when(permissionApi.hasAnyRoles(eq(7L), any(String.class))).thenAnswer(invocation -> role.equals(invocation.getArgument(1)));
        lenient().when(deptApi.getChildDeptList(101L)).thenReturn(List.of(new DeptRespDTO().setId(106L)));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            PersonnelScope scope = resolver.resolve();
            assertSame(scope, resolver.resolve());
            verify(permissionApi, times(1)).hasAnyRoles(7L, "personnel_admin");
            boolean admin = role.equals("personnel_admin");
            boolean plant1 = role.equals("personnel_plant1_maintainer");
            boolean plant2 = role.equals("personnel_plant2_maintainer");
            boolean niamey = role.equals("personnel_niamey_maintainer");
            assertEquals(admin || plant1 || plant2 || niamey || role.equals("personnel_dept_leader"), scope.canExport());
            assertEquals(admin || plant1, scope.canWrite(106L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertEquals(admin || plant2, scope.canWrite(106L, "PLANT_2", "Koulele", "OWN_DIRECT"));
            assertEquals(admin || niamey, scope.canWrite(106L, null, "Niamey", "OWN_DIRECT"));
            assertEquals(admin, scope.canWrite(106L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            assertEquals(admin || plant1 || plant2 || role.equals("personnel_area_chief_goumeri"),
                    scope.canRead(106L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            if (role.startsWith("personnel_area_chief_")) {
                String assignedArea = PersonnelScopeResolver.AREAS.stream()
                        .filter(area -> role.endsWith(area.toLowerCase(java.util.Locale.ROOT))).findFirst().orElseThrow();
                assertTrue(scope.canRead(102L, null, assignedArea, "PURE_CONTRACTOR"));
                assertFalse(scope.canRead(102L, null, "Unknown", "OWN_DIRECT"));
            }
            if (role.equals("personnel_dept_leader")) {
                assertTrue(scope.canRead(102L, null, "Niamey", "DEPT_MANAGED_CONTRACTOR"));
                assertTrue(scope.canRead(102L, null, "Niamey", "PURE_CONTRACTOR"));
                assertFalse(scope.canRead(118L, null, "Niamey", "OWN_DIRECT"));
            }
            if (role.equals("personnel_field_supervisor")) {
                assertTrue(scope.canRead(102L, null, "Niamey", "PURE_CONTRACTOR"));
            }
            if (plant1 || plant2 || niamey) {
                assertFalse(scope.canWrite(102L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
                assertFalse(scope.canWrite(106L, "PLANT_1", "Goumeri", null));
                assertFalse(scope.canWrite(106L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            }
        }
    }

    @Test
    void hrCanDemobilizeExportEditButCannotDeleteWhilePlantMaintainerCanDeleteOwnScopeButCannotDemobilize() {
        LoginUser hrUser = new LoginUser().setId(8L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.hasAnyRoles(eq(8L), any(String.class))).thenAnswer(invocation ->
                "personnel_hr".equals(invocation.getArgument(1)));
        LoginUser plant1User = new LoginUser().setId(9L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, "101"));
        when(permissionApi.hasAnyRoles(eq(9L), any(String.class))).thenAnswer(invocation ->
                "personnel_plant1_maintainer".equals(invocation.getArgument(1)));
        lenient().when(deptApi.getChildDeptList(101L)).thenReturn(List.of(new DeptRespDTO().setId(106L)));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            PersonnelAccessGuard guard = new PersonnelAccessGuard();
            org.springframework.test.util.ReflectionTestUtils.setField(guard, "scopeResolver", resolver);

            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(hrUser);
            PersonnelScope hrScope = resolver.resolve();
            assertFalse(hrScope.admin());
            assertTrue(hrScope.canExport());
            assertTrue(hrScope.canDemobilize());
            assertFalse(hrScope.canDelete());
            assertTrue(hrScope.canWrite(102L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            assertDoesNotThrow(guard::assertCanDemobilizeEmployee);
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, guard::assertCanDeleteEmployee);

            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(plant1User);
            PersonnelScope plant1Scope = resolver.resolve();
            assertFalse(plant1Scope.admin());
            assertFalse(plant1Scope.canDemobilize());
            assertTrue(plant1Scope.canDelete());
            assertTrue(plant1Scope.canWrite(106L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertFalse(plant1Scope.canWrite(106L, "PLANT_2", "Koulele", "OWN_DIRECT"));
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, guard::assertCanDemobilizeEmployee);
            assertDoesNotThrow(() -> guard.assertCanDeleteEmployee());
            assertDoesNotThrow(() -> guard.assertCanDeleteEmployee(106L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> guard.assertCanDeleteEmployee(106L, "PLANT_2", "Koulele", "OWN_DIRECT"));
        }
    }

    @Test
    void dualRoleHrAndPlantMaintainerCannotDeleteOutsideMaintainerScopeAndHrObservesTimeline() {
        LoginUser dualUser = new LoginUser().setId(11L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, "101"));
        when(permissionApi.hasAnyRoles(eq(11L), any(String.class))).thenAnswer(invocation ->
                List.of("personnel_hr", "personnel_plant1_maintainer").contains(invocation.getArgument(1)));
        when(deptApi.getChildDeptList(101L)).thenReturn(List.of(new DeptRespDTO().setId(106L)));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            PersonnelAccessGuard guard = new PersonnelAccessGuard();
            org.springframework.test.util.ReflectionTestUtils.setField(guard, "scopeResolver", resolver);
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(dualUser);
            PersonnelScope scope = resolver.resolve();
            assertTrue(scope.canDemobilize());
            assertTrue(scope.canDelete());
            assertTrue(scope.readScope().stream().anyMatch(PersonnelScope.Scope::timelineObserver));
            assertTrue(scope.canWrite(102L, "PLANT_2", "Koulele", "PURE_CONTRACTOR"));
            assertTrue(scope.canDelete(106L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertFalse(scope.canDelete(106L, "PLANT_2", "Koulele", "OWN_DIRECT"));
            assertFalse(scope.canDelete(102L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            assertDoesNotThrow(() -> guard.assertCanDeleteEmployee(106L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> guard.assertCanDeleteEmployee(106L, "PLANT_2", "Koulele", "OWN_DIRECT"));
        }
    }

    @Test
    void superAdminHasFullPersonnelAccessWithoutPersonnelAdminRole() {
        LoginUser user = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.hasAnyRoles(eq(1L), any(String.class))).thenAnswer(invocation ->
                "super_admin".equals(invocation.getArgument(1)));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            PersonnelScope scope = resolver.resolve();
            assertTrue(scope.admin());
            assertFalse(scope.supervisorDeny());
            assertTrue(scope.canExport());
            assertTrue(scope.canRead(102L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            assertTrue(scope.canWrite(106L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertTrue(scope.canWrite(102L, null, "Niamey", "PURE_CONTRACTOR"));
            PersonnelAccessGuard guard = new PersonnelAccessGuard();
            org.springframework.test.util.ReflectionTestUtils.setField(guard, "scopeResolver", resolver);
            assertDoesNotThrow(guard::assertCanExport);
            assertDoesNotThrow(() -> guard.assertCanDeleteEmployee());
            assertDoesNotThrow(() -> guard.assertCanDeleteEmployee(102L, null, "Niamey", "PURE_CONTRACTOR"));
            assertDoesNotThrow(guard::assertCanForceCancel);
            assertDoesNotThrow(() -> guard.assertCanHandleTransfer(102L, null, "Niamey", "PURE_CONTRACTOR"));
        }
    }

    @Test
    void supervisorDeniesAdminWritesExportsAndForceCancel() {
        LoginUser user = new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.hasAnyRoles(eq(7L), any(String.class))).thenAnswer(invocation ->
                List.of("personnel_admin", "personnel_field_supervisor").contains(invocation.getArgument(1)));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            PersonnelScope scope = resolver.resolve();
            assertTrue(scope.supervisorDeny());
            assertTrue(scope.canRead(102L, null, "Niamey", "PURE_CONTRACTOR"));
            assertFalse(scope.canWrite(102L, null, "Niamey", "OWN_DIRECT"));
            assertFalse(scope.canExport());
            PersonnelAccessGuard guard = new PersonnelAccessGuard();
            org.springframework.test.util.ReflectionTestUtils.setField(guard, "scopeResolver", resolver);
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, guard::assertCanExport);
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, guard::assertCanForceCancel);
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> guard.assertCanHandleTransfer(102L, null, "Niamey", "OWN_DIRECT"));
        }
    }

    @Test
    void supervisorAssignedDepartmentsIncludeChildrenAndPureContractors() {
        LoginUser user = new LoginUser().setId(7L).setTenantId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.hasAnyRoles(eq(7L), any(String.class))).thenAnswer(invocation ->
                "personnel_field_supervisor".equals(invocation.getArgument(1)));
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(
                new cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO().setDeptIds(java.util.Set.of(102L)));
        when(deptApi.getChildDeptList(102L)).thenReturn(List.of(new DeptRespDTO().setId(50120L)));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            PersonnelScope scope = resolver.resolve();
            assertTrue(scope.canRead(102L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            assertTrue(scope.canRead(50120L, null, "Niamey", "OWN_DIRECT"));
            assertFalse(scope.canRead(106L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertFalse(scope.canExport());
            assertTrue(scope.writeScope().isEmpty());
        }
    }

    @Test
    void newLoginContextRefreshesRoleScope() {
        when(permissionApi.hasAnyRoles(eq(7L), any(String.class))).thenReturn(false);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(
                    new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue()));
            assertTrue(resolver.resolve().readScope().isEmpty());
            when(permissionApi.hasAnyRoles(7L, "personnel_admin")).thenReturn(true);
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(
                    new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue()));
            assertTrue(resolver.resolve().admin());
        }
    }

    @Test
    void missingLoginFailsClosed() {
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(null);
            assertSame(PersonnelScope.NONE, resolver.resolve());
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(new LoginUser().setUserType(UserTypeEnum.ADMIN.getValue()));
            assertSame(PersonnelScope.NONE, resolver.resolve());
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(new LoginUser().setId(7L).setUserType(UserTypeEnum.MEMBER.getValue()));
            assertSame(PersonnelScope.NONE, resolver.resolve());
            verifyNoInteractions(permissionApi, deptApi);
        }
    }

    @Test
    void invalidDeptInfoAndNullDeptResponsesFailSafely() {
        LoginUser user = new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, "not-a-number"));
        when(permissionApi.hasAnyRoles(eq(7L), any(String.class))).thenAnswer(invocation ->
                List.of("personnel_plant1_maintainer", "personnel_field_supervisor").contains(invocation.getArgument(1)));
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(
                new cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO().setDeptIds(null));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            PersonnelScope scope = resolver.resolve();
            assertFalse(scope.canRead(101L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertFalse(scope.canRead(102L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertTrue(scope.writeScope().isEmpty());
            assertFalse(scope.canExport());
        }
    }

    @Test
    void maintainersBindToOwnDepartmentAndContractorMaintainerIncludesPureContractors() {
        LoginUser pipelinePlant1 = new LoginUser().setId(21L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, "102"));
        LoginUser campNiamey = new LoginUser().setId(22L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, "118"));
        LoginUser contractorPlant2 = new LoginUser().setId(23L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, "123"));
        LoginUser rootMaintainer = new LoginUser().setId(24L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, "100"));

        when(permissionApi.hasAnyRoles(eq(21L), any(String.class))).thenAnswer(inv -> "personnel_plant1_maintainer".equals(inv.getArgument(1)));
        when(permissionApi.hasAnyRoles(eq(22L), any(String.class))).thenAnswer(inv -> "personnel_niamey_maintainer".equals(inv.getArgument(1)));
        when(permissionApi.hasAnyRoles(eq(23L), any(String.class))).thenAnswer(inv -> "personnel_plant2_maintainer".equals(inv.getArgument(1)));
        when(permissionApi.hasAnyRoles(eq(24L), any(String.class))).thenAnswer(inv -> "personnel_plant1_maintainer".equals(inv.getArgument(1)));
        lenient().when(deptApi.getChildDeptList(anyLong())).thenReturn(List.of());
        lenient().when(deptApi.getParentDeptList(anyLong())).thenReturn(List.of());

        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(pipelinePlant1);
            PersonnelScope s1 = resolver.resolve();
            assertTrue(s1.canRead(102L, "PLANT_2", "Koulele", "OWN_DIRECT"));
            assertTrue(s1.canWrite(102L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertTrue(s1.canDelete(102L, "PLANT_1", "Sokor", "DEPT_MANAGED_CONTRACTOR"));
            assertFalse(s1.canWrite(102L, "PLANT_2", "Dibeilla", "OWN_DIRECT"));
            assertFalse(s1.canWrite(101L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertFalse(s1.canWrite(102L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));

            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(campNiamey);
            PersonnelScope s2 = resolver.resolve();
            assertTrue(s2.canRead(118L, null, "Niamey", "OWN_DIRECT"));
            assertTrue(s2.canWrite(118L, null, "Niamey", "OWN_DIRECT"));
            assertFalse(s2.canRead(118L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertFalse(s2.canWrite(101L, null, "Niamey", "OWN_DIRECT"));

            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(contractorPlant2);
            PersonnelScope s3 = resolver.resolve();
            assertTrue(s3.canRead(123L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            assertTrue(s3.canWrite(123L, "PLANT_2", "Dibeilla", "PURE_CONTRACTOR"));
            assertTrue(s3.canDelete(123L, "PLANT_2", "Koulele", "PURE_CONTRACTOR"));
            assertFalse(s3.canWrite(123L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            assertFalse(s3.canWrite(102L, "PLANT_2", "Koulele", "PURE_CONTRACTOR"));

            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(rootMaintainer);
            PersonnelScope s4 = resolver.resolve();
            assertTrue(s4.readScope().isEmpty());
            assertTrue(s4.writeScope().isEmpty());
            assertFalse(s4.canExport());
        }
    }

    @Test
    void nonMaintainersSkipMaintainerDeptQueriesAndLeaderQueriesChildTreeOnce() {
        LoginUser admin = new LoginUser().setId(31L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, "103"));
        LoginUser leader = new LoginUser().setId(32L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, "102"));
        when(permissionApi.hasAnyRoles(eq(31L), any(String.class))).thenAnswer(inv -> "personnel_admin".equals(inv.getArgument(1)));
        when(permissionApi.hasAnyRoles(eq(32L), any(String.class))).thenAnswer(inv -> "personnel_dept_leader".equals(inv.getArgument(1)));
        when(deptApi.getChildDeptList(102L)).thenReturn(List.of());
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(admin);
            resolver.resolve();
            verify(deptApi, never()).getChildDeptList(103L);
            verify(deptApi, never()).getParentDeptList(anyLong());

            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(leader);
            resolver.resolve();
            verify(deptApi, times(1)).getChildDeptList(102L);
            verify(deptApi, never()).getParentDeptList(anyLong());
        }
    }
}
