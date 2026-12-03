package cn.iocoder.yudao.module.personnel.dal.mysql.cnprofile;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PersonnelEmployeeCnProfileMapper extends BaseMapperX<PersonnelEmployeeCnProfileDO> {

    default int updateClearingNullableFields(PersonnelEmployeeCnProfileDO profile) {
        return update(profile, new LambdaUpdateWrapper<PersonnelEmployeeCnProfileDO>()
                .eq(PersonnelEmployeeCnProfileDO::getId, profile.getId())
                .set(profile.getEnterpriseName() == null, PersonnelEmployeeCnProfileDO::getEnterpriseName, null)
                .set(profile.getHrAffiliatedUnit() == null, PersonnelEmployeeCnProfileDO::getHrAffiliatedUnit, null)
                .set(profile.getRotationCycle() == null, PersonnelEmployeeCnProfileDO::getRotationCycle, null)
                .set(profile.getReportedCampName() == null, PersonnelEmployeeCnProfileDO::getReportedCampName, null)
                .set(profile.getHostCountryRegion() == null, PersonnelEmployeeCnProfileDO::getHostCountryRegion, null)
                .set(profile.getHostCountryCity() == null, PersonnelEmployeeCnProfileDO::getHostCountryCity, null)
                .set(profile.getDepartureAbroadDate() == null, PersonnelEmployeeCnProfileDO::getDepartureAbroadDate, null)
                .set(profile.getDomesticProvince() == null, PersonnelEmployeeCnProfileDO::getDomesticProvince, null)
                .set(profile.getDomesticAddress() == null, PersonnelEmployeeCnProfileDO::getDomesticAddress, null)
                .set(profile.getRemarks() == null, PersonnelEmployeeCnProfileDO::getRemarks, null));
    }
}
