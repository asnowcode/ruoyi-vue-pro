package cn.iocoder.yudao.module.personnel.dal.mysql.employee;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo.PersonnelCnReportExcelVO;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageReqVO;
import cn.iocoder.yudao.module.personnel.util.PersonnelCodeNormalizeUtils;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

import static cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils.escapeLike;

@Mapper
public interface PersonnelEmployeeMapper extends BaseMapperX<PersonnelEmployeeDO> {

    default PageResult<PersonnelEmployeeDO> selectEmployeePage(PersonnelEmployeePageReqVO reqVO, Collection<Long> deptIds) {
        String duty = PersonnelCodeNormalizeUtils.normalizeDutyStatus(reqVO.getDutyStatus());
        List<String> dutyAliases = "ON_HOLD".equals(duty)
                ? java.util.stream.Stream.of("ON_DUTY_DAY", "ON_DUTY_NIGHT", "ON_LEAVE")
                        .flatMap(code -> PersonnelCodeNormalizeUtils.dutyStatusAliases(code).stream()).toList()
                : PersonnelCodeNormalizeUtils.dutyStatusAliases(duty);
        String number = PersonnelCodeNormalizeUtils.normalizeNaturalKey(reqVO.getKeyword());
        String keyword = StrUtil.isBlank(reqVO.getKeyword()) ? null : "%" + escapeLike(reqVO.getKeyword()) + "%";
        return selectPage(reqVO, new LambdaQueryWrapperX<PersonnelEmployeeDO>()
                .inIfPresent(PersonnelEmployeeDO::getDeptId, deptIds)
                .and(StrUtil.isNotBlank(reqVO.getName()), q -> q.like(PersonnelEmployeeDO::getChineseName, reqVO.getName())
                        .or().like(PersonnelEmployeeDO::getEnglishName, reqVO.getName()))
                .and(StrUtil.isNotBlank(reqVO.getKeyword()), q -> q
                        .apply("employee_no LIKE {0} ESCAPE '!'", number == null ? null : "%" + escapeLike(number) + "%")
                        .or().apply("LOWER(chinese_name) LIKE LOWER({0}) ESCAPE '!'", keyword)
                        .or().apply("LOWER(english_name) LIKE LOWER({0}) ESCAPE '!'", keyword))
                .eqIfPresent(PersonnelEmployeeDO::getEmployeeNo, PersonnelCodeNormalizeUtils.normalizeNaturalKey(reqVO.getEmployeeNo()))
                .eqIfPresent(PersonnelEmployeeDO::getNationality, PersonnelCodeNormalizeUtils.normalizeNationality(reqVO.getNationality()))
                .eqIfPresent(PersonnelEmployeeDO::getPlant, reqVO.getPlant())
                .eqIfPresent(PersonnelEmployeeDO::getArea, reqVO.getArea())
                .eqIfPresent(PersonnelEmployeeDO::getEmploymentStatus, reqVO.getEmploymentStatus())
                .eqIfPresent(PersonnelEmployeeDO::getSiteManagerUserId, reqVO.getSiteManagerUserId())
                .apply(StrUtil.isNotBlank(reqVO.getDutyStatus()), "COALESCE(UPPER(TRIM(duty_status)), '') "
                        + ("ON_HOLD".equals(duty) ? "NOT IN" : "IN") + " ("
                        + java.util.stream.IntStream.range(0, dutyAliases.size()).mapToObj(index -> "{" + index + "}")
                                .collect(java.util.stream.Collectors.joining(", ")) + ")", dutyAliases.toArray())
                .orderByDesc(PersonnelEmployeeDO::getId));
    }

    default List<PersonnelEmployeeDO> selectActiveByDepartments(Collection<Long> deptIds, Integer limit) {
        return selectList(new LambdaQueryWrapperX<PersonnelEmployeeDO>()
                .in(PersonnelEmployeeDO::getDeptId, deptIds)
                .eq(PersonnelEmployeeDO::getEmploymentStatus, "ACTIVE")
                .orderByAsc(PersonnelEmployeeDO::getId)
                .last(limit != null, "LIMIT " + limit));
    }

    default List<PersonnelEmployeeDO> selectDuplicateCheckIndex() {
        return selectList(new LambdaQueryWrapperX<PersonnelEmployeeDO>()
                .select(PersonnelEmployeeDO::getId, PersonnelEmployeeDO::getChineseName,
                        PersonnelEmployeeDO::getEnglishName, PersonnelEmployeeDO::getNationality,
                        PersonnelEmployeeDO::getCompany));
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
