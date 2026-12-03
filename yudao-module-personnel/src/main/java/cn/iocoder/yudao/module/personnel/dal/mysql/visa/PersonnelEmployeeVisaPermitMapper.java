package cn.iocoder.yudao.module.personnel.dal.mysql.visa;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.personnel.controller.admin.visa.vo.PersonnelVisaPermitPageReqVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.visa.PersonnelEmployeeVisaPermitDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PersonnelEmployeeVisaPermitMapper extends BaseMapperX<PersonnelEmployeeVisaPermitDO> {

    default PageResult<PersonnelEmployeeVisaPermitDO> selectPage(PersonnelVisaPermitPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<PersonnelEmployeeVisaPermitDO>()
                .eqIfPresent(PersonnelEmployeeVisaPermitDO::getEmployeeId, reqVO.getEmployeeId())
                .eqIfPresent(PersonnelEmployeeVisaPermitDO::getPermitCategory, reqVO.getPermitCategory())
                .eqIfPresent(PersonnelEmployeeVisaPermitDO::getProcessStatus, reqVO.getProcessStatus())
                .eqIfPresent(PersonnelEmployeeVisaPermitDO::getIsCurrent, reqVO.getIsCurrent())
                .likeIfPresent(PersonnelEmployeeVisaPermitDO::getPermitNo, reqVO.getPermitNo())
                .betweenIfPresent(PersonnelEmployeeVisaPermitDO::getExpiryDate, reqVO.getExpiryDateFrom(), reqVO.getExpiryDateTo())
                .orderByDesc(PersonnelEmployeeVisaPermitDO::getId));
    }

    default PersonnelEmployeeVisaPermitDO selectCurrentByEmployeeIdAndCategory(Long employeeId, String category) {
        return selectOne(PersonnelEmployeeVisaPermitDO::getEmployeeId, employeeId,
                PersonnelEmployeeVisaPermitDO::getPermitCategory, category,
                PersonnelEmployeeVisaPermitDO::getIsCurrent, true);
    }

}
