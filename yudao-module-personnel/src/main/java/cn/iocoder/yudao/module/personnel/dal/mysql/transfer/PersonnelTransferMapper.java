package cn.iocoder.yudao.module.personnel.dal.mysql.transfer;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.personnel.dal.dataobject.transfer.PersonnelTransferDO;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScope;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

@Mapper
public interface PersonnelTransferMapper extends BaseMapperX<PersonnelTransferDO> {
    default Set<Long> selectActivePendingEmployeeIds(Collection<Long> employeeIds) {
        return employeeIds.isEmpty() ? Set.of() : selectList(new LambdaQueryWrapperX<PersonnelTransferDO>()
                .select(PersonnelTransferDO::getEmployeeId)
                .in(PersonnelTransferDO::getEmployeeId, employeeIds)
                .eq(PersonnelTransferDO::getStatus, "PENDING")).stream()
                .map(PersonnelTransferDO::getEmployeeId).collect(Collectors.toSet());
    }

    default int updateStatusFromPending(PersonnelTransferDO update) {
        return update(update, new LambdaUpdateWrapper<PersonnelTransferDO>()
                .eq(PersonnelTransferDO::getId, update.getId()).eq(PersonnelTransferDO::getStatus, "PENDING"));
    }

    /**
     * 动迁单可见性：写面分支（本人发起或 source/target 命中本人写范围厂区/片区）必须同时满足
     * 涉及员工在该写范围的部门树内且（按范围配置）非纯承包商；只读角色的时间线分支独立并联，
     * 不得被写面分支的 else-if 吞掉。调用方须在 DataPermissionUtils.executeIgnore 内执行，
     * 以免花名册数据权限规则把这里的员工子查询再改写一次。
     */
    default LambdaQueryWrapperX<PersonnelTransferDO> scopedQuery(String tab, String status, String area,
            Long userId, PersonnelScope scope) {
        var query = new LambdaQueryWrapperX<PersonnelTransferDO>()
                .eq(StrUtil.isNotBlank(status), PersonnelTransferDO::getStatus, status)
                .and(StrUtil.isNotBlank(area), q -> q.eq(PersonnelTransferDO::getSourceArea, area)
                        .or().eq(PersonnelTransferDO::getTargetArea, area));
        if (!scope.admin() || scope.supervisorDeny()) {
            query.and(q -> {
                q.apply("1 = 0");
                if (!scope.supervisorDeny()) {
                    for (var write : scope.writeScope()) {
                        // HR 等无厂区/片区边界的非 admin 写范围不参与动迁经办分支，避免 INCOMING 空谓词泄露全部动迁单
                        if (write.plants().isEmpty() && write.areas().isEmpty()) {
                            continue;
                        }
                        q.or(branch -> branch.and(inner -> {
                            if (!"INCOMING".equals(tab)) {
                                inner.eq(PersonnelTransferDO::getInitiatorUserId, userId);
                                if (!write.plants().isEmpty()) {
                                    inner.or().in(PersonnelTransferDO::getSourcePlant, write.plants());
                                }
                                if (!write.areas().isEmpty()) {
                                    inner.or().in(PersonnelTransferDO::getSourceArea, write.areas());
                                }
                            }
                            if (!"OUTGOING".equals(tab)) {
                                if (!write.plants().isEmpty()) {
                                    inner.or().in(PersonnelTransferDO::getTargetPlant, write.plants());
                                }
                                if (!write.areas().isEmpty()) {
                                    inner.or().in(PersonnelTransferDO::getTargetArea, write.areas());
                                }
                            }
                        }).apply(employeeScopeSql(write)));
                    }
                }
                if ("TIMELINE".equals(tab)) {
                    for (var read : scope.readScope()) {
                        // 维护人/管理员的读范围是花名册范围，动迁单仍只按其写面分支过滤
                        if (!read.timelineObserver()) {
                            continue;
                        }
                        if (!read.areas().isEmpty()) {
                            q.or(a -> a.eq(PersonnelTransferDO::getStatus, "ACCEPTED")
                                    .and(b -> b.in(PersonnelTransferDO::getSourceArea, read.areas())
                                            .or().in(PersonnelTransferDO::getTargetArea, read.areas())));
                        } else if (!read.deptIds().isEmpty()) {
                            q.or(a -> a.apply(employeeScopeSql(read)).ne(PersonnelTransferDO::getStatus, "PENDING"));
                        } else {
                            q.or(a -> a.ne(PersonnelTransferDO::getStatus, "PENDING"));
                        }
                    }
                }
            });
        }
        return query;
    }

    default PageResult<PersonnelTransferDO> selectTransferPage(PageParam page, String tab, String status,
            String area, Long userId, PersonnelScope scope) {
        return selectPage(page, scopedQuery(tab, status, area, userId, scope)
                .orderByDesc(PersonnelTransferDO::getId));
    }

    /**
     * /summary 的待确认/滞留计数：与动迁分页同一可见性规则（tab 无限制），片区/厂区过滤同时匹配
     * source 或 target（转入目标片区的单据员工仍在源片区，不能只按员工现属地统计），
     * deptId 过滤约束动迁涉及员工的部门子树。只读角色按 scopedQuery 得 0。
     */
    default Long selectScopedPendingCount(String plant, String area, Collection<Long> deptIds,
            Long userId, PersonnelScope scope, java.time.LocalDateTime overdueCutoff) {
        var query = scopedQuery(null, "PENDING", area, userId, scope)
                .and(StrUtil.isNotBlank(plant), q -> q.eq(PersonnelTransferDO::getSourcePlant, plant)
                        .or().eq(PersonnelTransferDO::getTargetPlant, plant));
        if (deptIds != null) {
            query.apply(employeeDeptSql(deptIds));
        }
        if (overdueCutoff != null) {
            query.lt(PersonnelTransferDO::getCreateTime, overdueCutoff);
        }
        return selectCount(query);
    }

    private static String employeeScopeSql(PersonnelScope.Scope scope) {
        var sql = new StringBuilder("employee_id IN (SELECT id FROM personnel_employee WHERE deleted = 0");
        if (!scope.deptIds().isEmpty()) {
            sql.append(" AND dept_id IN (").append(scope.deptIds().stream().map(String::valueOf)
                    .collect(Collectors.joining(","))).append(")");
        }
        if (scope.excludePureContractor()) {
            sql.append(" AND personnel_type IN ('OWN_DIRECT','DEPT_MANAGED_CONTRACTOR')");
        }
        return sql.append(")").toString();
    }

    private static String employeeDeptSql(Collection<Long> deptIds) {
        return "employee_id IN (SELECT id FROM personnel_employee WHERE deleted = 0 AND dept_id IN ("
                + deptIds.stream().map(String::valueOf).collect(Collectors.joining(",")) + "))";
    }
}
