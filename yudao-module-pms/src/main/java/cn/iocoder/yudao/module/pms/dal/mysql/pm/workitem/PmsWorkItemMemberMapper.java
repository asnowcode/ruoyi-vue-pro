package cn.iocoder.yudao.module.pms.dal.mysql.pm.workitem;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.PmsWorkItemMemberDO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

@Mapper
public interface PmsWorkItemMemberMapper extends BaseMapperX<PmsWorkItemMemberDO> {

    default List<PmsWorkItemMemberDO> selectListByWorkItemIds(Collection<Long> workItemIds) {
        return selectList(new LambdaQueryWrapperX<PmsWorkItemMemberDO>()
                .in(PmsWorkItemMemberDO::getWorkItemId, workItemIds)
                .orderByAsc(PmsWorkItemMemberDO::getId));
    }

    // Relationship replacement must not collide with an older logically deleted row.
    @Delete("<script>DELETE FROM pms_work_item_member WHERE work_item_id = #{workItemId}"
            + "<if test='userId != null'> AND user_id = #{userId}</if></script>")
    void deletePhysically(@Param("workItemId") Long workItemId, @Param("userId") Long userId);

    default void deleteByWorkItemId(Long workItemId) {
        delete(PmsWorkItemMemberDO::getWorkItemId, workItemId);
    }

    default void deleteByProjectId(Long projectId) {
        delete(PmsWorkItemMemberDO::getProjectId, projectId);
    }

}
