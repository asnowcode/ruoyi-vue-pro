package cn.iocoder.yudao.module.system.controller.admin.user;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserRespVO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

class UserControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private UserController userController;

    @Mock
    private AdminUserService userService;
    @Mock
    private DeptService deptService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RoleService roleService;

    @Test
    void getUserPageFillsSortedRolesAndSkipsOrphanRoleIds() {
        AdminUserDO u1 = new AdminUserDO();
        u1.setId(1L);
        u1.setUsername("jinle");
        u1.setDeptId(101L);
        AdminUserDO u2 = new AdminUserDO();
        u2.setId(2L);
        u2.setUsername("norole");
        u2.setDeptId(102L);
        when(userService.getUserPage(any(UserPageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(u1, u2), 2L));
        when(deptService.getDeptMap(anyCollection())).thenReturn(Map.of(
                101L, new DeptDO().setId(101L).setName("生产部"),
                102L, new DeptDO().setId(102L).setName("管道部")));
        when(permissionService.getUserRoleIdMapByUserIds(Set.of(1L, 2L)))
                .thenReturn(Map.of(1L, new LinkedHashSet<>(List.of(20L, 10L, 999L))));
        when(roleService.getRoleList(Set.of(20L, 10L, 999L))).thenReturn(List.of(
                new RoleDO().setId(20L).setName("普通角色").setSort(2),
                new RoleDO().setId(10L).setName("超级管理员").setSort(1)));

        CommonResult<PageResult<UserRespVO>> result = userController.getUserPage(new UserPageReqVO());
        List<UserRespVO> list = result.getData().getList();
        assertEquals(2, list.size());
        assertEquals(List.of(10L, 20L), new ArrayList<>(list.get(0).getRoleIds()));
        assertEquals(List.of("超级管理员", "普通角色"), list.get(0).getRoleNames());
        assertTrue(list.get(1).getRoleIds().isEmpty());
        assertTrue(list.get(1).getRoleNames().isEmpty());
    }

    @Test
    void getUserFillsRolesAndSkipsRoleLookupWhenUnassigned() {
        AdminUserDO user = new AdminUserDO();
        user.setId(5L);
        user.setUsername("empty_user");
        user.setDeptId(101L);
        when(userService.getUser(5L)).thenReturn(user);
        when(deptService.getDept(101L)).thenReturn(new DeptDO().setId(101L).setName("生产部"));
        when(permissionService.getUserRoleIdMapByUserIds(Set.of(5L))).thenReturn(Collections.emptyMap());

        CommonResult<UserRespVO> result = userController.getUser(5L);
        assertNotNull(result.getData());
        assertTrue(result.getData().getRoleIds().isEmpty());
        assertTrue(result.getData().getRoleNames().isEmpty());
        verify(roleService, never()).getRoleList(anyCollection());
    }
}
