package cn.iocoder.yudao.module.personnel.service.cnprofile;

import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelTestScopes;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo.PersonnelCnProfileRespVO;
import cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo.PersonnelCnProfileSaveReqVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.cnprofile.PersonnelEmployeeCnProfileMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.framework.datapermission.PersonnelDataPermissionRule;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Lazy;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DICT_DATA_NOT_ENABLE;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DICT_DATA_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({PersonnelCnProfileServiceImpl.class, PersonnelAccessGuard.class,
        org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration.class,
        PersonnelCnProfileServiceImplTest.PermissionTestConfiguration.class})
class PersonnelCnProfileServiceImplTest extends BaseDbUnitTest {

    @Resource private PersonnelCnProfileService service;
    @Resource private PersonnelEmployeeMapper employeeMapper;
    @Resource private PersonnelEmployeeCnProfileMapper profileMapper;
    @MockitoBean private PermissionCommonApi permissionApi;
    @MockitoBean private PersonnelScopeResolver scopeResolver;
    @MockitoBean private DictDataApi dictDataApi;

    @BeforeEach
    void setUp() {
        when(scopeResolver.resolve()).thenAnswer(invocation -> PersonnelTestScopes.resolve(permissionApi));
        TenantContextHolder.setTenantId(1L);
        login();
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setAll(true));
        when(permissionApi.hasAnyPermissions(eq(7L), any(String.class))).thenReturn(true);
        when(dictDataApi.getDictDataList("personnel_cn_attribute"))
                .thenReturn(List.of(new DictDataRespDTO().setValue("CNPC").setLabel("中石油")));
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void exportAuditBizNoIsNumericSoTheOperateLogIsWritten() throws Exception {
        // LogRecordServiceImpl parses bizNo with Long.parseLong and drops the audit row otherwise.
        com.mzt.logapi.starter.annotation.LogRecord logRecord = PersonnelCnProfileServiceImpl.class
                .getMethod("exportCnReport", jakarta.servlet.http.HttpServletResponse.class)
                .getAnnotation(com.mzt.logapi.starter.annotation.LogRecord.class);
        assertDoesNotThrow(() -> Long.parseLong(logRecord.bizNo()));
    }

