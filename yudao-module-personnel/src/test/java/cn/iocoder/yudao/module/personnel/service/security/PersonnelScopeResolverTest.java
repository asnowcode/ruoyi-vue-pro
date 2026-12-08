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
        LoginUser user = new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(Map.of(LoginUser.INFO_KEY_DEPT_ID, "50103"));
        when(permissionApi.hasAnyRoles(eq(7L), any(String.class))).thenAnswer(invocation -> role.equals(invocation.getArgument(1)));
        lenient().when(deptApi.getChildDeptList(50102L)).thenReturn(List.of(new DeptRespDTO().setId(50108L)));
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
            assertEquals(admin || plant1, scope.canWrite(50108L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertEquals(admin || plant2, scope.canWrite(50108L, "PLANT_2", "Koulele", "OWN_DIRECT"));
            assertEquals(admin || niamey, scope.canWrite(50108L, null, "Niamey", "OWN_DIRECT"));
            assertEquals(admin, scope.canWrite(50108L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            assertEquals(admin || plant1 || plant2 || role.equals("personnel_area_chief_goumeri"),
                    scope.canRead(50108L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            if (role.startsWith("personnel_area_chief_")) {
                String assignedArea = PersonnelScopeResolver.AREAS.stream()
                        .filter(area -> role.endsWith(area.toLowerCase(java.util.Locale.ROOT))).findFirst().orElseThrow();
                assertTrue(scope.canRead(50103L, null, assignedArea, "PURE_CONTRACTOR"));
                assertFalse(scope.canRead(50103L, null, "Unknown", "OWN_DIRECT"));
            }
            if (role.equals("personnel_dept_leader")) {
                assertTrue(scope.canRead(50103L, null, "Niamey", "DEPT_MANAGED_CONTRACTOR"));
                assertFalse(scope.canRead(50103L, null, "Niamey", "PURE_CONTRACTOR"));
                assertFalse(scope.canRead(50104L, null, "Niamey", "OWN_DIRECT"));
            }
            if (role.equals("personnel_field_supervisor")) {
                assertTrue(scope.canRead(50103L, null, "Niamey", "PURE_CONTRACTOR"));
            }
            if (plant1 || plant2 || niamey) {
                assertFalse(scope.canWrite(50103L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
                assertFalse(scope.canWrite(50108L, "PLANT_1", "Goumeri", null));
                assertFalse(scope.canWrite(50108L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            }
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
            assertTrue(scope.canRead(50103L, null, "Niamey", "PURE_CONTRACTOR"));
            assertFalse(scope.canWrite(50103L, null, "Niamey", "OWN_DIRECT"));
            assertFalse(scope.canExport());
            PersonnelAccessGuard guard = new PersonnelAccessGuard();
            org.springframework.test.util.ReflectionTestUtils.setField(guard, "scopeResolver", resolver);
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, guard::assertCanExport);
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, guard::assertCanForceCancel);
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> guard.assertCanHandleTransfer(50103L, null, "Niamey", "OWN_DIRECT"));
        }
    }

    @Test
    void supervisorAssignedDepartmentsIncludeChildrenAndPureContractors() {
        LoginUser user = new LoginUser().setId(7L).setTenantId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.hasAnyRoles(eq(7L), any(String.class))).thenAnswer(invocation ->
                "personnel_field_supervisor".equals(invocation.getArgument(1)));
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(
                new cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO().setDeptIds(java.util.Set.of(50103L)));
        when(deptApi.getChildDeptList(50103L)).thenReturn(List.of(new DeptRespDTO().setId(50120L)));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            PersonnelScope scope = resolver.resolve();
            assertTrue(scope.canRead(50103L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"));
            assertTrue(scope.canRead(50120L, null, "Niamey", "OWN_DIRECT"));
            assertFalse(scope.canRead(50108L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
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
        when(deptApi.getChildDeptList(50102L)).thenReturn(null);
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(
                new cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO().setDeptIds(null));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
            PersonnelScope scope = resolver.resolve();
            assertTrue(scope.canRead(50102L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertFalse(scope.canRead(50103L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
            assertTrue(scope.writeScope().isEmpty());
            assertFalse(scope.canExport());
        }
    }
}
