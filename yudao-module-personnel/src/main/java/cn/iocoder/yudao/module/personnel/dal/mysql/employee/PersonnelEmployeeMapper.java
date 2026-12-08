package cn.iocoder.yudao.module.personnel.dal.mysql.employee;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageReqVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import lombok.Data;
import org.apache.ibatis.annotations.*;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import static cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils.escapeLike;

@Mapper
public interface PersonnelEmployeeMapper extends BaseMapperX<PersonnelEmployeeDO> {

    default com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<PersonnelEmployeeDO> rosterQuery(PersonnelEmployeePageReqVO req,
            Collection<Long> deptIds, LocalDate minBirthDate, LocalDate maxBirthDate,
            LocalDate cnVacationCutoff, LocalDate otherVacationCutoff) {
        String keyword = StrUtil.isBlank(req.getKeyword()) ? null : "%" + escapeLike(req.getKeyword().trim()) + "%";
        return new LambdaQueryWrapperX<PersonnelEmployeeDO>()
                .inIfPresent(PersonnelEmployeeDO::getDeptId, deptIds)
                .eqIfPresent(PersonnelEmployeeDO::getPlant, req.getPlant())
                .eqIfPresent(PersonnelEmployeeDO::getArea, req.getArea())
                .eqIfPresent(PersonnelEmployeeDO::getWorkLocation, req.getWorkLocation())
                .eqIfPresent(PersonnelEmployeeDO::getPersonnelType, req.getPersonnelType())
                .eqIfPresent(PersonnelEmployeeDO::getCompany, req.getCompany())
                .eqIfPresent(PersonnelEmployeeDO::getNationality, req.getNationality())
                .eqIfPresent(PersonnelEmployeeDO::getDutyStatus, req.getDutyStatus())
                .apply("deleted = 0")
                .eq(!Boolean.TRUE.equals(req.getIncludeDemobilized()), PersonnelEmployeeDO::getEmploymentStatus, "ACTIVE")
                .ge(minBirthDate != null, PersonnelEmployeeDO::getBirthDate, minBirthDate)
                .le(maxBirthDate != null, PersonnelEmployeeDO::getBirthDate, maxBirthDate)
                .and(keyword != null, q -> q
                        .apply("LOWER(employee_no) LIKE LOWER({0}) ESCAPE '!'", keyword)
                        .or().apply("LOWER(chinese_name) LIKE LOWER({0}) ESCAPE '!'", keyword)
                        .or().apply("LOWER(english_name) LIKE LOWER({0}) ESCAPE '!'", keyword))
                .and(cnVacationCutoff != null, q -> q
                        .eq(PersonnelEmployeeDO::getEmploymentStatus, "ACTIVE")
                        .in(PersonnelEmployeeDO::getDutyStatus, List.of("ON_DUTY_DAY", "ON_DUTY_NIGHT"))
                        .and(d -> d.eq(PersonnelEmployeeDO::getNationality, "Chinese")
                                .le(PersonnelEmployeeDO::getShiftArrivalDate, cnVacationCutoff)
                                .or(o -> o.ne(PersonnelEmployeeDO::getNationality, "Chinese")
                                        .le(PersonnelEmployeeDO::getShiftArrivalDate, otherVacationCutoff))));
    }

    default PageResult<PersonnelEmployeeDO> selectEmployeePage(PersonnelEmployeePageReqVO req,
            Collection<Long> deptIds, LocalDate minBirthDate, LocalDate maxBirthDate,
            LocalDate cnVacationCutoff, LocalDate otherVacationCutoff) {
        return selectPage(req, rosterQuery(req, deptIds, minBirthDate, maxBirthDate,
                cnVacationCutoff, otherVacationCutoff).orderByAsc(PersonnelEmployeeDO::getId));
    }

    default List<PersonnelEmployeeDO> selectListByEmployeeNos(Collection<String> employeeNos) {
        return employeeNos.isEmpty() ? List.of() : selectList(PersonnelEmployeeDO::getEmployeeNo, employeeNos);
    }

    @Select("SELECT plant, area, COUNT(*) AS totalActiveCount, "
            + "SUM(CASE WHEN duty_status IN ('ON_DUTY_DAY', 'ON_DUTY_NIGHT') THEN 1 ELSE 0 END) AS onDutyCount "
            + "FROM personnel_employee ${ew.customSqlSegment} GROUP BY plant, area")
    List<SummaryStat> selectSummaryStats(@Param(Constants.WRAPPER) Wrapper<PersonnelEmployeeDO> query);

    @Data
    class SummaryStat {
        private String plant;
        private String area;
        private long totalActiveCount;
        private long onDutyCount;
    }
}