    @Test
    void saveUpsertsAndClearsNullableFieldsWithoutChangingProfileId() {
        PersonnelEmployeeDO employee = employee(12L);
        PersonnelCnProfileSaveReqVO req = request(employee.getId());
        req.setPersonnelAttribute("NON_CNPC");
        req.setEnterpriseName(" Company ");
        req.setHrAffiliatedUnit("Unit");
        req.setRotationCycle("90/30");
        service.saveCnProfile(req);
        PersonnelEmployeeCnProfileDO first = service.getCnProfileByEmployee(employee.getId());
        assertEquals("Company", first.getEnterpriseName());
        req.setPersonnelAttribute("CNPC");
        req.setEnterpriseName(" ");
        req.setHrAffiliatedUnit(null);
        req.setRotationCycle("");
        req.setIsInProjectCountry(false);
        req.setReportedCampName(null);
        service.saveCnProfile(req);
        PersonnelEmployeeCnProfileDO updated = service.getCnProfileByEmployee(employee.getId());
        assertEquals(first.getId(), updated.getId());
        assertEquals("CNPC", updated.getPersonnelAttribute());
        assertNull(updated.getEnterpriseName());
        assertNull(updated.getHrAffiliatedUnit());
        assertNull(updated.getRotationCycle());
        assertNull(updated.getReportedCampName());
        assertEquals(1L, profileMapper.selectCount());
        verify(dictDataApi).validateDictDataList("personnel_cn_attribute", List.of("NON_CNPC"));
        verify(dictDataApi).validateDictDataList("personnel_cn_attribute", List.of("CNPC"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"NON_CNPC", "CENTRAL_SOE", "PRIVATE_ENTERPRISE"})
    void enterpriseIsRequiredForTheThreeEnterpriseAttributes(String attribute) {
        PersonnelCnProfileSaveReqVO req = request(employee(12L).getId());
        req.setPersonnelAttribute(attribute);
        req.setEnterpriseName("  ");
        assertCode(CN_PROFILE_ENTERPRISE_NAME_REQUIRED.getCode(), () -> service.saveCnProfile(req));
        assertEquals(0L, profileMapper.selectCount());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CNPC", "EXPERT", "VISITOR", "CUSTOM_ATTRIBUTE"})
    void otherDictionaryAttributesAllowMissingEnterpriseRotationAndHrUnit(String attribute) {
        PersonnelCnProfileSaveReqVO req = request(employee(12L).getId());
        req.setPersonnelAttribute(attribute);
        service.saveCnProfile(req);
        assertNull(service.getCnProfileByEmployee(req.getEmployeeId()).getEnterpriseName());
        verify(dictDataApi).validateDictDataList("personnel_cn_attribute", List.of(attribute));
    }

    @Test
    void invalidAndDisabledDictionaryValuesAreRejected() {
        PersonnelCnProfileSaveReqVO req = request(employee(12L).getId());
        doThrow(exception(DICT_DATA_NOT_EXISTS)).when(dictDataApi)
                .validateDictDataList("personnel_cn_attribute", List.of("CNPC"));
        assertCode(CN_PROFILE_ATTRIBUTE_INVALID.getCode(), () -> service.saveCnProfile(req));
        doThrow(exception(DICT_DATA_NOT_ENABLE, "中石油")).when(dictDataApi)
                .validateDictDataList("personnel_cn_attribute", List.of("CNPC"));
        assertCode(CN_PROFILE_ATTRIBUTE_INVALID.getCode(), () -> service.saveCnProfile(req));
        assertEquals(0L, profileMapper.selectCount());
    }

    @Test
    void nationalityAndCampAreValidatedBeforeWriting() {
        PersonnelEmployeeDO employee = employee(12L);
        employee.setNationality("Nigerien");
        employeeMapper.updateById(employee);
        PersonnelCnProfileSaveReqVO req = request(employee.getId());
        assertCode(CN_PROFILE_NATIONALITY_INVALID.getCode(), () -> service.saveCnProfile(req));
        employee.setNationality("Chinese");
        employeeMapper.updateById(employee);
        req.setReportedCampName("  ");
        assertCode(CN_PROFILE_REPORTED_CAMP_REQUIRED.getCode(), () -> service.saveCnProfile(req));
        req.setIsInProjectCountry(false);
        service.saveCnProfile(req);
        assertNull(service.getCnProfileByEmployee(employee.getId()).getReportedCampName());
    }

    @Test
    void requiredFieldsAndLengthsAreValidatedAtServiceBoundary() {
        PersonnelCnProfileSaveReqVO req = request(employee(12L).getId());
        req.setDomesticPhone(" ");
        assertThrows(ConstraintViolationException.class, () -> service.saveCnProfile(req));
        req.setDomesticPhone("13812345678");
        req.setDepartmentName("x".repeat(129));
        assertThrows(ConstraintViolationException.class, () -> service.saveCnProfile(req));
        req.setDepartmentName("Production");
        req.setIsInProjectCountry(null);
        assertThrows(ConstraintViolationException.class, () -> service.saveCnProfile(req));
    }

    @Test
    void softDeletedProfileDoesNotBlockRecreation() {
        PersonnelCnProfileSaveReqVO req = request(employee(12L).getId());
        service.saveCnProfile(req);
        Long firstId = service.getCnProfileByEmployee(req.getEmployeeId()).getId();
        profileMapper.deleteById(firstId);
        assertNull(service.getCnProfileByEmployee(req.getEmployeeId()));
        service.saveCnProfile(req);
        assertNotEquals(firstId, service.getCnProfileByEmployee(req.getEmployeeId()).getId());
        assertEquals(1L, profileMapper.selectCount());
    }

    @Test
    void writesRequireHrPermissionAndDepartmentScopeEvenForSiteManager() {
        PersonnelEmployeeDO employee = employee(99L);
        employee.setSiteManagerUserId(7L);
        employeeMapper.updateById(employee);
        PersonnelCnProfileSaveReqVO req = request(employee.getId());
        scope(Set.of(12L), true);
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.saveCnProfile(req));
        scope(Set.of(99L), false);
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:hr-edit")).thenReturn(false);
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.saveCnProfile(req));
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:hr-edit")).thenReturn(true);
        service.saveCnProfile(req);
        SecurityContextHolder.clearContext();
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.saveCnProfile(req));
    }

    @Test
    void profileReadsRetainTenantFilteringAndReportHonorsEmployeeScope() throws Exception {
        PersonnelEmployeeDO employee = employee(99L);
        service.saveCnProfile(request(employee.getId()));
        scope(Set.of(12L), false);
        assertNotNull(service.getCnProfileByEmployee(employee.getId()));
        assertReportRowCount(0);
        scope(Set.of(99L), false);
        assertNotNull(service.getCnProfileByEmployee(employee.getId()));
        assertReportRowCount(1);
        TenantContextHolder.setTenantId(2L);
        assertNull(service.getCnProfileByEmployee(employee.getId()));
        assertCode(EMPLOYEE_NOT_EXISTS.getCode(), () -> service.saveCnProfile(request(employee.getId())));
        assertReportRowCount(0);
    }

    @Test
    void xlsxKeepsThe22TemplateHeadersFullSensitiveFieldsAndCalendarDerivedValues() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Africa/Niamey"));
        PersonnelEmployeeDO tomorrow = reportEmployee("Before birthday", today.minusYears(30).plusDays(1));
        PersonnelCnProfileSaveReqVO leave = request(tomorrow.getId());
        leave.setIsInProjectCountry(false);
        leave.setDepartureAbroadDate(LocalDate.of(2025, 5, 6));
        service.saveCnProfile(leave);
        reportEmployee("On birthday", today.minusYears(30));
        reportEmployee("After birthday", today.minusYears(30).minusDays(1));
        reportEmployee("Unknown birthday", null);
        PersonnelEmployeeDO foreign = reportEmployee("Foreign", today.minusYears(30));
        foreign.setNationality("Nigerien");
        employeeMapper.updateById(foreign);
        MockHttpServletResponse response = new MockHttpServletResponse();
        service.exportCnReport(response);
        assertTrue(response.getHeader("Content-Disposition").contains(".xlsx"));
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            var sheet = workbook.getSheetAt(0);
            assertEquals(22, sheet.getRow(0).getLastCellNum());
            List<String> headers = List.of("*人员属性(中石油、非中石油）", "*企业名称\n（人员属性为“非中石油”时，必，填报人事关系所在单位名称）",
                    "*姓名", "*血型", "*性别", "*年龄", "*身份证号码", "出生年月", "*护照号码", "*人员是否在项目所在国家",
                    "*国内手机号", "*所在营地\n（如果人员在项目所在国家，必须填写所在营地，并与营地信息中营地名称保持一致）",
                    "所在国地区（州/直辖市）", "所在国城市", "*部门名称", "*职位", "国内常住省（直辖市）",
                    "市、区县、街道、小区等具体地址", "*人事关系所在单位", "出国日期", "*轮休周期", "备注");
            for (int i = 0; i < headers.size(); i++) {
                assertEquals(headers.get(i), cell(sheet.getRow(0), i));
            }
            assertEquals(4, sheet.getLastRowNum());
            Row first = sheet.getRow(1);
            assertEquals("中石油", cell(first, 0));
            assertEquals("Before birthday", cell(first, 2));
            assertEquals("O", cell(first, 3));
            assertEquals("男", cell(first, 4));
            assertEquals("29", cell(first, 5));
            assertEquals("11010519900101001X", cell(first, 6));
            assertEquals(tomorrow.getBirthDate().toString().substring(0, 7), cell(first, 7));
            assertEquals("AB123456", cell(first, 8));
            assertEquals("否", cell(first, 9));
            assertEquals("13812345678", cell(first, 10));
            assertEquals("", cell(first, 11));
            assertEquals("2025-05-06", cell(first, 19));
            assertEquals("30", cell(sheet.getRow(2), 5));
            assertEquals("30", cell(sheet.getRow(3), 5));
            assertEquals("是", cell(sheet.getRow(2), 9));
            assertEquals("Camp A", cell(sheet.getRow(2), 11));
            assertEquals("", cell(sheet.getRow(4), 5));
            assertEquals("", cell(sheet.getRow(4), 7));
        }
    }

    @Test
    void ordinaryJsonMasksDomesticPhoneAndPreservesSnowflakeStrings() {
        PersonnelCnProfileSaveReqVO req = request(employee(12L).getId());
        service.saveCnProfile(req);
        var mapper = JsonMapper.builder().addModule(new YudaoJacksonAutoConfiguration().timestampSupportModuleBean()).build();
        var response = BeanUtils.toBean(service.getCnProfileByEmployee(req.getEmployeeId()), PersonnelCnProfileRespVO.class);
        var json = mapper.readTree(mapper.writeValueAsString(response));
        assertEquals("138****5678", json.get("domesticPhone").asString());
        assertTrue(json.get("id").isString());
        assertTrue(json.get("employeeId").isString());
        assertEquals(req.getEmployeeId().toString(), json.get("employeeId").asString());
        assertEquals("13812345678", service.getCnProfileByEmployee(req.getEmployeeId()).getDomesticPhone());
    }

    @Test
    void editingPositionFromMaskedProfilePreservesDomesticPhone() {
        PersonnelEmployeeDO employee = employee(12L);
        service.saveCnProfile(request(employee.getId()));
        var mapper = JsonMapper.builder()
                .addModule(new YudaoJacksonAutoConfiguration().timestampSupportModuleBean()).build();
        var json = mapper.readTree(mapper.writeValueAsString(BeanUtils.toBean(
                service.getCnProfileByEmployee(employee.getId()), PersonnelCnProfileRespVO.class)));
        assertEquals("138****5678", json.get("domesticPhone").asString());
        var form = JsonMapper.builder().disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build().treeToValue(json, PersonnelCnProfileSaveReqVO.class);
        form.setCnPosition("Senior Engineer");

        service.saveCnProfile(form);

        PersonnelEmployeeCnProfileDO saved = service.getCnProfileByEmployee(employee.getId());
        assertEquals("13812345678", saved.getDomesticPhone());
        assertEquals("Senior Engineer", saved.getCnPosition());
    }

    private PersonnelEmployeeDO employee(Long deptId) {
        PersonnelEmployeeDO employee = new PersonnelEmployeeDO();
        employee.setDeptId(deptId);
        employee.setEnglishName("Test Employee");
        employee.setNationality("Chinese");
        employeeMapper.insert(employee);
        return employee;
    }

    private PersonnelEmployeeDO reportEmployee(String name, LocalDate birthDate) {
        PersonnelEmployeeDO employee = employee(12L);
        employee.setChineseName(name);
        employee.setBirthDate(birthDate);
        employee.setSex(1);
        employee.setBloodType("O");
        employee.setChinaIdNo("11010519900101001X");
        employee.setPassportNo("AB123456");
        employeeMapper.updateById(employee);
        service.saveCnProfile(request(employee.getId()));
        return employee;
    }

    private PersonnelCnProfileSaveReqVO request(Long employeeId) {
        PersonnelCnProfileSaveReqVO req = new PersonnelCnProfileSaveReqVO();
        req.setEmployeeId(employeeId);
        req.setPersonnelAttribute("CNPC");
        req.setDepartmentName("Production");
        req.setCnPosition("Engineer");
        req.setDomesticPhone("13812345678");
        req.setIsInProjectCountry(true);
        req.setReportedCampName("Camp A");
        return req;
    }

    private void assertReportRowCount(int count) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        service.exportCnReport(response);
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals(count, workbook.getSheetAt(0).getLastRowNum());
        }
    }

    private String cell(Row row, int index) {
        return new DataFormatter().formatCellValue(row.getCell(index));
    }

    private void login() {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue()),
                new MockHttpServletRequest());
    }

    private void scope(Set<Long> deptIds, boolean self) {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(deptIds).setSelf(self));
        login();
    }

    private void assertCode(Integer code, org.junit.jupiter.api.function.Executable action) {
        assertEquals(code, assertThrows(ServiceException.class, action).getCode());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class PermissionTestConfiguration {

        @Bean
        @Lazy(false)
        TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }

        @Bean
        @Lazy(false)
        DataPermissionRuleHandler permissionHandler(MybatisPlusInterceptor interceptor, PersonnelScopeResolver scopeResolver) {
            DataPermissionRuleHandler handler = new DataPermissionRuleHandler(new DataPermissionRuleFactoryImpl(
                    List.of(new PersonnelDataPermissionRule(scopeResolver))));
            MyBatisUtils.addInterceptor(interceptor, new DataPermissionInterceptor(handler), 0);
            return handler;
        }

    }

}
