package cn.iocoder.yudao.module.personnel.dal.mysql.transfer;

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

    default PageResult<PersonnelTransferDO> selectTransferPage(PageParam page, String tab, String status,
            String area, Long userId, PersonnelScope scope, Collection<Long> visibleEmployeeIds) {
        var query = new LambdaQueryWrapperX<PersonnelTransferDO>()
                .eqIfPresent(PersonnelTransferDO::getStatus, status)
                .and(area != null, q -> q.eq(PersonnelTransferDO::getSourceArea, area)
                        .or().eq(PersonnelTransferDO::getTargetArea, area));
        if (!scope.admin() || scope.supervisorDeny()) {
            query.and(q -> {
                q.apply("1 = 0");
                if (!scope.supervisorDeny() && !scope.writeScope().isEmpty()) {
                    if (!"INCOMING".equals(tab)) {
                        q.or().eq(PersonnelTransferDO::getInitiatorUserId, userId);
                    }
                    for (var write : scope.writeScope()) {
                        if (!write.plants().isEmpty()) {
                            if (!"INCOMING".equals(tab)) {
                                q.or().in(PersonnelTransferDO::getSourcePlant, write.plants());
                            }
                            if (!"OUTGOING".equals(tab)) {
                                q.or().in(PersonnelTransferDO::getTargetPlant, write.plants());
                            }
                        }
                        if (!write.areas().isEmpty()) {
                            if (!"INCOMING".equals(tab)) {
                                q.or().in(PersonnelTransferDO::getSourceArea, write.areas());
                            }
                            if (!"OUTGOING".equals(tab)) {
                                q.or().in(PersonnelTransferDO::getTargetArea, write.areas());
                            }
                        }
                    }
                } else if ("TIMELINE".equals(tab)) {
                    for (var read : scope.readScope()) {
                        if (!read.areas().isEmpty() && read.deptIds().isEmpty()) {
                            q.or(a -> a.eq(PersonnelTransferDO::getStatus, "ACCEPTED")
                                    .and(b -> b.in(PersonnelTransferDO::getSourceArea, read.areas())
                                            .or().in(PersonnelTransferDO::getTargetArea, read.areas())));
                        } else if (!visibleEmployeeIds.isEmpty()) {
                            q.or(a -> a.in(PersonnelTransferDO::getEmployeeId, visibleEmployeeIds)
                                    .ne(PersonnelTransferDO::getStatus, "PENDING"));
                        }
                    }
                }
            });
        }
        return selectPage(page, query.orderByDesc(PersonnelTransferDO::getId));
    }
}
