package cn.iocoder.yudao.module.personnel.dal.mysql.employee;

import cn.hutool.core.util.StrUtil;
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
        return rosterQuery(req, deptIds, minBirthDate, maxBirthDate, cnVacationCutoff, otherVacationCutoff,
                Boolean.TRUE.equals(req.getIncludeDemobilized()));
    }

    default com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<PersonnelEmployeeDO> rosterQuery(PersonnelEmployeePageReqVO req,
            Collection<Long> deptIds, LocalDate minBirthDate, LocalDate maxBirthDate,
            LocalDate cnVacationCutoff, LocalDate otherVacationCutoff, boolean includeDemobilized) {
        String keyword = StrUtil.isBlank(req.getKeyword()) ? null : "%" + escapeLike(req.getKeyword().trim()) + "%";
        String certRaw = StrUtil.trimToNull(req.getCertificate());
        boolean certNone = "NONE".equalsIgnoreCase(certRaw) || "无".equals(certRaw);
        String certTokenLike = (certRaw == null || certNone) ? null : "%, " + escapeLike(certRaw) + ", %";
        return new LambdaQueryWrapperX<PersonnelEmployeeDO>()
                .inIfPresent(PersonnelEmployeeDO::getDeptId, deptIds)
                .eqIfPresent(PersonnelEmployeeDO::getPlant, StrUtil.trimToNull(req.getPlant()))
                .eqIfPresent(PersonnelEmployeeDO::getArea, StrUtil.trimToNull(req.getArea()))
                .eqIfPresent(PersonnelEmployeeDO::getWorkLocation, StrUtil.trimToNull(req.getWorkLocation()))
                .eqIfPresent(PersonnelEmployeeDO::getPersonnelType, StrUtil.trimToNull(req.getPersonnelType()))
                .eqIfPresent(PersonnelEmployeeDO::getCompany, StrUtil.trimToNull(req.getCompany()))
                .eqIfPresent(PersonnelEmployeeDO::getNationality, StrUtil.trimToNull(req.getNationality()))
                .eqIfPresent(PersonnelEmployeeDO::getDutyStatus, StrUtil.trimToNull(req.getDutyStatus()))
                .apply("deleted = 0")
                .eq(!includeDemobilized, PersonnelEmployeeDO::getEmploymentStatus, "ACTIVE")
                .ge(minBirthDate != null, PersonnelEmployeeDO::getBirthDate, minBirthDate)
                .le(maxBirthDate != null, PersonnelEmployeeDO::getBirthDate, maxBirthDate)
                .and(certNone, q -> q.isNull(PersonnelEmployeeDO::getCertificates)
                        .or().apply("TRIM(certificates) = ''"))
                .apply(certTokenLike != null, "LOWER(CONCAT(', ', certificates, ', ')) LIKE LOWER({0}) ESCAPE '!'", certTokenLike)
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

    default List<PersonnelEmployeeDO> selectListByEmployeeNos(Collection<String> employeeNos) {
        return employeeNos.isEmpty() ? List.of() : selectList(PersonnelEmployeeDO::getEmployeeNo, employeeNos);
    }

    @Select("SELECT plant, area, dept_id AS deptId, COUNT(*) AS totalActiveCount, "
            + "SUM(CASE WHEN duty_status IN ('ON_DUTY_DAY', 'ON_DUTY_NIGHT') THEN 1 ELSE 0 END) AS onDutyCount, "
            + "SUM(CASE WHEN duty_status IN ('ON_DUTY_DAY', 'ON_DUTY_NIGHT') AND nationality = 'Chinese' THEN 1 ELSE 0 END) AS onDutyChineseCount, "
            + "SUM(CASE WHEN duty_status IN ('ON_DUTY_DAY', 'ON_DUTY_NIGHT') AND nationality = 'Nigerien' THEN 1 ELSE 0 END) AS onDutyNigerienCount, "
            + "SUM(CASE WHEN duty_status IN ('ON_DUTY_DAY', 'ON_DUTY_NIGHT') AND (nationality IS NULL OR nationality NOT IN ('Chinese', 'Nigerien')) THEN 1 ELSE 0 END) AS onDutyInternationalCount, "
            + "SUM(CASE WHEN duty_status = 'ON_LEAVE' THEN 1 ELSE 0 END) AS onLeaveCount, "
            + "SUM(CASE WHEN duty_status = 'ON_LEAVE' AND nationality = 'Chinese' THEN 1 ELSE 0 END) AS onLeaveChineseCount, "
            + "SUM(CASE WHEN duty_status = 'ON_LEAVE' AND nationality = 'Nigerien' THEN 1 ELSE 0 END) AS onLeaveNigerienCount, "
            + "SUM(CASE WHEN duty_status = 'ON_LEAVE' AND (nationality IS NULL OR nationality NOT IN ('Chinese', 'Nigerien')) THEN 1 ELSE 0 END) AS onLeaveInternationalCount, "
            + "SUM(CASE WHEN duty_status = 'ON_HOLD' THEN 1 ELSE 0 END) AS onHoldCount "
            + "FROM personnel_employee ${ew.customSqlSegment} GROUP BY plant, area, dept_id")
    List<SummaryStat> selectSummaryStats(@Param(Constants.WRAPPER) Wrapper<PersonnelEmployeeDO> query);

    @Data
    class SummaryStat {
        private String plant;
        private String area;
        private Long deptId;
        private long totalActiveCount;
        private long onDutyCount;
        private long onDutyChineseCount;
        private long onDutyNigerienCount;
        private long onDutyInternationalCount;
        private long onLeaveCount;
        private long onLeaveChineseCount;
        private long onLeaveNigerienCount;
        private long onLeaveInternationalCount;
        private long onHoldCount;
    }
}
