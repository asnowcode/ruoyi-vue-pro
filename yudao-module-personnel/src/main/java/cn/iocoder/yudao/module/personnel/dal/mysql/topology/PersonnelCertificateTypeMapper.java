package cn.iocoder.yudao.module.personnel.dal.mysql.topology;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelCertificateTypeDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PersonnelCertificateTypeMapper extends BaseMapperX<PersonnelCertificateTypeDO> {

    default List<PersonnelCertificateTypeDO> selectEnabledList() {
        return selectList(new LambdaQueryWrapperX<PersonnelCertificateTypeDO>()
                .eq(PersonnelCertificateTypeDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .orderByAsc(PersonnelCertificateTypeDO::getSort, PersonnelCertificateTypeDO::getId));
    }
}
