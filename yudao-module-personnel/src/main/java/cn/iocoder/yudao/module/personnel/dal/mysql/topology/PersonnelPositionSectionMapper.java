package cn.iocoder.yudao.module.personnel.dal.mysql.topology;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelPositionSectionDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PersonnelPositionSectionMapper extends BaseMapperX<PersonnelPositionSectionDO> {

    default List<PersonnelPositionSectionDO> selectEnabledList() {
        return selectList(new LambdaQueryWrapperX<PersonnelPositionSectionDO>()
                .eq(PersonnelPositionSectionDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .orderByAsc(PersonnelPositionSectionDO::getSort, PersonnelPositionSectionDO::getId));
    }
}
