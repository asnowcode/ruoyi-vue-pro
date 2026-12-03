package cn.iocoder.yudao.module.personnel.dal.mysql.visa;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.personnel.dal.dataobject.visa.PersonnelEmployeeVisaPermitDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PersonnelEmployeeVisaPermitMapper extends BaseMapperX<PersonnelEmployeeVisaPermitDO> {

    default PersonnelEmployeeVisaPermitDO selectCurrentByEmployeeIdAndCategory(Long employeeId, String category) {
        return selectOne(PersonnelEmployeeVisaPermitDO::getEmployeeId, employeeId,
                PersonnelEmployeeVisaPermitDO::getPermitCategory, category,
                PersonnelEmployeeVisaPermitDO::getIsCurrent, true);
    }

}
