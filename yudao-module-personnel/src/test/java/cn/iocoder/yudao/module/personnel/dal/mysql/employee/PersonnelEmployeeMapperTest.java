package cn.iocoder.yudao.module.personnel.dal.mysql.employee;

import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageReqVO;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.visa.PersonnelEmployeeVisaPermitDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.cnprofile.PersonnelEmployeeCnProfileMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.visa.PersonnelEmployeeVisaPermitMapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Lazy;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Import(PersonnelEmployeeMapperTest.TenantTestConfiguration.class)
class PersonnelEmployeeMapperTest extends BaseDbUnitTest {

    @Resource
    private PersonnelEmployeeMapper employeeMapper;
    @Resource
    private PersonnelEmployeeCnProfileMapper profileMapper;
    @Resource
    private PersonnelEmployeeVisaPermitMapper permitMapper;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void nativeSnowflakeAndTenantAndCalendarDateRoundTrip() {
        PersonnelEmployeeDO employee = insertEmployee(12L, "EMP1");
        assertTrue(employee.getId() > 9_007_199_254_740_991L);
        PersonnelEmployeeDO saved = employeeMapper.selectById(employee.getId());
        assertEquals(1L, saved.getTenantId());
        assertEquals(LocalDate.of(1990, 1, 2), saved.getBirthDate());
        assertFalse(saved.getDeleted());
        TenantContextHolder.setTenantId(2L);
        assertNull(employeeMapper.selectById(employee.getId()));
    }

    @Test
    void naturalKeyBatchLookups() {
        PersonnelEmployeeDO first = insertEmployee(12L, "EMP1");
        PersonnelEmployeeDO second = insertEmployee(13L, "EMP2");
        second.setPassportNo("P2");
        employeeMapper.updateById(second);
        insertEmployee(99L, "EMP3");
        assertEquals(2, employeeMapper.selectListByNaturalKeys(List.of(first.getEmployeeNo()),
                List.of(), List.of("P2"), List.of()).size());
        assertTrue(employeeMapper.selectListByNaturalKeys(List.of(), null, List.of(), null).isEmpty());
        TenantContextHolder.setTenantId(2L);
        assertTrue(employeeMapper.selectListByNaturalKeys(List.of("EMP1"), null, null, null).isEmpty());
    }

    @Test
    void cnReportJoinsBaseTablesAndExcludesDeletedAndOtherTenants() {
        PersonnelEmployeeDO employee = insertEmployee(12L, "EMP1");
        PersonnelEmployeeCnProfileDO profile = new PersonnelEmployeeCnProfileDO();
        profile.setEmployeeId(employee.getId());
        profile.setPersonnelAttribute("EXPERT");
        profile.setDepartmentName("Production");
        profile.setCnPosition("Engineer");
        profile.setDomesticPhone("13800000000");
        profile.setIsInProjectCountry(false);
        profileMapper.insert(profile);
        assertTrue(profile.getId() > 9_007_199_254_740_991L);
        var rows = employeeMapper.selectCnReport();
        assertEquals(1, rows.size());
        assertEquals(employee.getId(), rows.getFirst().getEmployeeId());
        assertEquals("Test", rows.getFirst().getEnglishName());
        assertEquals("EXPERT", rows.getFirst().getPersonnelAttribute());
        assertEquals(employee.getBirthDate(), rows.getFirst().getBirthDate());
        assertNull(rows.getFirst().getChinaIdNo());
        assertNull(rows.getFirst().getReportedCampName());
        TenantContextHolder.setTenantId(2L);
        assertTrue(employeeMapper.selectCnReport().isEmpty());
        TenantContextHolder.setTenantId(1L);
        profileMapper.deleteById(profile.getId());
        assertTrue(employeeMapper.selectCnReport().isEmpty());
    }

