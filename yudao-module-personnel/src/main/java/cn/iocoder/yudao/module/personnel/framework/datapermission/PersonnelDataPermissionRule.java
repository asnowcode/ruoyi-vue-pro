package cn.iocoder.yudao.module.personnel.framework.datapermission;

import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRule;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.module.personnel.enums.PersonnelTypeEnum;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScope;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;

import java.util.Set;

@RequiredArgsConstructor
public class PersonnelDataPermissionRule implements DataPermissionRule {

    private static final String EMPLOYEE_TABLE = "personnel_employee";
    private final PersonnelScopeResolver scopeResolver;

    @Override
    public Set<String> getTableNames() {
        return Set.of(EMPLOYEE_TABLE);
    }

    @Override
    public Expression getExpression(String tableName, Alias tableAlias) {
        Expression result = null;
        for (PersonnelScope.Scope scope : scopeResolver.resolve().readScope()) {
            Expression predicate = null;
            if (!scope.deptIds().isEmpty()) {
                predicate = new InExpression(MyBatisUtils.buildColumn(EMPLOYEE_TABLE, tableAlias, "dept_id"),
                        new ParenthesedExpressionList<>(scope.deptIds().stream().sorted().map(LongValue::new).toList()));
            }
            if (!scope.plants().isEmpty()) {
                predicate = and(predicate, stringsIn(tableAlias, "plant", scope.plants()));
            }
            if (!scope.areas().isEmpty()) {
                predicate = and(predicate, stringsIn(tableAlias, "area", scope.areas()));
            }
            if (scope.excludePureContractor()) {
                predicate = and(predicate, stringsIn(tableAlias, "personnel_type",
                        Set.of(PersonnelTypeEnum.OWN_DIRECT.getType(), PersonnelTypeEnum.DEPT_MANAGED_CONTRACTOR.getType())));
            }
            if (predicate == null) {
                return null;
            }
            result = result == null ? predicate : new OrExpression(result, predicate);
        }
        return result == null ? new EqualsTo(new LongValue(1), new LongValue(0))
                : new ParenthesedExpressionList<>(result);
    }

    private Expression stringsIn(Alias alias, String column, Set<String> values) {
        return new InExpression(MyBatisUtils.buildColumn(EMPLOYEE_TABLE, alias, column),
                new ParenthesedExpressionList<>(values.stream().sorted().map(StringValue::new).toList()));
    }

    private Expression and(Expression left, Expression right) {
        return left == null ? right : new AndExpression(left, right);
    }
}
