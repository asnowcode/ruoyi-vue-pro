package cn.iocoder.yudao.module.personnel.framework.datapermission;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PersonnelDataPermissionRuleTest extends BaseMockitoUnitTest {

    private static final String EMPLOYEE = "personnel_employee";

    @InjectMocks
    private PersonnelDataPermissionRule rule;
    @Mock
    private PermissionCommonApi permissionApi;

    private MockedStatic<SecurityFrameworkUtils> security;
    private LoginUser user;

    @BeforeEach
    void setUp() {
        user = new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue());
        security = mockStatic(SecurityFrameworkUtils.class);
        security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(user);
        TenantContextHolder.setTenantId(1L);
    }

    @AfterEach
    void tearDown() {
        security.close();
        TenantContextHolder.clear();
    }

    @Test
    void coversOnlyPersonnelTables() {
        assertEquals(Set.of(EMPLOYEE, "personnel_employee_cn_profile", "personnel_employee_visa_permit"),
                rule.getTableNames());
    }

    @Test
    void noLoginUserIsUnrestricted() {
        security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(null);
        assertNull(rule.getExpression(EMPLOYEE, null));
        verifyNoInteractions(permissionApi);
    }

    @Test
    void nonAdminIsUnrestricted() {
        user.setUserType(UserTypeEnum.MEMBER.getValue());
        assertNull(rule.getExpression(EMPLOYEE, null));
        verifyNoInteractions(permissionApi);
    }

    @Test
    void allIsUnrestrictedAndCachedAcrossTables() {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setAll(true));
        for (String table : rule.getTableNames()) {
            assertNull(rule.getExpression(table, null));
        }
        verify(permissionApi, times(1)).getDeptDataPermission(7L);
    }

    @Test
    void missingMetadataDenies() {
        assertEquals("1 = 0", rule.getExpression(EMPLOYEE, null).toString());
    }

    @Test
    void zeroScopeDeniesEvenSiteManager() {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO());
        for (String table : rule.getTableNames()) {
            assertEquals("1 = 0", rule.getExpression(table, null).toString());
        }
    }

    @Test
    void nullScopeFlagsDeny() {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO()
                .setAll(null).setSelf(null).setDeptIds(null));
        assertEquals("1 = 0", rule.getExpression(EMPLOYEE, null).toString());
    }

    @Test
    void selfWithEmptyDepartmentsNeverEmitsEmptyIn() {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setSelf(true));
        assertEquals("(e.site_manager_user_id = 7 OR e.user_id = 7)",
                rule.getExpression(EMPLOYEE, new Alias("e")).toString());
    }

    @Test
    void departmentAndManagerAndSelfAreOrCombined() {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO()
                .setDeptIds(Set.of(12L)).setSelf(true));
        assertEquals("(personnel_employee.dept_id IN (12) OR personnel_employee.site_manager_user_id = 7"
                        + " OR personnel_employee.user_id = 7)", rule.getExpression(EMPLOYEE, null).toString());
    }

    @Test
    void departmentScopeAlwaysIncludesManagerButNotSelf() {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(Set.of(12L)));
        assertEquals("(e.dept_id IN (12) OR e.site_manager_user_id = 7)",
                rule.getExpression(EMPLOYEE, new Alias("e")).toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"personnel_employee_cn_profile", "personnel_employee_visa_permit"})
    void childTablesUseParentExistsWithTenantAndSoftDelete(String table) throws Exception {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setSelf(true));
        String sql = rule.getExpression(table, new Alias("c")).toString();
        assertEquals("EXISTS (SELECT 1 FROM personnel_employee AS _dp_pe WHERE _dp_pe.id = c.employee_id"
                + " AND _dp_pe.deleted = 0 AND (_dp_pe.site_manager_user_id = 7 OR _dp_pe.user_id = 7)"
                + " AND _dp_pe.tenant_id = 1)", sql);
        assertNotNull(CCJSqlParserUtil.parse("SELECT * FROM " + table + " c WHERE " + sql));
    }

    @Test
    void childWithoutAliasQualifiesOuterEmployeeId() {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setSelf(true));
        String sql = rule.getExpression("personnel_employee_cn_profile", null).toString();
        assertTrue(sql.contains("_dp_pe.id = personnel_employee_cn_profile.employee_id"));
    }

    @Test
    void nullTenantDoesNotEmitNullTenantCondition() {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setSelf(true));
        TenantContextHolder.clear();
        assertFalse(rule.getExpression("personnel_employee_cn_profile", null).toString().contains("tenant_id"));
    }

    @Test
    void ignoredTenantDoesNotEmitTenantCondition() {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setSelf(true));
        TenantContextHolder.setIgnore(true);
        assertFalse(rule.getExpression("personnel_employee_visa_permit", null).toString().contains("tenant_id"));
    }

}