    @Test
    void currentPermitLookupKeepsHistorySeparate() {
        PersonnelEmployeeDO employee = insertEmployee(12L, "EMP1");
        PersonnelEmployeeVisaPermitDO history = new PersonnelEmployeeVisaPermitDO();
        history.setEmployeeId(employee.getId());
        history.setPermitCategory("WORK_PERMIT");
        history.setIsCurrent(false);
        permitMapper.insert(history);
        PersonnelEmployeeVisaPermitDO current = new PersonnelEmployeeVisaPermitDO();
        current.setEmployeeId(employee.getId());
        current.setPermitCategory("WORK_PERMIT");
        current.setIsCurrent(true);
        current.setExpiryDate(LocalDate.of(2027, 6, 1));
        permitMapper.insert(current);
        assertTrue(current.getId() > 9_007_199_254_740_991L);
        var saved = permitMapper.selectCurrentByEmployeeIdAndCategory(employee.getId(), "WORK_PERMIT");
        assertEquals(current.getId(), saved.getId());
        assertEquals(current.getExpiryDate(), saved.getExpiryDate());
        assertNull(permitMapper.selectCurrentByEmployeeIdAndCategory(employee.getId(), "ENTRY_VISA"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"employeeNo", "chineseName", "englishName"})
    void keywordMatchesOnlyRosterNamesAndNumberWithinAreaDepartmentAndTenant(String field) {
        PersonnelEmployeeDO target = insertEmployee(12L, "EMP1");
        PersonnelEmployeeDO wrongArea = insertEmployee(12L, "EMP2");
        PersonnelEmployeeDO wrongDept = insertEmployee(13L, "EMP3");
        PersonnelEmployeeDO deleted = insertEmployee(12L, "EMP4");
        TenantContextHolder.setTenantId(2L);
        PersonnelEmployeeDO wrongTenant = insertEmployee(12L, "EMP5");
        for (PersonnelEmployeeDO employee : List.of(target, wrongArea, wrongDept, deleted, wrongTenant)) {
            TenantContextHolder.setTenantId(employee == wrongTenant ? 2L : 1L);
            employee.setArea(employee == wrongArea ? "Goumeri Annex" : "Goumeri");
            cn.hutool.core.util.ReflectUtil.setFieldValue(employee, field, "MATCH-" + employee.getId());
            employeeMapper.updateById(employee);
        }
        TenantContextHolder.setTenantId(1L);
        employeeMapper.deleteById(deleted.getId());
        PersonnelEmployeeDO phoneOnly = insertEmployee(12L, "EMP6");
        phoneOnly.setArea("Goumeri");
        phoneOnly.setPhoneNo("PREFIX-MATCH-SUFFIX");
        employeeMapper.updateById(phoneOnly);
        PersonnelEmployeePageReqVO req = new PersonnelEmployeePageReqVO();
        req.setKeyword("MATCH");
        req.setArea("Goumeri");

        var page = employeeMapper.selectEmployeePage(req, List.of(12L));

        assertEquals(1L, page.getTotal());
        assertEquals(List.of(target.getId()), page.getList().stream().map(PersonnelEmployeeDO::getId).toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"LT-001", "lt001", "pierre", "pIeRrE", "%", "_", "!", "\\\\"})
    void keywordNormalizesNumbersAndMatchesNamesCaseInsensitivelyAndLiterally(String keyword) {
        var target = insertEmployee(12L, "LT001");
        target.setEnglishName("Pierre %_!\\\\ Test");
        employeeMapper.updateById(target);
        insertEmployee(12L, "OTHER");
        var req = new PersonnelEmployeePageReqVO();
        req.setKeyword(keyword);

        var page = employeeMapper.selectEmployeePage(req, List.of(12L));

        assertEquals(List.of(target.getId()), page.getList().stream().map(PersonnelEmployeeDO::getId).toList());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void blankKeywordDoesNotFilterAndPaginationStillOrdersById(String keyword) {
        insertEmployee(12L, "EMP1");
        PersonnelEmployeeDO last = insertEmployee(13L, "EMP2");
        PersonnelEmployeePageReqVO req = new PersonnelEmployeePageReqVO();
        req.setKeyword(keyword);
        req.setArea("");
        req.setPageSize(1);

        var page = employeeMapper.selectEmployeePage(req, null);

        assertEquals(2L, page.getTotal());
        assertEquals(List.of(last.getId()), page.getList().stream().map(PersonnelEmployeeDO::getId).toList());
    }

    @Test
    void pageQueryCombinesLegacyFiltersWithNewAreaAndKeyword() {
        PersonnelEmployeeDO target = insertEmployee(12L, "EMP1");
        target.setChineseName("测试甲");
        target.setArea("Sokor");
        target.setPlant("PLANT_1");
        target.setDutyStatus("ON_HOLD");
        target.setSiteManagerUserId(7L);
        employeeMapper.updateById(target);
        PersonnelEmployeePageReqVO req = new PersonnelEmployeePageReqVO();
        req.setEmployeeNo(" em-p 1 ");
        req.setNationality("CN");
        req.setPlant("PLANT_1");
        req.setArea("Sokor");
        req.setName("测试");
        req.setKeyword("EMP");
        req.setEmploymentStatus("ACTIVE");
        req.setDutyStatus("ON_HOLD");
        req.setSiteManagerUserId(7L);

        assertEquals(1L, employeeMapper.selectEmployeePage(req, List.of(12L)).getTotal());
        req.setDutyStatus("ON_DUTY_DAY");
        assertEquals(0L, employeeMapper.selectEmployeePage(req, List.of(12L)).getTotal());
    }

    @Test
    void summaryQueryBoundsActiveRowsAndKeepsDepartmentTenantAndDeleteFilters() {
        var first = insertEmployee(12L, "EMP1");
        insertEmployee(13L, "EMP2");
        var inactive = insertEmployee(12L, "EMP3");
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(inactive.getId()).setEmploymentStatus("DEMOBILIZED"));
        var deleted = insertEmployee(12L, "EMP4");
        employeeMapper.deleteById(deleted.getId());
        insertEmployee(99L, "EMP5");
        TenantContextHolder.setTenantId(2L);
        insertEmployee(12L, "EMP6");
        TenantContextHolder.setTenantId(1L);

        assertEquals(List.of(first.getId()), employeeMapper.selectActiveByDepartments(List.of(12L, 13L), 1)
                .stream().map(PersonnelEmployeeDO::getId).toList());
        assertEquals(2, employeeMapper.selectActiveByDepartments(List.of(12L, 13L), null).size());
    }

    private PersonnelEmployeeDO insertEmployee(Long deptId, String employeeNo) {
        PersonnelEmployeeDO employee = new PersonnelEmployeeDO();
        employee.setDeptId(deptId);
        employee.setEmployeeNo(employeeNo);
        employee.setEnglishName("Test");
        employee.setNationality("Chinese");
        employee.setBirthDate(LocalDate.of(1990, 1, 2));
        employeeMapper.insert(employee);
        return employee;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantTestConfiguration {

        @Bean
        @Lazy(false)
        TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }

    }

}
