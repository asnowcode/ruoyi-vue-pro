package cn.iocoder.yudao.module.personnel.framework.datapermission;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRule;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.ExistsExpression;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;

import java.util.Objects;
import java.util.Set;

@RequiredArgsConstructor
public class PersonnelDataPermissionRule implements DataPermissionRule {

    private static final String EMPLOYEE_TABLE = "personnel_employee";
    private static final Set<String> TABLE_NAMES = Set.of(EMPLOYEE_TABLE,
            "personnel_employee_cn_profile", "personnel_employee_visa_permit");
    private static final String CONTEXT_KEY = PersonnelDataPermissionRule.class.getSimpleName();
    private static final Alias PARENT_ALIAS = new Alias("_dp_pe");

    private final PermissionCommonApi permissionApi;

    @Override
    public Set<String> getTableNames() {
        return TABLE_NAMES;
    }

    @Override
    public Expression getExpression(String tableName, Alias tableAlias) {
        LoginUser user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !Objects.equals(user.getUserType(), UserTypeEnum.ADMIN.getValue())) {
            return null;
        }
        DeptDataPermissionRespDTO scope = user.getContext(CONTEXT_KEY, DeptDataPermissionRespDTO.class);
        if (scope == null) {
            scope = permissionApi.getDeptDataPermission(user.getId());
            if (scope != null) {
                user.setContext(CONTEXT_KEY, scope);
            }
        }
        if (scope == null) {
            return new EqualsTo(new LongValue(1), new LongValue(0));
        }
        if (Boolean.TRUE.equals(scope.getAll())) {
            return null;
        }
        if (CollUtil.isEmpty(scope.getDeptIds()) && !Boolean.TRUE.equals(scope.getSelf())) {
            return new EqualsTo(new LongValue(1), new LongValue(0));
        }
        if (EMPLOYEE_TABLE.equals(tableName)) {
            return buildScope(tableAlias, scope, user.getId());
        }
        Expression where = new AndExpression(
                new EqualsTo(MyBatisUtils.buildColumn(EMPLOYEE_TABLE, PARENT_ALIAS, "id"),
                        MyBatisUtils.buildColumn(tableName, tableAlias, "employee_id")),
                new EqualsTo(MyBatisUtils.buildColumn(EMPLOYEE_TABLE, PARENT_ALIAS, "deleted"), new LongValue(0)));
        where = new AndExpression(where, buildScope(PARENT_ALIAS, scope, user.getId()));
        Long tenantId = TenantContextHolder.getTenantId();
        // The parent subquery must stay isolated whichever interceptor runs first.
        if (!TenantContextHolder.isIgnore() && tenantId != null) {
            where = new AndExpression(where, new EqualsTo(
                    MyBatisUtils.buildColumn(EMPLOYEE_TABLE, PARENT_ALIAS, "tenant_id"), new LongValue(tenantId)));
        }
        PlainSelect select = new PlainSelect().addSelectItems(new LongValue(1))
                .withFromItem(new Table(EMPLOYEE_TABLE).withAlias(PARENT_ALIAS)).withWhere(where);
        return new ExistsExpression().withRightExpression(new ParenthesedSelect().withSelect(select));
    }

    private Expression buildScope(Alias alias, DeptDataPermissionRespDTO scope, Long userId) {
        Expression expression = new EqualsTo(MyBatisUtils.buildColumn(EMPLOYEE_TABLE, alias, "site_manager_user_id"),
                new LongValue(userId));
        if (CollUtil.isNotEmpty(scope.getDeptIds())) {
            expression = new OrExpression(new InExpression(MyBatisUtils.buildColumn(EMPLOYEE_TABLE, alias, "dept_id"),
                    new ParenthesedExpressionList<>(scope.getDeptIds().stream().map(LongValue::new).toList())), expression);
        }
        if (Boolean.TRUE.equals(scope.getSelf())) {
            expression = new OrExpression(expression,
                    new EqualsTo(MyBatisUtils.buildColumn(EMPLOYEE_TABLE, alias, "user_id"), new LongValue(userId)));
        }
        return new ParenthesedExpressionList<>(expression);
    }

}
