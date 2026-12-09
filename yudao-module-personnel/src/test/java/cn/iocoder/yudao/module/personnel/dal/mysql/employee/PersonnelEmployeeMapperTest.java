package cn.iocoder.yudao.module.personnel.dal.mysql.employee;

import cn.iocoder.yudao.module.personnel.PersonnelV2TestSupport;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageReqVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.archive.PersonnelDailyArchiveDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class PersonnelEmployeeMapperTest extends PersonnelV2TestSupport {
    @Test
    void snowflakeCalendarDateAndTenantRoundTrip() {
        var employee = insert("E1");
        assertTrue(employee.getId() > 9007199254740991L);
        assertEquals(1L, employee.getTenantId()); assertFalse(employee.getDeleted());
        assertEquals(LocalDate.of(1974, 12, 8), employee.getBirthDate());
        assertEquals(1, employeeMapper.selectListByEmployeeNos(List.of("E1")).size());
        assertTrue(employeeMapper.selectListByEmployeeNos(List.of()).isEmpty());
        TenantContextHolder.setTenantId(2L);
        assertNull(employeeMapper.selectById(employee.getId()));
        assertTrue(employeeMapper.selectListByEmployeeNos(List.of("E1")).isEmpty());
    }

    @Test
    void filtersStayInSqlAndTotalsMatchPageSize() {
        var first = insert("E1"); var second = insert("E2");
        second.setDutyStatus("ON_DUTY_NIGHT"); second.setNationality("Nigerien");
        second.setShiftArrivalDate(TODAY.minusDays(28)); employeeMapper.updateById(second);
        var req = new PersonnelEmployeePageReqVO(); req.setPageSize(1); req.setDutyStatus("ON_DUTY_NIGHT");
        var page = employeeMapper.selectPage(req, employeeMapper.rosterQuery(req, List.of(102L), null, null,
                TODAY.minusMonths(2).plusDays(7), TODAY.minusDays(28)).orderByAsc(PersonnelEmployeeDO::getId));
        assertEquals(1, page.getTotal()); assertEquals(second.getId(), page.getList().getFirst().getId());
        req.setDutyStatus("ON_HOLD");
        assertEquals(0, employeeMapper.selectPage(req, employeeMapper.rosterQuery(req, null, null, null, null, null)).getTotal());
        req.setDutyStatus(null); req.setKeyword("E%");
        assertEquals(0, employeeMapper.selectPage(req, employeeMapper.rosterQuery(req, null, null, null, null, null)).getTotal());
        req.setKeyword("zhang");
        assertEquals(2, employeeMapper.selectPage(req, employeeMapper.rosterQuery(req, null, null, null, null, null)).getTotal());
        req.setKeyword(null); req.setPersonnelType("PURE_CONTRACTOR");
        assertEquals(0, employeeMapper.selectPage(req, employeeMapper.rosterQuery(req, null, null, null, null, null)).getTotal());
        req.setPersonnelType(null); req.setCompany("CPTDC"); req.setWorkLocation("CPF");
        assertEquals(2, employeeMapper.selectPage(req, employeeMapper.rosterQuery(req, null, null, null, null, null)).getTotal());
        // Certificate filter: specific cert (in multi-cert string) and NONE/无
        first.setCertificates("电工证, 气体检测员证 (AGT)");
        employeeMapper.updateById(first);
        req.setCertificate("电工证");
        assertEquals(1, employeeMapper.selectPage(req, employeeMapper.rosterQuery(req, null, null, null, null, null)).getTotal());
        req.setCertificate("气体检测员证 (AGT)");
        assertEquals(1, employeeMapper.selectPage(req, employeeMapper.rosterQuery(req, null, null, null, null, null)).getTotal());
        req.setCertificate("无");
        assertEquals(1, employeeMapper.selectPage(req, employeeMapper.rosterQuery(req, null, null, null, null, null)).getTotal());
        req.setCertificate("焊工证");
        assertEquals(0, employeeMapper.selectPage(req, employeeMapper.rosterQuery(req, null, null, null, null, null)).getTotal());
    }

    @Test
    void pendingStatusUpdateIsConditionalAndArchiveIsAppendOnlyAndTenantScoped() {
        var employee = insert("E1"); var transfer = pending(employee);
        assertTrue(transferMapper.selectActivePendingEmployeeIds(List.of(employee.getId())).contains(employee.getId()));
        transfer.setStatus("ACCEPTED");
        assertEquals(1, transferMapper.updateStatusFromPending(transfer));
        assertEquals(0, transferMapper.updateStatusFromPending(transfer));
        assertTrue(transferMapper.selectActivePendingEmployeeIds(List.of(employee.getId())).isEmpty());
        var archive = new PersonnelDailyArchiveDO();
        archive.setArchiveDate(TODAY); archive.setEmployeeId(employee.getId()); archive.setEmployeeNo("E1");
        archive.setEnglishName("Zhang San"); archive.setDeptId(102L); archive.setDepartmentName("管道部");
        archive.setArea("Goumeri"); archive.setWorkLocation("CPF"); archive.setCompany("CPTDC"); archive.setPersonnelType("OWN_DIRECT");
        archive.setPosition("Engineer"); archive.setNationality("Chinese"); archive.setSex(1); archive.setAgeOnDate(52);
        archive.setDutyStatus("ON_DUTY_DAY"); archive.setEmploymentStatus("ACTIVE"); archive.setCapturedAt(clock.now()); archive.setIsLate(false);
        archiveMapper.insertBatch(List.of(archive));
        assertEquals(1, archiveMapper.countByArchiveDate(TODAY));
        TenantContextHolder.setTenantId(2L);
        assertEquals(0, archiveMapper.countByArchiveDate(TODAY));
    }
    @Test
    void transferPagingUsesSourceTargetAreaAndReadOnlyTimelines() {
        var employee = insert("E1"); var transfer = pending(employee);
        var areaRead = new cn.iocoder.yudao.module.personnel.service.security.PersonnelScope.Scope(
                java.util.Set.of(), java.util.Set.of(), java.util.Set.of("Goumeri"), false, true);
        var chief = new cn.iocoder.yudao.module.personnel.service.security.PersonnelScope(
                List.of(areaRead), List.of(), false, false, false);
        var page = new cn.iocoder.yudao.framework.common.pojo.PageParam();
        assertEquals(0, transferMapper.selectTransferPage(page, "INCOMING", null, null, 9L, chief).getTotal());
        assertEquals(0, transferMapper.selectTransferPage(page, "TIMELINE", null, null, 9L, chief).getTotal());
        transfer.setStatus("ACCEPTED"); transferMapper.updateStatusFromPending(transfer);
        assertEquals(1, transferMapper.selectTransferPage(page, "TIMELINE", null, null, 9L, chief).getTotal());
        assertEquals(0, transferMapper.selectTransferPage(page, "TIMELINE", null, null, 9L,
                cn.iocoder.yudao.module.personnel.service.security.PersonnelScope.NONE).getTotal());
        var write = new cn.iocoder.yudao.module.personnel.service.security.PersonnelScope.Scope(
                java.util.Set.of(102L), java.util.Set.of("PLANT_1"), java.util.Set.of(), true);
        var maintainer = new cn.iocoder.yudao.module.personnel.service.security.PersonnelScope(
                List.of(write), List.of(write), true, false, false);
        assertEquals(1, transferMapper.selectTransferPage(page, "OUTGOING", null, null, 9L, maintainer).getTotal());
        assertEquals(0, transferMapper.selectTransferPage(page, "INCOMING", null, null, 9L, maintainer).getTotal());
    }

}
