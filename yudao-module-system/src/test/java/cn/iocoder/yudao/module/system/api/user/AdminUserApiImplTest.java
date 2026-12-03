package cn.iocoder.yudao.module.system.api.user;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserCreateForEmployeeReqDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserSyncOrgReqDTO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_ADMIN_NOT_ALLOW_DISABLE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminUserApiImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private AdminUserApiImpl api;
    @Mock
    private AdminUserService userService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RoleService roleService;

    @Test
    void testNewMethodsIgnoreDataPermission() throws Exception {
        for (String name : List.of("createUserForEmployee", "syncUserDeptAndSex",
                "disableUserAndRevokeTokens", "getActiveUserIdsByRoleCode")) {
            Method method = List.of(AdminUserApiImpl.class.getDeclaredMethods()).stream()
                    .filter(candidate -> candidate.getName().equals(name)).findFirst().orElseThrow();
            assertNotNull(method.getAnnotation(DataPermission.class));
            assertFalse(method.getAnnotation(DataPermission.class).enable());
        }
    }

    @Test
    void testCreateUserForEmployee() {
        AdminUserCreateForEmployeeReqDTO req = createRequest().setNickname("名".repeat(31))
                .setEmail("person@example.com").setCnMobile("13800138000").setRoleIds(Set.of(3L));
        when(userService.createUser(any())).thenReturn(10L);

        assertEquals(10L, api.createUserForEmployee(req));

        ArgumentCaptor<UserSaveReqVO> captor = ArgumentCaptor.forClass(UserSaveReqVO.class);
        verify(userService).createUser(captor.capture());
        UserSaveReqVO user = captor.getValue();
        assertPojoEquals(req, user, "nickname", "cnMobile", "roleIds");
        assertEquals("名".repeat(30), user.getNickname());
        assertEquals(req.getCnMobile(), user.getMobile());
        var order = inOrder(userService, permissionService);
        order.verify(userService).createUser(any());
        order.verify(permissionService).assignUserRole(10L, req.getRoleIds());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"+22790123456", "+8613800138000", "008613800138000", "12345678901", "138001380001"})
    void testCreateUserForEmployeeDropsNonMainlandMobile(String mobile) {
        api.createUserForEmployee(createRequest().setCnMobile(mobile));

        verify(userService).createUser(argThat(user -> user.getMobile() == null));
        verify(userService, never()).getUserByMobile(anyString());
        verifyNoInteractions(permissionService);
    }

    @Test
    void testCreateUserForEmployeeDropsDuplicateContacts() {
        when(userService.getUserByEmail("person@example.com")).thenReturn(new AdminUserDO());
        when(userService.getUserByMobile("13800138000")).thenReturn(new AdminUserDO());

        api.createUserForEmployee(createRequest().setEmail("person@example.com").setCnMobile("13800138000")
                .setRoleIds(Set.of()));

        verify(userService).createUser(argThat(user -> user.getEmail() == null && user.getMobile() == null));
        verifyNoInteractions(permissionService);
    }

    @Test
    void testCreateUserForEmployeeDropsLongEmail() {
        api.createUserForEmployee(createRequest().setEmail("a".repeat(40) + "@example.com"));

        verify(userService).createUser(argThat(user -> user.getEmail() == null));
        verify(userService, never()).getUserByEmail(anyString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"invalid", "a@", "   "})
    void testCreateUserForEmployeeDropsMalformedEmail(String email) {
        api.createUserForEmployee(createRequest().setEmail(email));

        verify(userService).createUser(argThat(user -> user.getEmail() == null));
    }

    @Test
    void testCreateUserForEmployeeTrimsEmail() {
        api.createUserForEmployee(createRequest().setEmail(" person@example.com "));

        verify(userService).createUser(argThat(user -> "person@example.com".equals(user.getEmail())));
    }

    @Test
    void testCreateUserForEmployeeRollsBackWhenRoleAssignmentFails() {
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        TransactionStatus status = mock(TransactionStatus.class);
        when(manager.getTransaction(any())).thenReturn(status);
        ProxyFactory factory = new ProxyFactory(api);
        factory.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        AdminUserApi transactionalApi = (AdminUserApi) factory.getProxy();
        when(userService.createUser(any())).thenReturn(10L);
        doThrow(new IllegalStateException("role assignment failed"))
                .when(permissionService).assignUserRole(10L, Set.of(3L));

        assertThrows(IllegalStateException.class,
                () -> transactionalApi.createUserForEmployee(createRequest().setRoleIds(Set.of(3L))));

        verify(manager).rollback(status);
        verify(manager, never()).commit(any());
    }

    @Test
    void testRequestValidation() {
        ValidationUtils.validate(createRequest().setNickname("名".repeat(31)));
        assertThrows(ConstraintViolationException.class,
                () -> ValidationUtils.validate(createRequest().setUsername("bad_name")));
        assertThrows(ConstraintViolationException.class,
                () -> ValidationUtils.validate(createRequest().setPassword("123")));
        assertThrows(ConstraintViolationException.class,
                () -> ValidationUtils.validate(createRequest().setNickname(" ")));
        assertThrows(ConstraintViolationException.class,
                () -> ValidationUtils.validate(createRequest().setDeptId(null)));
        assertThrows(ConstraintViolationException.class,
                () -> ValidationUtils.validate(new AdminUserSyncOrgReqDTO()));
    }

    @Test
    void testSyncUserDeptAndSex() {
        api.syncUserDeptAndSex(new AdminUserSyncOrgReqDTO().setUserId(1L).setDeptId(2L).setSex(1));

        verify(userService).updateUserDeptAndSex(1L, 2L, 1);
        verifyNoMoreInteractions(userService);
    }

    @Test
    void testDisableUserAndRevokeTokens() {
        api.disableUserAndRevokeTokens(1L);

        verify(userService).updateUserStatus(1L, CommonStatusEnum.DISABLE.getStatus());
        verifyNoMoreInteractions(userService);
    }

    @Test
    void testDisableUserAndRevokeTokensPreservesAdminError() {
        doThrow(exception(USER_ADMIN_NOT_ALLOW_DISABLE)).when(userService)
                .updateUserStatus(1L, CommonStatusEnum.DISABLE.getStatus());

        assertServiceException(() -> api.disableUserAndRevokeTokens(1L), USER_ADMIN_NOT_ALLOW_DISABLE);
        verify(userService).updateUserStatus(1L, CommonStatusEnum.DISABLE.getStatus());
        verifyNoMoreInteractions(userService);
    }

    @Test
    void testGetActiveUserIdsByRoleCode() {
        when(roleService.getRoleByCode("personnel_hr")).thenReturn(new RoleDO().setId(3L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(permissionService.getUserRoleIdListByRoleId(Set.of(3L))).thenReturn(Set.of(1L, 2L));
        when(userService.getUserList(Set.of(1L, 2L))).thenReturn(List.of(
                new AdminUserDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
                new AdminUserDO().setId(2L).setStatus(CommonStatusEnum.DISABLE.getStatus())));

        assertEquals(Set.of(1L), api.getActiveUserIdsByRoleCode("personnel_hr"));
    }

    @Test
    void testGetActiveUserIdsByRoleCodeDisabledRole() {
        when(roleService.getRoleByCode("personnel_hr")).thenReturn(new RoleDO().setId(3L)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        assertEquals(Set.of(), api.getActiveUserIdsByRoleCode("personnel_hr"));
        verifyNoInteractions(permissionService, userService);
    }

    @Test
    void testGetActiveUserIdsByRoleCodeMissingRole() {
        assertEquals(Set.of(), api.getActiveUserIdsByRoleCode("missing"));
        verifyNoInteractions(permissionService, userService);
    }

    @Test
    void testGetActiveUserIdsByRoleCodeNoUsers() {
        when(roleService.getRoleByCode("personnel_hr")).thenReturn(new RoleDO().setId(3L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(permissionService.getUserRoleIdListByRoleId(Set.of(3L))).thenReturn(Set.of());

        assertEquals(Set.of(), api.getActiveUserIdsByRoleCode("personnel_hr"));
        verifyNoInteractions(userService);
    }

    private AdminUserCreateForEmployeeReqDTO createRequest() {
        return new AdminUserCreateForEmployeeReqDTO().setUsername("employee1").setPassword("123456")
                .setNickname("员工").setDeptId(2L).setSex(1).setPostIds(Set.of(4L));
    }

}
