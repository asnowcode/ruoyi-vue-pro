package cn.iocoder.yudao.module.personnel.framework.datapermission;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScope;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PersonnelDataPermissionRuleTest extends BaseMockitoUnitTest {
    @InjectMocks private PersonnelDataPermissionRule rule;
    @Mock private PersonnelScopeResolver scopeResolver;

    @Test
    void coversOnlyEmployeeAndFailsClosed() {
        assertEquals(Set.of("personnel_employee"), rule.getTableNames());
        when(scopeResolver.resolve()).thenReturn(PersonnelScope.NONE);
        assertEquals("1 = 0", rule.getExpression("personnel_employee", null).toString());
    }

    @Test
    void adminIsUnrestricted() {
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(
                List.of(new PersonnelScope.Scope(Set.of(), Set.of(), Set.of(), false)), List.of(), true, false, true));
        assertNull(rule.getExpression("personnel_employee", null));
    }

    @Test
    void departmentExclusionAndAreaUnionAreParenthesizedAndParseable() throws Exception {
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(
                new PersonnelScope.Scope(Set.of(50102L, 50108L), Set.of(), Set.of(), true),
                new PersonnelScope.Scope(Set.of(), Set.of(), Set.of("Niamey"), false)), List.of(), false, false, false));
        String sql = rule.getExpression("personnel_employee", new Alias("e")).toString();
        assertEquals("(e.dept_id IN (50102, 50108) AND e.personnel_type IN ('DEPT_MANAGED_CONTRACTOR', 'OWN_DIRECT') OR e.area IN ('Niamey'))", sql);
        assertNotNull(CCJSqlParserUtil.parse("SELECT * FROM personnel_employee e WHERE e.tenant_id = 1 AND " + sql));
    }

    @Test
    void niameyMaintainerReadRequiresProductionDepartmentAndArea() {
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(
                new PersonnelScope.Scope(Set.of(50108L), Set.of(), Set.of("Niamey"), true)), List.of(), true, false, false));
        String sql = rule.getExpression("personnel_employee", null).toString();
        assertTrue(sql.contains("dept_id IN (50108) AND personnel_employee.area IN ('Niamey')"));
        assertFalse(sql.contains("site_manager_user_id"));
    }
}
