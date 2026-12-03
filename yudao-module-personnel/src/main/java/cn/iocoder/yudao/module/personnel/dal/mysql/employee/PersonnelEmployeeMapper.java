package cn.iocoder.yudao.module.personnel.dal.mysql.employee;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo.PersonnelCnReportExcelVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface PersonnelEmployeeMapper extends BaseMapperX<PersonnelEmployeeDO> {

    default List<PersonnelEmployeeDO> selectListByNaturalKeys(Collection<String> employeeNos,
            Collection<String> chinaIdNos, Collection<String> passportNos, Collection<String> localIdNos) {
        if (CollUtil.isEmpty(employeeNos) && CollUtil.isEmpty(chinaIdNos)
                && CollUtil.isEmpty(passportNos) && CollUtil.isEmpty(localIdNos)) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<PersonnelEmployeeDO>().and(query -> {
            if (CollUtil.isNotEmpty(employeeNos)) {
                query.or().in(PersonnelEmployeeDO::getEmployeeNo, employeeNos);
            }
            if (CollUtil.isNotEmpty(chinaIdNos)) {
                query.or().in(PersonnelEmployeeDO::getChinaIdNo, chinaIdNos);
            }
            if (CollUtil.isNotEmpty(passportNos)) {
                query.or().in(PersonnelEmployeeDO::getPassportNo, passportNos);
            }
            if (CollUtil.isNotEmpty(localIdNos)) {
                query.or().in(PersonnelEmployeeDO::getLocalIdNo, localIdNos);
            }
        }));
    }

    default List<PersonnelCnReportExcelVO> selectCnReport() {
        return selectJoinList(PersonnelCnReportExcelVO.class, new MPJLambdaWrapper<PersonnelEmployeeDO>()
                .selectAll(PersonnelEmployeeCnProfileDO.class)
                .select(PersonnelEmployeeDO::getChineseName, PersonnelEmployeeDO::getEnglishName,
                        PersonnelEmployeeDO::getSex, PersonnelEmployeeDO::getBirthDate, PersonnelEmployeeDO::getBloodType,
                        PersonnelEmployeeDO::getChinaIdNo, PersonnelEmployeeDO::getPassportNo)
                .innerJoin(PersonnelEmployeeCnProfileDO.class, PersonnelEmployeeCnProfileDO::getEmployeeId,
                        PersonnelEmployeeDO::getId)
                .eq(PersonnelEmployeeDO::getNationality, "Chinese")
                .orderByAsc(PersonnelEmployeeDO::getId));
    }

}
