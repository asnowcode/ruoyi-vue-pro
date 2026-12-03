package cn.iocoder.yudao.module.personnel.dal.mysql.employee;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Mapper
public interface PersonnelEmployeeMapper extends BaseMapperX<PersonnelEmployeeDO> {

    default PageResult<PersonnelEmployeeDO> selectPage(PageParam page, Collection<Long> deptIds) {
        if (deptIds != null && deptIds.isEmpty()) {
            return new PageResult<>(List.of(), 0L);
        }
        return selectPage(page, new LambdaQueryWrapperX<PersonnelEmployeeDO>()
                .inIfPresent(PersonnelEmployeeDO::getDeptId, deptIds)
                .orderByDesc(PersonnelEmployeeDO::getId));
    }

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

    default List<Map<String, Object>> selectCnReport() {
        return selectJoinMaps(new MPJLambdaWrapper<PersonnelEmployeeDO>()
                .selectAll(PersonnelEmployeeCnProfileDO.class)
                .select(PersonnelEmployeeDO::getChineseName, PersonnelEmployeeDO::getEnglishName,
                        PersonnelEmployeeDO::getSex, PersonnelEmployeeDO::getBirthDate,
                        PersonnelEmployeeDO::getChinaIdNo, PersonnelEmployeeDO::getPassportNo)
                .innerJoin(PersonnelEmployeeCnProfileDO.class, PersonnelEmployeeCnProfileDO::getEmployeeId,
                        PersonnelEmployeeDO::getId)
                .eq(PersonnelEmployeeDO::getNationality, "Chinese")
                .orderByAsc(PersonnelEmployeeDO::getId));
    }

}
