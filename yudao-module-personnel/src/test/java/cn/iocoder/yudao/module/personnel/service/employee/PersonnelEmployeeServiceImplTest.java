package cn.iocoder.yudao.module.personnel.service.employee;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelTestScopes;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.visa.PersonnelEmployeeVisaPermitDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.cnprofile.PersonnelEmployeeCnProfileMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.visa.PersonnelEmployeeVisaPermitMapper;
import cn.iocoder.yudao.module.personnel.framework.datapermission.PersonnelDataPermissionRule;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.permission.dto.RoleRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({PersonnelEmployeeServiceImpl.class, PersonnelAccessGuard.class,
        org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration.class,
        PersonnelEmployeeServiceImplTest.PermissionTestConfiguration.class})
class PersonnelEmployeeServiceImplTest extends BaseDbUnitTest {

    @Resource private PersonnelEmployeeService service;
    @Resource private PersonnelEmployeeMapper employeeMapper;
    @Resource private PersonnelEmployeeCnProfileMapper profileMapper;
    @Resource private PersonnelEmployeeVisaPermitMapper permitMapper;
    @Resource private JdbcTemplate jdbcTemplate;
    @MockitoBean private AdminUserApi adminUserApi;
    @MockitoBean private ConfigApi configApi;
    @MockitoBean private PermissionCommonApi permissionApi;
    @MockitoBean private PersonnelScopeResolver scopeResolver;
    @MockitoBean private DeptApi deptApi;
    @MockitoBean private RoleApi roleApi;
    @MockitoBean private cn.iocoder.yudao.module.system.api.dict.DictDataApi dictDataApi;

    @BeforeEach
    void setUp() {
        when(scopeResolver.resolve()).thenAnswer(invocation -> PersonnelTestScopes.resolve(permissionApi));
        TenantContextHolder.setTenantId(1L);
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue()), new org.springframework.mock.web.MockHttpServletRequest());
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setAll(true));
        when(permissionApi.hasAnyPermissions(eq(7L), any(String.class))).thenReturn(true);
        when(configApi.getConfigValueByKey("personnel.area.plant-mapping"))
                .thenReturn("{\"Goumeri\":\"PLANT_1\",\"Sokor\":\"PLANT_1\",\"Faringa\":\"PLANT_1\",\"Koulele\":\"PLANT_2\",\"Dibeilla\":\"PLANT_2\"}");
        when(deptApi.getChildDeptList(anyLong())).thenReturn(List.of());
        when(deptApi.getParentDeptList(anyLong())).thenReturn(List.of());
        var dictionaries = mock(cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi.class);
        when(dictionaries.getDictDataList(anyString())).thenAnswer(call -> {
            java.util.Map<String, String> labels = switch ((String) call.getArgument(0)) {
                case "system_user_sex" -> java.util.Map.of("1", "男", "2", "女");
                case "personnel_nationality" -> java.util.Map.of("Chinese", "中国", "Nigerien", "尼日尔");
                case "personnel_duty_status" -> java.util.Map.of("ON_DUTY_DAY", "当班", "ON_LEAVE", "休假", "ON_HOLD", "待命");
                case "personnel_plant" -> java.util.Map.of("PLANT_1", "一厂", "PLANT_2", "二厂", "PLANT_3", "三厂");
                case "personnel_employment_status" -> java.util.Map.of("ACTIVE", "在职", "DEMOBILIZED", "已撤场");
                default -> java.util.Map.of();
            };
            return labels.entrySet().stream().map(entry -> new cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO()
                    .setValue(entry.getKey()).setLabel(entry.getValue())).toList();
        });
        cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils.init(dictionaries);
        cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils.clearCache();
        when(dictDataApi.getDictDataList("personnel_area")).thenReturn(
                List.of("Goumeri", "Sokor", "Faringa", "Koulele", "Dibeilla", "CustomArea").stream()
                        .map(value -> new cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO().setValue(value)).toList());
        doAnswer(call -> {
            java.util.Collection<String> values = call.getArgument(1);
            if (!Set.of("PLANT_1", "PLANT_2", "PLANT_3").containsAll(values)) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                        cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DICT_DATA_NOT_EXISTS);
            }
            return null;
        }).when(dictDataApi).validateDictDataList(eq("personnel_plant"), anyCollection());
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void provisionRequiresSystemRoleAssignmentPermissionBeforeCreatingAccount() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        when(permissionApi.hasAnyPermissions(7L, "system:permission:assign-user-role")).thenReturn(false);
        when(roleApi.getRole(21L)).thenReturn(new RoleRespDTO().setId(21L).setCode("custom_privileged").setStatus(0));
        when(adminUserApi.createUserForEmployee(any())).thenReturn(101L);

        assertCode(1_055_100_013, () -> service.provisionSystemAccount(provisionRequest(employee.getId())));
        verify(adminUserApi, never()).createUserForEmployee(any());
        assertNull(service.getEmployee(employee.getId()).getUserId());
    }

    @ParameterizedTest
    @NullSource
    @org.junit.jupiter.params.provider.EmptySource
    void provisionWithoutRolesDoesNotRequireSystemRoleAssignmentPermission(Set<Long> roles) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        when(permissionApi.hasAnyPermissions(7L, "system:permission:assign-user-role")).thenReturn(false);
        when(adminUserApi.createUserForEmployee(any())).thenReturn(101L);
        PersonnelProvisionAccountReqVO req = provisionRequest(employee.getId());
        req.setRoleIds(roles);

        assertEquals(101L, service.provisionSystemAccount(req));
        verifyNoInteractions(roleApi);
    }

    @ParameterizedTest
    @CsvSource({"Goumeri,PLANT_1", "Sokor,PLANT_1", "Faringa,PLANT_1", "Koulele,PLANT_2", "Dibeilla,PLANT_2"})
    void derivesPlantForRealAreas(String area, String plant) {
        PersonnelEmployeeCreateReqVO req = createRequest(12L);
        req.setArea(area);

        assertEquals(plant, service.getEmployee(service.createEmployee(req)).getPlant());
    }

    @ParameterizedTest
    @CsvSource({"On Vacation,ON_LEAVE", "Vacation,ON_LEAVE", "休假中,ON_LEAVE", "当班,ON_DUTY_DAY", "unknown,ON_HOLD", ",ON_HOLD"})
    void allFormWritesStoreCanonicalDutyStatus(String raw, String expected) {
        var req = createRequest(12L);
        req.setDutyStatus(raw);
        req.setSiteManagerUserId(7L);
        var saved = service.getEmployee(service.createEmployee(req));
        assertEquals(expected, saved.getDutyStatus());
        var update = updateRequest(saved);
        update.setDutyStatus(raw);
        service.updateEmployee(update);
        assertEquals(expected, service.getEmployee(saved.getId()).getDutyStatus());
        var site = new PersonnelEmployeeSiteUpdateReqVO();
        site.setId(saved.getId());
        site.setDutyStatus(raw);
        service.siteUpdateEmployee(site);
        assertEquals(expected, service.getEmployee(saved.getId()).getDutyStatus());
    }

    @ParameterizedTest
    @CsvSource({"false,ON_DUTY_DAY", "false,ON_LEAVE", "true,ON_DUTY_DAY", "true,ON_LEAVE"})
    void formUpdateWithoutDutyKeepsStoredDuty(boolean site, String duty) {
        var employee = insertEmployee(12L);
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setDutyStatus(duty).setSiteManagerUserId(7L));
        if (site) {
            var form = new PersonnelEmployeeSiteUpdateReqVO();
            form.setId(employee.getId());
            service.siteUpdateEmployee(form);
        } else {
            service.updateEmployee(updateRequest(employee));
        }
        assertEquals(duty, service.getEmployee(employee.getId()).getDutyStatus());
    }

    @ParameterizedTest
    @CsvSource({"尼日尔,Nigerien", "尼方,Nigerien", "Niger,Nigerien", "NE,Nigerien", "nigerien,Nigerien", "CN,Chinese", "中方,Chinese",
            "Nigérien,Nigerien", "Nigérienne,Nigerien"})
    void nationalitySaveFilterAndSummaryUseCanonicalValues(String raw, String expected) {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        var req = createRequest(12L);
        req.setNationality(raw);
        req.setDutyStatus("ON_DUTY_DAY");
        var saved = service.getEmployee(service.createEmployee(req));
        assertEquals(expected, saved.getNationality());
        var update = updateRequest(saved);
        update.setNationality(raw);
        service.updateEmployee(update);
        assertEquals(expected, service.getEmployee(saved.getId()).getNationality());
        var page = new PersonnelEmployeePageReqVO();
        page.setNationality(expected);
        assertEquals(1L, service.getEmployeePage(page).getTotal());
        var stats = service.getDeptSummary(12L).getGrandStats();
        assertEquals(1, "Chinese".equals(expected) ? stats.getDCn() : stats.getDNi());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Nigérien", "Nigérienne"})
    void summaryBucketsExistingAccentedNationalityAsNigerien(String nationality) {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        insertSummaryEmployee(12L, "Goumeri", "PLANT_1", nationality, "ON_DUTY_DAY");
        insertSummaryEmployee(12L, "Goumeri", "PLANT_1", nationality, "ON_LEAVE");
        var stats = service.getDeptSummary(12L).getGrandStats();
        assertEquals(1, stats.getDNi());
        assertEquals(1, stats.getVNi());
        assertEquals(0, stats.getDIn());
        assertEquals(0, stats.getVIn());
    }

    @Test
    void standbyFilterReturnsExactlySummaryStandbyIncludingLegacyValues() {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        for (String duty : java.util.Arrays.asList(null, "", " ", "unknown", "ON_HOLD", "当班", " on duty ", "ON_DUTY_DAY", "On Vacation", "休假", "ON_LEAVE")) {
            insertSummaryEmployee(12L, "Goumeri", "PLANT_1", "Chinese", duty);
        }
        var expected = service.getDeptSummary(12L).getRecords().stream()
                .filter(member -> "ON_HOLD".equals(member.getDutyStatus())).map(member -> member.getId()).sorted().toList();
        var req = new PersonnelEmployeePageReqVO();
        req.setDeptId(12L);
        req.setDutyStatus("ON_HOLD");
        assertEquals(expected, service.getEmployeePage(req).getList().stream().map(PersonnelEmployeeDO::getId).sorted().toList());
        assertEquals(5, expected.size());
    }

    @ParameterizedTest
    @CsvSource({" goumeri ,Goumeri,PLANT_1", " sOKor ,Sokor,PLANT_1", " kOUlele ,Koulele,PLANT_2", " customarea ,CustomArea,"})
    void areaWritesUseDictionaryValueBeforePlantDerivationAndFiltering(String raw, String area, String plant) {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        var req = createRequest(12L);
        req.setArea(raw);
        var saved = service.getEmployee(service.createEmployee(req));
        assertEquals(area, saved.getArea());
        assertEquals(plant, saved.getPlant());
        var page = new PersonnelEmployeePageReqVO();
        page.setArea(area);
        assertEquals(1L, service.getEmployeePage(page).getTotal());
        var record = service.getDeptSummary(12L).getRecords().getFirst();
        assertEquals(area, record.getArea());
        assertEquals(plant == null ? "UNASSIGNED" : plant, record.getPlant());
        var update = updateRequest(saved);
        update.setArea(" dIBEilla ");
        service.updateEmployee(update);
        assertEquals("Dibeilla", service.getEmployee(saved.getId()).getArea());
        assertEquals("PLANT_2", service.getEmployee(saved.getId()).getPlant());
    }

    @ParameterizedTest
    @CsvSource({"false,Goumeri,PLANT_2,PLANT_1", "true,Goumeri,,PLANT_1", "true,Goumeri,PLANT_2,PLANT_1",
            "false,Niamey,PLANT_2,PLANT_2", "true,Niamey,PLANT_2,PLANT_2", "true,Niamey,,",
            "false,,PLANT_2,PLANT_2", "true,,PLANT_2,PLANT_2", "true,,,"})
    void formPlantMappingOverridesExplicitPlantAndOtherwiseKeepsOnlySuppliedPlant(boolean update, String area, String plant, String expected) {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        Long id;
        if (update) {
            var saved = service.getEmployee(service.createEmployee(createRequest(12L)));
            var form = updateRequest(saved);
            form.setArea(area);
            form.setPlant(plant);
            service.updateEmployee(form);
            id = saved.getId();
        } else {
            var form = createRequest(12L);
            form.setArea(area);
            form.setPlant(plant);
            id = service.createEmployee(form);
        }
        assertEquals(expected, service.getEmployee(id).getPlant());
        assertEquals(expected == null ? "UNASSIGNED" : expected, service.getDeptSummary(12L).getRecords().getFirst().getPlant());
        if (expected != null) {
            var filter = new PersonnelEmployeePageReqVO();
            filter.setPlant(expected);
            assertEquals(1L, service.getEmployeePage(filter).getTotal());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOGUS", "一厂", "未分配厂区"})
    void formCreateAndUpdateRejectUnknownPlantCode(String badPlant) {
        var create = createRequest(12L);
        create.setArea("Niamey");
        create.setPlant(badPlant);
        assertCode(1_055_100_016, () -> service.createEmployee(create));

        var saved = service.getEmployee(service.createEmployee(createRequest(12L)));
        var update = updateRequest(saved);
        update.setArea("Niamey");
        update.setPlant(badPlant);
        assertCode(1_055_100_016, () -> service.updateEmployee(update));
        assertEquals("PLANT_1", service.getEmployee(saved.getId()).getPlant());

        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DICT_DATA_NOT_ENABLE, "二厂"))
                .when(dictDataApi).validateDictDataList("personnel_plant", List.of("PLANT_2"));
        update.setPlant("PLANT_2");
        assertCode(1_055_100_016, () -> service.updateEmployee(update));
    }

    @Test
    void siteUpdateDerivesPlantFromStoredArea() {
        var employee = insertSummaryEmployee(12L, "Goumeri", "PLANT_2", "Chinese", "ON_DUTY_DAY");
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setSiteManagerUserId(7L));
        var form = new PersonnelEmployeeSiteUpdateReqVO();
        form.setId(employee.getId());
        service.siteUpdateEmployee(form);
        assertEquals("PLANT_1", service.getEmployee(employee.getId()).getPlant());
    }

    @Test
    void summaryUsesMappedPlantBeforeStoredPlant() {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        insertSummaryEmployee(12L, "Goumeri", "PLANT_2", "Chinese", "ON_DUTY_DAY");
        assertEquals("PLANT_1", service.getDeptSummary(12L).getRecords().getFirst().getPlant());
    }

    @ParameterizedTest
    @ValueSource(strings = {"175", "XL", "175 / XL (custom)"})
    void uniformSizeRemainsFreeTextOnCreateAndUpdate(String size) {
        PersonnelEmployeeCreateReqVO req = createRequest(12L);
        req.setUniformSize(size);
        PersonnelEmployeeDO saved = service.getEmployee(service.createEmployee(req));
        assertEquals(size, saved.getUniformSize());

        PersonnelEmployeeUpdateReqVO update = updateRequest(saved);
        update.setUniformSize(size + " adjusted");
        service.updateEmployee(update);
        assertEquals(size + " adjusted", service.getEmployee(saved.getId()).getUniformSize());
    }

    @Test
    void snowflakeNormalizationAndPlantDerivation() {
        PersonnelEmployeeCreateReqVO req = createRequest(12L);
        req.setEmployeeNo(" em-p 1 ");
        req.setNationality("CN");
        req.setPassportNo(" pa-ss 1 ");
        Long id = service.createEmployee(req);
        PersonnelEmployeeDO saved = service.getEmployee(id);
        assertTrue(id > 9_007_199_254_740_991L);
        assertEquals("EMP1", saved.getEmployeeNo());
        assertEquals("PASS1", saved.getPassportNo());
        assertEquals("Chinese", saved.getNationality());
        assertEquals("PLANT_1", saved.getPlant());
        assertEquals("ACTIVE", saved.getEmploymentStatus());
        assertEquals(0, saved.getSex());
        PersonnelEmployeeUpdateReqVO update = updateRequest(saved);
        update.setArea("Koulele");
        service.updateEmployee(update);
        assertEquals("PLANT_2", service.getEmployee(id).getPlant());
        update.setArea("UNKNOWN");
        update.setPlant("PLANT_3");
        service.updateEmployee(update);
        assertEquals("PLANT_3", service.getEmployee(id).getPlant());
        update.setArea("UNMAPPED");
        service.updateEmployee(update);
        assertEquals("PLANT_3", service.getEmployee(id).getPlant());
    }

    @ParameterizedTest
    @CsvSource({"employeeNo,64", "passportNo,64", "localIdNo,64", "chinaIdNo,32"})
    void createRejectsNaturalKeysThatExpandPastColumnWidth(String field, int maxLength) {
        PersonnelEmployeeCreateReqVO req = createRequest(12L);
        cn.hutool.core.util.ReflectUtil.setFieldValue(req, field, "ß".repeat(maxLength));

        assertCode(1_055_100_012, () -> service.createEmployee(req));
        assertEquals(0L, service.getEmployeePage(new PersonnelEmployeePageReqVO()).getTotal());
    }

    @ParameterizedTest
    @CsvSource({"employeeNo,64", "passportNo,64", "localIdNo,64", "chinaIdNo,32"})
    void createAcceptsNaturalKeysThatExpandToColumnWidth(String field, int maxLength) {
        PersonnelEmployeeCreateReqVO req = createRequest(12L);
        cn.hutool.core.util.ReflectUtil.setFieldValue(req, field, "ß".repeat(maxLength / 2));

        Long id = service.createEmployee(req);

        assertEquals("S".repeat(maxLength),
                cn.hutool.core.util.ReflectUtil.getFieldValue(service.getEmployee(id), field));
    }

    @ParameterizedTest
    @ValueSource(strings = {"employeeNo", "passportNo"})
    void hrUpdateRejectsNaturalKeysThatExpandPastColumnWidth(String field) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeUpdateReqVO req = updateRequest(employee);
        cn.hutool.core.util.ReflectUtil.setFieldValue(req, field, "ß".repeat(64));

        assertCode(1_055_100_012, () -> service.updateEmployee(req));
        assertNull(cn.hutool.core.util.ReflectUtil.getFieldValue(service.getEmployee(employee.getId()), field));
    }

    @ParameterizedTest
    @CsvSource({"chinaIdNo,32", "localIdNo,64"})
    void identityCorrectionRejectsNaturalKeysThatExpandPastColumnWidth(String field, int maxLength) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeIdentityCorrectReqVO req = new PersonnelEmployeeIdentityCorrectReqVO();
        req.setId(employee.getId());
        req.setCorrectionReason("Correct source document");
        cn.hutool.core.util.ReflectUtil.setFieldValue(req, field, "ß".repeat(maxLength));

        assertCode(1_055_100_012, () -> service.correctIdentity(req));
        assertNull(cn.hutool.core.util.ReflectUtil.getFieldValue(service.getEmployee(employee.getId()), field));
    }

    @Test
    void uniquenessChecksSeeOtherDepartmentsButKeepTenantAndSoftDeleteIsolation() {
        PersonnelEmployeeDO first = insertEmployee(99L);
        first.setPassportNo("P123");
        employeeMapper.updateById(first);
        scope(Set.of(12L), false);
        PersonnelEmployeeCreateReqVO req = createRequest(12L);
        req.setPassportNo("p-1 23");
        assertCode(EMPLOYEE_PASSPORT_NO_DUPLICATE.getCode(), () -> service.createEmployee(req));
        TenantContextHolder.setTenantId(2L);
        assertNotNull(service.createEmployee(req));
        TenantContextHolder.setTenantId(1L);
        DataPermissionUtils.executeIgnore(() -> employeeMapper.deleteById(first.getId()));
        assertNotNull(service.createEmployee(req));
    }

    @Test
    void createAndHrEditRequireAuthorizedOldAndNewDepartments() {
        scope(Set.of(12L), false);
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.createEmployee(createRequest(99L)));
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeUpdateReqVO req = updateRequest(employee);
        req.setDeptId(99L);
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.updateEmployee(req));
        employee.setDeptId(99L);
        employee.setSiteManagerUserId(7L);
        DataPermissionUtils.executeIgnore(() -> employeeMapper.updateById(employee));
        req.setDeptId(12L);
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.updateEmployee(req));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void hrUpdateRejectsMissingNationalityAtValidationBoundary(String nationality) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeUpdateReqVO req = updateRequest(employee);
        req.setNationality(nationality);

        ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> service.updateEmployee(req));

        assertTrue(error.getConstraintViolations().stream().anyMatch(v -> v.getPropertyPath().toString().endsWith("nationality")));
        assertEquals("Chinese", service.getEmployee(employee.getId()).getNationality());
    }

    @Test
    void hrUpdateRejectsInvalidEmailAtValidationBoundary() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeUpdateReqVO req = updateRequest(employee);
        req.setEmail("invalid-email");

        ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> service.updateEmployee(req));

        assertTrue(error.getConstraintViolations().stream().anyMatch(v -> v.getPropertyPath().toString().endsWith("email")));
        assertNull(service.getEmployee(employee.getId()).getEmail());
    }

    @Test
    void fieldContractsPhysicallyExcludeOtherTiersAndLifecycle() throws Exception {
        Set<String> hrFields = java.util.Arrays.stream(PersonnelEmployeeUpdateReqVO.class.getDeclaredFields())
                .map(java.lang.reflect.Field::getName).collect(java.util.stream.Collectors.toSet());
        for (String field : List.of("chineseName", "englishName", "chinaIdNo", "localIdNo", "sex", "birthDate",
                "bloodType", "employmentStatus", "userId")) {
            assertFalse(hrFields.contains(field), field);
        }
        assertEquals(Set.of("id", "dutyStatus", "workLocation", "livingCamp", "shiftArrivalDate", "vacationDate",
                        "phoneNo", "remarks"), java.util.Arrays.stream(PersonnelEmployeeSiteUpdateReqVO.class.getDeclaredFields())
                .map(java.lang.reflect.Field::getName).collect(java.util.stream.Collectors.toSet()));
        assertThrows(NoSuchFieldException.class, () -> PersonnelEmployeeCreateReqVO.class.getDeclaredField("userId"));
    }

    @Test
    void siteManagerOnlyEditsOwnedEmployeesAndCannotUseHrOrLifecycleRoutes() {
        PersonnelEmployeeDO owned = insertEmployee(99L);
        owned.setSiteManagerUserId(7L);
        employeeMapper.updateById(owned);
        scope(Set.of(99L), true);
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:hr-edit")).thenReturn(false);
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:demobilize")).thenReturn(false);
        PersonnelEmployeeSiteUpdateReqVO site = new PersonnelEmployeeSiteUpdateReqVO();
        site.setId(owned.getId());
        site.setWorkLocation("Line 1");
        service.siteUpdateEmployee(site);
        assertEquals("Line 1", service.getEmployee(owned.getId()).getWorkLocation());
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.updateEmployee(updateRequest(owned)));
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.demobilizeEmployee(owned.getId()));
        PersonnelEmployeeDO other = insertEmployee(99L);
        site.setId(other.getId());
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.siteUpdateEmployee(site));
        scope(Set.of(), false);
        site.setId(owned.getId());
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.siteUpdateEmployee(site));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void siteFullFormClearsAllSevenFieldsAndVacationProfileCamp(String blank) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setSiteManagerUserId(7L)
                .setDutyStatus("ON_DUTY_DAY").setWorkLocation("Line 1").setPhoneNo("12345").setRemarks("note")
                .setShiftArrivalDate(LocalDate.of(2026, 1, 1)).setVacationDate(LocalDate.of(2026, 2, 1)));
        PersonnelEmployeeCnProfileDO profile = insertProfile(employee.getId());
        profile.setIsInProjectCountry(false);
        profileMapper.updateById(profile);
        PersonnelEmployeeSiteUpdateReqVO req = new PersonnelEmployeeSiteUpdateReqVO();
        req.setId(employee.getId());
        req.setDutyStatus(blank);
        req.setWorkLocation(blank);
        req.setLivingCamp(blank);
        req.setPhoneNo(blank);
        req.setRemarks(blank);

        service.siteUpdateEmployee(req);

        PersonnelEmployeeDO saved = service.getEmployee(employee.getId());
        assertEquals(blank == null ? "ON_DUTY_DAY" : "ON_HOLD", saved.getDutyStatus());
        for (String field : List.of("workLocation", "livingCamp", "phoneNo", "remarks",
                "shiftArrivalDate", "vacationDate")) {
            assertNull(cn.hutool.core.util.ReflectUtil.getFieldValue(saved, field), field);
        }
        assertNull(profileMapper.selectById(profile.getId()).getReportedCampName());
        assertEquals(12L, saved.getDeptId());
        assertEquals("Test Employee", saved.getEnglishName());
        assertEquals(7L, saved.getSiteManagerUserId());
    }

    @Test
    void siteFullFormTrimsTextAndSynchronizesCamp() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setSiteManagerUserId(7L));
        PersonnelEmployeeCnProfileDO profile = insertProfile(employee.getId());
        PersonnelEmployeeSiteUpdateReqVO req = new PersonnelEmployeeSiteUpdateReqVO();
        req.setId(employee.getId());
        req.setDutyStatus(" ON_DUTY_DAY ");
        req.setWorkLocation(" Line 1 ");
        req.setLivingCamp(" Camp B ");
        req.setPhoneNo(" 12345 ");
        req.setRemarks(" note ");

        service.siteUpdateEmployee(req);

        PersonnelEmployeeDO saved = service.getEmployee(employee.getId());
        assertEquals("ON_DUTY_DAY", saved.getDutyStatus());
        assertEquals("Line 1", saved.getWorkLocation());
        assertEquals("Camp B", saved.getLivingCamp());
        assertEquals("12345", saved.getPhoneNo());
        assertEquals("note", saved.getRemarks());
        assertEquals("Camp B", profileMapper.selectById(profile.getId()).getReportedCampName());
        req.setLivingCamp(null);
        assertCode(CN_PROFILE_REPORTED_CAMP_REQUIRED.getCode(), () -> service.siteUpdateEmployee(req));
        assertEquals("Camp B", service.getEmployee(employee.getId()).getLivingCamp());
    }

    @Test
    void assigningAndClearingManagerRequiresExtraPermission() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeUpdateReqVO update = updateRequest(employee);
        update.setSiteManagerUserId(8L);
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:assign-manager")).thenReturn(false);
        assertCode(EMPLOYEE_ASSIGN_MANAGER_DENIED.getCode(), () -> service.updateEmployee(update));
        PersonnelEmployeeCreateReqVO req = createRequest(12L);
        req.setSiteManagerUserId(8L);
        assertCode(EMPLOYEE_ASSIGN_MANAGER_DENIED.getCode(), () -> service.createEmployee(req));
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:assign-manager")).thenReturn(true);
        service.updateEmployee(update);
        assertEquals(8L, service.getEmployee(employee.getId()).getSiteManagerUserId());
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:assign-manager")).thenReturn(false);
        update.setSiteManagerUserId(null);
        assertCode(EMPLOYEE_ASSIGN_MANAGER_DENIED.getCode(), () -> service.updateEmployee(update));
    }

    @Test
    void hrAndSiteCampChangesSyncInCountryProfileAndLeaveVacationProfileAlone() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employee.setSiteManagerUserId(7L);
        employeeMapper.updateById(employee);
        PersonnelEmployeeCnProfileDO profile = insertProfile(employee.getId());
        PersonnelEmployeeUpdateReqVO update = updateRequest(employee);
        update.setLivingCamp("Camp B");
        service.updateEmployee(update);
        assertEquals("Camp B", profileMapper.selectById(profile.getId()).getReportedCampName());
        PersonnelEmployeeSiteUpdateReqVO site = new PersonnelEmployeeSiteUpdateReqVO();
        site.setId(employee.getId());
        site.setLivingCamp("Camp C");
        service.siteUpdateEmployee(site);
        assertEquals("Camp C", profileMapper.selectById(profile.getId()).getReportedCampName());
        profile.setIsInProjectCountry(false);
        profileMapper.updateById(profile);
        site.setLivingCamp("Camp D");
        service.siteUpdateEmployee(site);
        assertEquals("Camp A", profileMapper.selectById(profile.getId()).getReportedCampName());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void hrClearingCampRollsBackWhenProfileIsInCountry(String camp) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeCnProfileDO profile = insertProfile(employee.getId());
        PersonnelEmployeeUpdateReqVO update = updateRequest(employee);
        update.setLivingCamp(camp);
        update.setRemarks("must roll back");

        assertCode(CN_PROFILE_REPORTED_CAMP_REQUIRED.getCode(), () -> service.updateEmployee(update));
        assertEquals("Camp A", service.getEmployee(employee.getId()).getLivingCamp());
        assertNull(service.getEmployee(employee.getId()).getRemarks());
        assertEquals("Camp A", profileMapper.selectById(profile.getId()).getReportedCampName());
    }

    @Test
    void campSyncFollowsTheNationalityAfterTheUpdate() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeCnProfileDO profile = insertProfile(employee.getId());
        PersonnelEmployeeUpdateReqVO update = updateRequest(employee);
        update.setNationality("Nigerien");
        update.setLivingCamp(null);

        service.updateEmployee(update);

        assertNull(service.getEmployee(employee.getId()).getLivingCamp());
        assertEquals("Camp A", profileMapper.selectById(profile.getId()).getReportedCampName());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void hrClearingCampClearsVacationProfileReportedCamp(String camp) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeCnProfileDO profile = insertProfile(employee.getId());
        profile.setIsInProjectCountry(false);
        profileMapper.updateById(profile);
        PersonnelEmployeeUpdateReqVO update = updateRequest(employee);
        update.setLivingCamp(camp);

        service.updateEmployee(update);

        assertNull(profileMapper.selectById(profile.getId()).getReportedCampName());
    }

    @Test
    void campThatWasAlreadyEmptyDoesNotBlockUpdatesForInCountryProfile() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employee.setSiteManagerUserId(7L);
        employeeMapper.updateById(employee);
        employeeMapper.update(new PersonnelEmployeeDO(), new LambdaUpdateWrapper<PersonnelEmployeeDO>()
                .eq(PersonnelEmployeeDO::getId, employee.getId()).set(PersonnelEmployeeDO::getLivingCamp, null));
        PersonnelEmployeeCnProfileDO profile = insertProfile(employee.getId());
        PersonnelEmployeeUpdateReqVO update = updateRequest(employeeMapper.selectById(employee.getId()));
        update.setRemarks("hr edit");

        service.updateEmployee(update);
        PersonnelEmployeeSiteUpdateReqVO site = new PersonnelEmployeeSiteUpdateReqVO();
        site.setId(employee.getId());
        site.setRemarks("site edit");
        service.siteUpdateEmployee(site);

        assertEquals("site edit", service.getEmployee(employee.getId()).getRemarks());
        assertEquals("Camp A", profileMapper.selectById(profile.getId()).getReportedCampName());
    }

    @Test
    void blankCampRollsBackParentUpdateWhenProfileIsInCountry() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employee.setSiteManagerUserId(7L);
        employeeMapper.updateById(employee);
        insertProfile(employee.getId());
        PersonnelEmployeeSiteUpdateReqVO site = new PersonnelEmployeeSiteUpdateReqVO();
        site.setId(employee.getId());
        site.setLivingCamp(" ");
        assertCode(CN_PROFILE_REPORTED_CAMP_REQUIRED.getCode(), () -> service.siteUpdateEmployee(site));
        assertEquals("Camp A", service.getEmployee(employee.getId()).getLivingCamp());
    }

    @ParameterizedTest
    @CsvSource({"110105************,AB123456", "110105199001011234,AB****56"})
    void identityCorrectionRejectsMaskedNumbersWithoutChangingEmployee(String chinaIdNo, String localIdNo) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employee.setChinaIdNo("110105198001011234");
        employee.setLocalIdNo("CD123456");
        employeeMapper.updateById(employee);
        PersonnelEmployeeIdentityCorrectReqVO req = new PersonnelEmployeeIdentityCorrectReqVO();
        req.setId(employee.getId());
        req.setChinaIdNo(chinaIdNo);
        req.setLocalIdNo(localIdNo);
        req.setBloodType("O");
        req.setCorrectionReason("Correct source document");

        assertCode(1_055_100_014, () -> service.correctIdentity(req));

        PersonnelEmployeeDO saved = service.getEmployee(employee.getId());
        assertEquals("110105198001011234", saved.getChinaIdNo());
        assertEquals("CD123456", saved.getLocalIdNo());
        assertEquals(employee.getBloodType(), saved.getBloodType());
    }

    @Test
    void identityCorrectionAcceptsRealNumbersAndPreservesOmittedNumbers() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeIdentityCorrectReqVO req = new PersonnelEmployeeIdentityCorrectReqVO();
        req.setId(employee.getId());
        req.setChinaIdNo("110105199001011234");
        req.setLocalIdNo(" ab-12 3456 ");
        req.setCorrectionReason("Correct source document");

        service.correctIdentity(req);

        PersonnelEmployeeDO saved = service.getEmployee(employee.getId());
        assertEquals("110105199001011234", saved.getChinaIdNo());
        assertEquals("AB123456", saved.getLocalIdNo());
        req.setChinaIdNo(null);
        req.setLocalIdNo(null);
        req.setBloodType("O");

        service.correctIdentity(req);

        saved = service.getEmployee(employee.getId());
        assertEquals("110105199001011234", saved.getChinaIdNo());
        assertEquals("AB123456", saved.getLocalIdNo());
        assertEquals("O", saved.getBloodType());
    }

    @Test
    void identityCorrectionRequiresReasonAndPermissionAndSynchronizesOnlySex() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employee.setUserId(101L);
        employeeMapper.updateById(employee);
        PersonnelEmployeeIdentityCorrectReqVO req = new PersonnelEmployeeIdentityCorrectReqVO();
        req.setId(employee.getId());
        req.setSex(2);
        req.setBloodType("O");
        assertThrows(ConstraintViolationException.class, () -> service.correctIdentity(req));
        req.setCorrectionReason("Source document corrected");
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:correct-identity")).thenReturn(false);
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.correctIdentity(req));
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:correct-identity")).thenReturn(true);
        service.correctIdentity(req);
        assertEquals(2, service.getEmployee(employee.getId()).getSex());
        assertEquals("O", service.getEmployee(employee.getId()).getBloodType());
        verify(adminUserApi).syncUserDeptAndSex(argThat(dto -> dto.getUserId().equals(101L)
                && dto.getSex().equals(2) && dto.getDeptId() == null));
        PersonnelEmployeeUpdateReqVO update = updateRequest(service.getEmployee(employee.getId()));
        update.setDeptId(13L);
        service.updateEmployee(update);
        verify(adminUserApi).syncUserDeptAndSex(argThat(dto -> dto.getUserId().equals(101L)
                && Long.valueOf(13L).equals(dto.getDeptId()) && dto.getSex() == null));
    }

    @Test
    void demobilizeAndDeleteDisableAccountAndCascadeAndReactivateDoesNotEnableAccount() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employee.setUserId(101L);
        employeeMapper.updateById(employee);
        PersonnelEmployeeCnProfileDO profile = insertProfile(employee.getId());
        PersonnelEmployeeVisaPermitDO permit = insertPermit(employee.getId());
        service.demobilizeEmployee(employee.getId());
        service.demobilizeEmployee(employee.getId());
        assertEquals("DEMOBILIZED", service.getEmployee(employee.getId()).getEmploymentStatus());
        assertNotNull(profileMapper.selectById(profile.getId()));
        service.reactivateEmployee(employee.getId());
        assertEquals("ACTIVE", service.getEmployee(employee.getId()).getEmploymentStatus());
        verify(adminUserApi, times(2)).disableUserAndRevokeTokens(101L);
        service.deleteEmployee(employee.getId());
        assertNull(employeeMapper.selectById(employee.getId()));
        assertNull(profileMapper.selectById(profile.getId()));
        assertNull(permitMapper.selectById(permit.getId()));
        assertNull(jdbcTemplate.queryForObject("SELECT user_id FROM personnel_employee WHERE id = ?", Long.class, employee.getId()));
        assertTrue(jdbcTemplate.queryForObject("SELECT deleted FROM personnel_employee WHERE id = ?", Boolean.class, employee.getId()));
        verify(adminUserApi, times(3)).disableUserAndRevokeTokens(101L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"provision", "bind", "unbind", "delete"})
    void accountChangesAdvanceEmployeeAuditFields(String action) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        java.time.LocalDateTime before = java.time.LocalDateTime.of(2020, 1, 1, 0, 0);
        jdbcTemplate.update("UPDATE personnel_employee SET user_id = ?, update_time = ?, updater = 'old' WHERE id = ?",
                action.equals("unbind") || action.equals("delete") ? 101L : null, before, employee.getId());
        when(adminUserApi.createUserForEmployee(any())).thenReturn(101L);
        when(roleApi.getRole(21L)).thenReturn(new RoleRespDTO().setId(21L).setCode("hr").setStatus(0));
        when(adminUserApi.getUser(101L)).thenReturn(new AdminUserRespDTO().setId(101L).setDeptId(12L).setStatus(0));

        switch (action) {
            case "provision" -> service.provisionSystemAccount(provisionRequest(employee.getId()));
            case "bind" -> {
                PersonnelBindAccountReqVO req = new PersonnelBindAccountReqVO();
                req.setEmployeeId(employee.getId());
                req.setUserId(101L);
                service.bindSystemAccount(req);
            }
            case "unbind" -> {
                PersonnelUnbindAccountReqVO req = new PersonnelUnbindAccountReqVO();
                req.setEmployeeId(employee.getId());
                service.unbindSystemAccount(req);
            }
            case "delete" -> service.deleteEmployee(employee.getId());
        }

        assertTrue(jdbcTemplate.queryForObject("SELECT update_time FROM personnel_employee WHERE id = ?",
                java.time.LocalDateTime.class, employee.getId()).isAfter(before));
        assertEquals("7", jdbcTemplate.queryForObject("SELECT updater FROM personnel_employee WHERE id = ?",
                String.class, employee.getId()));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void campSynchronizationAdvancesProfileAuditFields(boolean inCountry) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelEmployeeCnProfileDO profile = insertProfile(employee.getId());
        java.time.LocalDateTime before = java.time.LocalDateTime.of(2020, 1, 1, 0, 0);
        jdbcTemplate.update("UPDATE personnel_employee_cn_profile SET is_in_project_country = ?, update_time = ?, updater = 'old' WHERE id = ?",
                inCountry, before, profile.getId());
        PersonnelEmployeeUpdateReqVO req = updateRequest(employee);
        req.setLivingCamp(inCountry ? "Camp B" : null);

        service.updateEmployee(req);

        PersonnelEmployeeCnProfileDO saved = profileMapper.selectById(profile.getId());
        assertTrue(saved.getUpdateTime().isAfter(before));
        assertEquals("7", saved.getUpdater());
    }

    @Test
    void adminDisableFailureLeavesEmployeeAndChildrenUntouched() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employee.setUserId(101L);
        employeeMapper.updateById(employee);
        PersonnelEmployeeCnProfileDO profile = insertProfile(employee.getId());
        doThrow(new ServiceException(123, "admin cannot be disabled")).when(adminUserApi).disableUserAndRevokeTokens(101L);
        assertThrows(ServiceException.class, () -> service.demobilizeEmployee(employee.getId()));
        assertThrows(ServiceException.class, () -> service.deleteEmployee(employee.getId()));
        assertEquals("ACTIVE", service.getEmployee(employee.getId()).getEmploymentStatus());
        assertEquals(101L, service.getEmployee(employee.getId()).getUserId());
        assertNotNull(profileMapper.selectById(profile.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"employeeNo", "chineseName", "englishName"})
    void areaAndKeywordKeepSubtreeAndDataPermissionFilters(String field) {
        PersonnelEmployeeDO root = insertEmployee(12L);
        PersonnelEmployeeDO child = insertEmployee(13L);
        PersonnelEmployeeDO outside = insertEmployee(99L);
        for (PersonnelEmployeeDO employee : List.of(root, child, outside)) {
            employee.setArea("Goumeri");
            cn.hutool.core.util.ReflectUtil.setFieldValue(employee, field, "MATCH-" + employee.getId());
            employeeMapper.updateById(employee);
        }
        when(deptApi.getChildDeptList(12L)).thenReturn(List.of(new DeptRespDTO().setId(13L)));
        PersonnelEmployeePageReqVO req = new PersonnelEmployeePageReqVO();
        req.setDeptId(12L);
        req.setArea("Goumeri");
        req.setKeyword("MATCH");
        scope(Set.of(12L), false);

        var page = service.getEmployeePage(req);

        assertEquals(1L, page.getTotal());
        assertEquals(List.of(root.getId()), page.getList().stream().map(PersonnelEmployeeDO::getId).toList());
        scope(Set.of(), false);
        assertEquals(0L, service.getEmployeePage(req).getTotal());
    }

    @Test
    void areaAndKeywordHonorDepartmentScope() {
        PersonnelEmployeeDO self = insertEmployee(12L);
        PersonnelEmployeeDO managed = insertEmployee(13L);
        PersonnelEmployeeDO hidden = insertEmployee(99L);
        self.setUserId(7L);
        managed.setSiteManagerUserId(7L);
        for (PersonnelEmployeeDO employee : List.of(self, managed, hidden)) {
            employee.setArea("Sokor");
            employee.setEnglishName("MATCH Person");
            employeeMapper.updateById(employee);
        }
        PersonnelEmployeePageReqVO req = new PersonnelEmployeePageReqVO();
        req.setArea("Sokor");
        req.setKeyword("MATCH");
        scope(Set.of(12L, 13L), false);

        var page = service.getEmployeePage(req);

        assertEquals(2L, page.getTotal());
        assertEquals(Set.of(self.getId(), managed.getId()), page.getList().stream()
                .map(PersonnelEmployeeDO::getId).collect(java.util.stream.Collectors.toSet()));
        scope(Set.of(), false);
        assertEquals(0L, service.getEmployeePage(req).getTotal());
        scope(Set.of(13L), false);
        assertEquals(List.of(managed.getId()), service.getEmployeePage(req).getList().stream()
                .map(PersonnelEmployeeDO::getId).toList());
    }

    @Test
    void subtreeFilteringAndPathsUseCurrentDepartmentTreeAndReadScopeStillApplies() {
        PersonnelEmployeeDO root = insertEmployee(12L);
        insertEmployee(13L);
        insertEmployee(99L);
        when(deptApi.getChildDeptList(12L)).thenReturn(List.of(new DeptRespDTO().setId(13L)));
        PersonnelEmployeePageReqVO req = new PersonnelEmployeePageReqVO();
        req.setDeptId(12L);
        assertEquals(2L, service.getEmployeePage(req).getTotal());
        scope(Set.of(12L), false);
        assertEquals(List.of(root.getId()), service.getEmployeePage(req).getList().stream().map(PersonnelEmployeeDO::getId).toList());
        when(deptApi.getParentDeptList(12L)).thenReturn(List.of(
                new DeptRespDTO().setId(11L).setParentId(10L).setName("Production"),
                new DeptRespDTO().setId(10L).setParentId(0L).setName("Company")));
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setParentId(11L).setName("Team"));
        assertEquals("Production / Team", service.getDeptPath(12L));
        when(deptApi.getParentDeptList(11L)).thenReturn(List.of(
                new DeptRespDTO().setId(10L).setParentId(0L).setName("Company")));
        when(deptApi.getDept(11L)).thenReturn(new DeptRespDTO().setId(11L).setParentId(10L).setName("Production"));
        assertEquals("Production", service.getDeptPath(11L));
        when(deptApi.getParentDeptList(10L)).thenReturn(List.of());
        when(deptApi.getDept(10L)).thenReturn(new DeptRespDTO().setId(10L).setParentId(0L).setName("Company"));
        assertEquals("Company", service.getDeptPath(10L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "disabled", "super-admin", "other-tenant"})
    void provisionRejectsInvalidRolesBeforeCreatingAnything(String kind) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        if (kind.equals("disabled")) {
            when(roleApi.getRole(21L)).thenReturn(new RoleRespDTO().setId(21L).setCode("hr").setStatus(1));
        } else if (kind.equals("super-admin")) {
            when(roleApi.getRole(21L)).thenReturn(new RoleRespDTO().setId(21L).setCode("super_admin").setStatus(0));
        }
        // RoleApi.getRole is tenant-filtered: a foreign tenant's role is returned as absent.
        PersonnelProvisionAccountReqVO req = provisionRequest(employee.getId());
        assertCode(EMPLOYEE_ACCOUNT_ROLE_INVALID.getCode(), () -> service.provisionSystemAccount(req));
        verify(adminUserApi, never()).createUserForEmployee(any());
        assertNull(service.getEmployee(employee.getId()).getUserId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"super_admin", "tenant_admin", "crm_admin"})
    void departmentScopedProvisionRejectsBuiltInAdminRoles(String roleCode) {
        scope(Set.of(12L), false);
        PersonnelEmployeeDO employee = insertEmployee(12L);
        when(roleApi.getRole(21L)).thenReturn(new RoleRespDTO().setId(21L).setCode(roleCode).setStatus(0));
        when(adminUserApi.createUserForEmployee(any())).thenReturn(101L);

        assertCode(EMPLOYEE_ACCOUNT_ROLE_INVALID.getCode(),
                () -> service.provisionSystemAccount(provisionRequest(employee.getId())));
        verify(adminUserApi, never()).createUserForEmployee(any());
        assertNull(service.getEmployee(employee.getId()).getUserId());
    }

    @Test
    void provisionUsesEmployeeDefaultsAndRejectsAlreadyBoundAccount() {
        scope(Set.of(12L), false);
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employee.setChineseName("A".repeat(40));
        employee.setEmail("test@example.com");
        employee.setPostId(5L);
        employeeMapper.updateById(employee);
        insertProfile(employee.getId());
        when(roleApi.getRole(21L)).thenReturn(new RoleRespDTO().setId(21L).setCode("personnel_hr").setStatus(0));
        when(adminUserApi.createUserForEmployee(any())).thenReturn(101L);
        PersonnelProvisionAccountReqVO req = provisionRequest(employee.getId());
        assertEquals(101L, service.provisionSystemAccount(req));
        assertEquals(101L, service.getEmployee(employee.getId()).getUserId());
        verify(adminUserApi).createUserForEmployee(argThat(dto -> dto.getNickname().length() == 30
                && dto.getDeptId().equals(12L) && dto.getCnMobile().equals("13800000000")
                && dto.getPostIds().equals(Set.of(5L)) && dto.getRoleIds().equals(Set.of(21L))));
        assertCode(EMPLOYEE_ACCOUNT_ALREADY_BOUND.getCode(), () -> service.provisionSystemAccount(req));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {99L})
    void departmentScopedBindRejectsAccountsOutsideScopeWithoutMovingOrDisablingThem(Long userDeptId) {
        scope(Set.of(12L), true);
        PersonnelEmployeeDO employee = insertEmployee(12L);
        when(adminUserApi.getUser(500L)).thenReturn(new AdminUserRespDTO()
                .setId(500L).setDeptId(userDeptId).setStatus(0));
        PersonnelBindAccountReqVO req = new PersonnelBindAccountReqVO();
        req.setEmployeeId(employee.getId());
        req.setUserId(500L);

        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.bindSystemAccount(req));
        assertNull(service.getEmployee(employee.getId()).getUserId());
        verify(adminUserApi, never()).syncUserDeptAndSex(any());
        service.demobilizeEmployee(employee.getId());
        verify(adminUserApi, never()).disableUserAndRevokeTokens(anyLong());
    }

    @Test
    void departmentScopedBindAllowsAccountsInAnotherAuthorizedDepartment() {
        scope(Set.of(12L, 13L), false);
        PersonnelEmployeeDO employee = insertEmployee(12L);
        when(adminUserApi.getUser(500L)).thenReturn(new AdminUserRespDTO()
                .setId(500L).setDeptId(13L).setStatus(0));
        PersonnelBindAccountReqVO req = new PersonnelBindAccountReqVO();
        req.setEmployeeId(employee.getId());
        req.setUserId(500L);

        service.bindSystemAccount(req);

        assertEquals(500L, service.getEmployee(employee.getId()).getUserId());
        verify(adminUserApi).syncUserDeptAndSex(argThat(dto -> dto.getUserId().equals(500L)
                && dto.getDeptId().equals(12L)));
    }

    @Test
    void bindValidatesStatusAndGlobalBindingAndSynchronizesAndUnbindDefaultsToDisable() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        PersonnelBindAccountReqVO req = new PersonnelBindAccountReqVO();
        req.setEmployeeId(employee.getId());
        req.setUserId(101L);
        when(adminUserApi.getUser(101L)).thenReturn(new AdminUserRespDTO().setId(101L).setStatus(1));
        assertCode(EMPLOYEE_USER_DISABLED.getCode(), () -> service.bindSystemAccount(req));
        when(adminUserApi.getUser(101L)).thenReturn(new AdminUserRespDTO().setId(101L).setDeptId(99L).setStatus(0));
        service.bindSystemAccount(req);
        verify(adminUserApi).syncUserDeptAndSex(argThat(dto -> dto.getUserId().equals(101L)
                && dto.getDeptId().equals(12L) && dto.getSex().equals(0)));
        PersonnelEmployeeDO other = insertEmployee(99L);
        scope(Set.of(99L), false);
        req.setEmployeeId(other.getId());
        assertCode(EMPLOYEE_USER_ALREADY_BOUND.getCode(), () -> service.bindSystemAccount(req));
        scope(Set.of(12L), false);
        PersonnelUnbindAccountReqVO unbind = new PersonnelUnbindAccountReqVO();
        unbind.setEmployeeId(employee.getId());
        service.unbindSystemAccount(unbind);
        service.unbindSystemAccount(unbind);
        verify(adminUserApi).disableUserAndRevokeTokens(101L);
        assertNull(service.getEmployee(employee.getId()).getUserId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"employeeNo", "chinaIdNo", "localIdNo", "passportNo"})
    void rejectsEachNormalizedNaturalKeyCollision(String field) {
        PersonnelEmployeeCreateReqVO req = createRequest(12L);
        cn.hutool.core.util.ReflectUtil.setFieldValue(req, field, "AB123");
        service.createEmployee(req);
        cn.hutool.core.util.ReflectUtil.setFieldValue(req, field, " a-b 123 ");
        int code = switch (field) {
            case "employeeNo" -> EMPLOYEE_NO_DUPLICATE.getCode();
            case "chinaIdNo" -> EMPLOYEE_CHINA_ID_NO_DUPLICATE.getCode();
            case "localIdNo" -> EMPLOYEE_LOCAL_ID_NO_DUPLICATE.getCode();
            default -> EMPLOYEE_PASSPORT_NO_DUPLICATE.getCode();
        };
        assertCode(code, () -> service.createEmployee(req));
    }

    @Test
    void unbindCanPreserveAnAccountForMistakenBindingCorrection() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employee.setUserId(101L);
        employeeMapper.updateById(employee);
        PersonnelUnbindAccountReqVO req = new PersonnelUnbindAccountReqVO();
        req.setEmployeeId(employee.getId());
        req.setDisableAccount(false);
        service.unbindSystemAccount(req);
        assertNull(service.getEmployee(employee.getId()).getUserId());
        verify(adminUserApi, never()).disableUserAndRevokeTokens(anyLong());
    }

    @Test
    void missingLoginAndMissingScopeDenyWrites() {
        SecurityContextHolder.clearContext();
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.createEmployee(createRequest(12L)));
        scope(Set.of(), false);
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(null);
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.createEmployee(createRequest(12L)));
    }

    @Test
    void tenantIsolationAlsoAppliesToGuardTargetLoading() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        TenantContextHolder.setTenantId(2L);
        assertCode(EMPLOYEE_NOT_EXISTS.getCode(), () -> service.demobilizeEmployee(employee.getId()));
        assertCode(EMPLOYEE_NOT_EXISTS.getCode(), () -> service.getEmployee(employee.getId()));
    }

    @Test
    void projectJacksonSerializesSnowflakeAsStringAndMasksOnlyOrdinaryResponses() {
        ObjectMapper mapper = JsonMapper.builder().addModule(new YudaoJacksonAutoConfiguration().timestampSupportModuleBean()).build();
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employee.setChinaIdNo("11010519491231002X");
        employee.setPassportNo("AB123456");
        employee.setLocalIdNo("CD123456");
        employee.setPhoneNo("13800000000");
        for (Class<?> type : List.of(PersonnelEmployeePageRespVO.class, PersonnelEmployeeDetailRespVO.class)) {
            var json = mapper.readTree(mapper.writeValueAsString(BeanUtils.toBean(employee, type)));
            assertTrue(json.get("id").isString());
            assertEquals(employee.getId().toString(), json.get("id").asString());
            assertTrue(json.get("deptId").isNumber());
            assertEquals("110105************", json.get("chinaIdNo").asString());
            assertEquals("AB****56", json.get("passportNo").asString());
            assertEquals("CD****56", json.get("localIdNo").asString());
            assertEquals("13800000000", json.get("phoneNo").asString());
        }
        var sensitive = mapper.readTree(mapper.writeValueAsString(BeanUtils.toBean(employee, PersonnelEmployeeSensitiveRespVO.class)));
        assertEquals("11010519491231002X", sensitive.get("chinaIdNo").asString());
        assertEquals("AB123456", sensitive.get("passportNo").asString());
        assertEquals("CD123456", sensitive.get("localIdNo").asString());
        assertEquals("13800000000", sensitive.get("phoneNo").asString());
        assertTrue(sensitive.get("id").isString());
    }

    @Test
    void siteManagerLookupIgnoresSystemUserDataPermission() {
        doAnswer(invocation -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            return null;
        }).when(adminUserApi).validateUser(500L);
        PersonnelEmployeeCreateReqVO req = createRequest(12L);
        req.setSiteManagerUserId(500L);

        service.createEmployee(req);

        verify(adminUserApi).validateUser(500L);
    }

    @Test
    void hrUpdateWithUnchangedSiteManagerSkipsManagerLookup() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setSiteManagerUserId(500L));
        PersonnelEmployeeUpdateReqVO update = updateRequest(employeeMapper.selectById(employee.getId()));

        service.updateEmployee(update);

        verify(adminUserApi, never()).validateUser(500L);
    }

    @Test
    void hrUpdateClearsOptionalFieldsLeftEmpty() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId())
                .setCompany("CNPC").setPhoneNo("13800000000").setRemarks("note"));
        PersonnelEmployeeUpdateReqVO update = updateRequest(employeeMapper.selectById(employee.getId()));
        update.setCompany(null);
        update.setPhoneNo(null);
        update.setRemarks(null);
        update.setLivingCamp(null);

        service.updateEmployee(update);

        PersonnelEmployeeDO saved = employeeMapper.selectById(employee.getId());
        assertNull(saved.getCompany());
        assertNull(saved.getPhoneNo());
        assertNull(saved.getRemarks());
        assertNull(saved.getLivingCamp());
        assertEquals("Test Employee", saved.getEnglishName());
    }

    @Test
    void siteManagerRoundTripsPlaintextPhoneWithoutSensitivePermission() {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setSiteManagerUserId(7L)
                .setPhoneNo("13800000000").setDutyStatus("ON_DUTY_DAY"));
        scope(Set.of(12L), true);
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:query-sensitive")).thenReturn(false);
        var detail = maskedDetail(employee.getId());
        assertEquals("13800000000", detail.get("phoneNo").asString());
        PersonnelEmployeeSiteUpdateReqVO form = formFromDetail(detail, PersonnelEmployeeSiteUpdateReqVO.class);
        form.setDutyStatus("OFF_DUTY");

        service.siteUpdateEmployee(form);

        PersonnelEmployeeDO saved = employeeMapper.selectById(employee.getId());
        assertEquals("13800000000", saved.getPhoneNo());
        assertEquals("ON_HOLD", saved.getDutyStatus());
    }

    @Test
    void hrRoundTripsMatchingPassportMasksWithoutCorruptionOrCollision() {
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:query-sensitive")).thenReturn(false);
        for (String passport : List.of("AB123456", "AB999956")) {
            PersonnelEmployeeDO employee = insertEmployee(12L);
            employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId())
                    .setPassportNo(passport).setPhoneNo("13800000000"));
            var detail = maskedDetail(employee.getId());
            assertEquals("AB****56", detail.get("passportNo").asString());
            assertEquals("13800000000", detail.get("phoneNo").asString());
            PersonnelEmployeeUpdateReqVO form = formFromDetail(detail, PersonnelEmployeeUpdateReqVO.class);
            form.setCompany("SINOPEC");

            service.updateEmployee(form);

            PersonnelEmployeeDO saved = employeeMapper.selectById(employee.getId());
            assertEquals(passport, saved.getPassportNo());
            assertEquals("13800000000", saved.getPhoneNo());
            assertEquals("SINOPEC", saved.getCompany());
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void hrExplicitlyClearsSensitiveFullFormFields(String blank) {
        PersonnelEmployeeDO employee = insertEmployee(12L);
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId())
                .setPassportNo("AB123456").setPhoneNo("13800000000"));
        PersonnelEmployeeUpdateReqVO form = updateRequest(employeeMapper.selectById(employee.getId()));
        form.setPassportNo(blank);
        form.setPhoneNo(blank);

        service.updateEmployee(form);

        PersonnelEmployeeDO saved = employeeMapper.selectById(employee.getId());
        assertNull(saved.getPassportNo());
        assertNull(saved.getPhoneNo());
    }

    private tools.jackson.databind.JsonNode maskedDetail(Long id) {
        ObjectMapper mapper = JsonMapper.builder()
                .addModule(new YudaoJacksonAutoConfiguration().timestampSupportModuleBean()).build();
        return mapper.readTree(mapper.writeValueAsString(
                BeanUtils.toBean(service.getEmployee(id), PersonnelEmployeeDetailRespVO.class)));
    }

    private <T> T formFromDetail(tools.jackson.databind.JsonNode detail, Class<T> type) {
        return JsonMapper.builder().disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build().treeToValue(detail, type);
    }

    @Test
    void departmentSummaryBucketsDirectAndNestedTeamsInOneTree() {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        when(deptApi.getChildDeptList(12L)).thenReturn(List.of(
                new DeptRespDTO().setId(14L).setParentId(13L).setName("Subteam"),
                new DeptRespDTO().setId(13L).setParentId(12L).setName("Team")));
        insertSummaryEmployee(12L, "Goumeri", null, "中方", "在岗");
        insertSummaryEmployee(13L, "Koulele", "PLANT_2", "尼方", "休假");
        insertSummaryEmployee(14L, "Goumeri", "PLANT_1", "Indian", "ON_DUTY_DAY");
        insertSummaryEmployee(14L, "  ", "PLANT_1", "Chinese", "ON_HOLD");
        insertSummaryEmployee(99L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
        PersonnelEmployeeDO inactive = insertSummaryEmployee(13L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(inactive.getId()).setEmploymentStatus("DEMOBILIZED"));

        var summary = service.getDeptSummary(12L);

        assertEquals(4, summary.getRecords().size());
        assertEquals(2, summary.getGrandStats().getDTot());
        assertEquals(1, summary.getGrandStats().getDCn());
        assertEquals(1, summary.getGrandStats().getDIn());
        assertEquals(1, summary.getGrandStats().getVNi());
        assertEquals(3, summary.getGrandStats().getAll());
        assertEquals(67, summary.getGrandStats().getPct());
        assertEquals(1, summary.getGrandStats().getStandby());
        assertTrue(summary.getOffsite().isEmpty());
        assertEquals(List.of("直属人员", "Team"), summary.getTeamCompare().stream().map(v -> v.getTeamName()).toList());
        var team = summary.getTeamCompare().get(1);
        assertEquals(1, team.getPlant1().getDIn());
        assertEquals(1, team.getPlant1().getStandby());
        assertEquals(1, team.getPlant2().getVNi());
        var nested = summary.getRecords().get(2);
        assertEquals("Production / Team / Subteam", nested.getDeptPath());
        assertEquals(13L, nested.getTeamId());
        var fallback = summary.getPlants().getFirst().getAreas().get(1);
        assertEquals("未分配片区", fallback.getArea());
        assertEquals(1, fallback.getTeams().getFirst().getMembers().size());
        verify(deptApi).getChildDeptList(12L);
        verify(deptApi, never()).getDept(13L);
        verify(deptApi, never()).getDept(14L);
    }

    @ParameterizedTest
    @CsvSource({"PLANT_1,一厂", "PLANT_2,二厂", "PLANT_3,三厂", "PLANT_4,PLANT_4", "UNASSIGNED,未分配厂区"})
    void departmentSummaryUsesPlantDictionaryLabels(String plantId, String label) {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        insertSummaryEmployee(12L, null, plantId, "Chinese", "ON_DUTY_DAY");

        var summary = service.getDeptSummary(12L);
        var plant = summary.getPlants().getFirst();

        assertEquals(plantId, plant.getPlantId());
        assertEquals(label, plant.getPlantLabel());
        assertEquals(label, plant.getAreas().getFirst().getPlantLabel());
        assertEquals(1, plant.getStats().getAll());
        assertEquals(plantId, summary.getRecords().getFirst().getPlant());
        var compare = summary.getTeamCompare().getFirst();
        assertEquals(1, compare.getTotal().getAll());
        assertEquals("PLANT_1".equals(plantId) ? 1 : 0, compare.getPlant1().getAll());
        assertEquals("PLANT_2".equals(plantId) ? 1 : 0, compare.getPlant2().getAll());
    }

    @Test
    void departmentSummaryPreservesUnassignedMembersAndTreatsUnknownDutyAsStandby() {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        insertSummaryEmployee(12L, null, null, "Chinese", null);

        var summary = service.getDeptSummary(12L);

        assertEquals("UNASSIGNED", summary.getPlants().getFirst().getPlantId());
        assertEquals("未分配片区", summary.getPlants().getFirst().getAreas().getFirst().getArea());
        assertEquals(1, summary.getGrandStats().getStandby());
        assertEquals(0, summary.getGrandStats().getAll());
        assertEquals(0, summary.getGrandStats().getPct());
    }

    @Test
    void departmentSummaryDeniesSelfAndManagerScopeWithoutDepartmentCoverage() {
        scope(Set.of(99L), true);
        PersonnelEmployeeDO managed = insertEmployee(12L);
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(managed.getId()).setSiteManagerUserId(7L));

        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.getDeptSummary(12L));
        verifyNoInteractions(deptApi);
    }

    @Test
    void departmentSummaryRetainsEmployeeDataScopeAndTenantFiltering() {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        when(deptApi.getChildDeptList(12L)).thenReturn(List.of(
                new DeptRespDTO().setId(13L).setParentId(12L).setName("Team")));
        PersonnelEmployeeDO visible = insertSummaryEmployee(12L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
        insertSummaryEmployee(13L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
        TenantContextHolder.setTenantId(2L);
        insertSummaryEmployee(12L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
        TenantContextHolder.setTenantId(1L);
        scope(Set.of(12L), false);

        assertEquals(List.of(visible.getId()), service.getDeptSummary(12L).getRecords().stream().map(v -> v.getId()).toList());
    }

    @Test
    void departmentSummarySerializesFrontendStatsAndMasksIdentityButKeepsPhone() {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        PersonnelEmployeeDO employee = insertSummaryEmployee(12L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId())
                .setChinaIdNo("110101199001011234").setLocalIdNo("NE12345678")
                .setPassportNo("E12345678").setPhoneNo("+227 90123456"));
        ObjectMapper mapper = JsonMapper.builder().addModule(new YudaoJacksonAutoConfiguration().timestampSupportModuleBean()).build();

        String json = mapper.writeValueAsString(service.getDeptSummary(12L));
        var tree = mapper.readTree(json);

        assertEquals(1, tree.get("grandStats").get("dTot").asInt());
        assertEquals(Set.of("dTot", "dCn", "dNi", "dIn", "vTot", "vCn", "vNi", "vIn", "all", "pct", "standby"),
                tree.get("grandStats").propertyNames());
        assertFalse(json.contains("110101199001011234"));
        assertFalse(json.contains("NE12345678"));
        assertFalse(json.contains("E12345678"));
        assertEquals("+227 90123456", tree.get("records").get(0).get("phoneNo").asText());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rosterExportsUsePageFiltersIgnorePaginationAndKeepPhonePlaintext(boolean sensitive) throws Exception {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        for (int index = 0; index < 2; index++) {
            PersonnelEmployeeDO employee = insertSummaryEmployee(12L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
            employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setEmployeeNo("MATCH" + index)
                    .setChinaIdNo("11010119900101123" + index).setLocalIdNo("LOCAL" + index).setPassportNo("E1234567" + index)
                    .setPhoneNo("+227 90123456").setUniformSize("175 / XL"));
        }
        insertSummaryEmployee(12L, "Koulele", "PLANT_2", "Chinese", "ON_DUTY_DAY");
        insertSummaryEmployee(12L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
        PersonnelEmployeePageReqVO request = new PersonnelEmployeePageReqVO();
        request.setDeptId(12L);
        request.setArea("Goumeri");
        request.setKeyword("MATCH");
        request.setPageNo(99);
        request.setPageSize(1);
        var response = new org.springframework.mock.web.MockHttpServletResponse();

        if (sensitive) service.exportSensitiveEmployees(request, response);
        else service.exportEmployees(request, response);

        try (var workbook = org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
            var sheet = workbook.getSheetAt(0);
            assertEquals(sensitive ? 32 : 29, sheet.getRow(0).getLastCellNum());
            assertEquals(2, sheet.getLastRowNum());
            var headers = new java.util.HashMap<String, Integer>();
            sheet.getRow(0).forEach(cell -> headers.put(cell.getStringCellValue(), cell.getColumnIndex()));
            assertEquals(sensitive, headers.containsKey("中国身份证号"));
            assertEquals(sensitive, headers.containsKey("当地身份证号"));
            assertEquals(sensitive, headers.containsKey("护照号"));
            assertEquals("+227 90123456", sheet.getRow(1).getCell(headers.get("联系电话")).getStringCellValue());
            assertEquals("175 / XL", sheet.getRow(1).getCell(headers.get("工服尺码")).getStringCellValue());
            assertEquals("Production", sheet.getRow(1).getCell(headers.get("所属部门 / 路")).getStringCellValue());
            assertAll(
                    () -> assertEquals("未知", sheet.getRow(1).getCell(headers.get("性别")).getStringCellValue()),
                    () -> assertEquals("当班", sheet.getRow(1).getCell(headers.get("排班状态")).getStringCellValue()),
                    () -> assertEquals("一厂", sheet.getRow(1).getCell(headers.get("所属厂区")).getStringCellValue()),
                    () -> assertEquals("在职", sheet.getRow(1).getCell(headers.get("在职状态")).getStringCellValue()));
            if (sensitive) {
                assertEquals("110101199001011231", sheet.getRow(1).getCell(headers.get("中国身份证号")).getStringCellValue());
                assertEquals("LOCAL1", sheet.getRow(1).getCell(headers.get("当地身份证号")).getStringCellValue());
                assertEquals("E12345671", sheet.getRow(1).getCell(headers.get("护照号")).getStringCellValue());
            } else {
                for (var row : sheet) {
                    for (var cell : row) {
                        String value = new org.apache.poi.ss.usermodel.DataFormatter().formatCellValue(cell);
                        assertFalse(value.contains("11010119900101123"));
                        assertFalse(value.contains("LOCAL"));
                        assertFalse(value.contains("E1234567"));
                    }
                }
            }
        }
        assertEquals(99, request.getPageNo());
        assertEquals(1, request.getPageSize());
        assertTrue(response.getHeader("Content-Disposition").contains("attachment"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rosterExportsRetainDataAndTenantScope(boolean sensitive) throws Exception {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        insertSummaryEmployee(12L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
        insertSummaryEmployee(99L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
        TenantContextHolder.setTenantId(2L);
        insertSummaryEmployee(12L, "Goumeri", "PLANT_1", "Chinese", "ON_DUTY_DAY");
        TenantContextHolder.setTenantId(1L);
        scope(Set.of(12L), false);
        var response = new org.springframework.mock.web.MockHttpServletResponse();

        if (sensitive) service.exportSensitiveEmployees(new PersonnelEmployeePageReqVO(), response);
        else service.exportEmployees(new PersonnelEmployeePageReqVO(), response);

        try (var workbook = org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals(1, workbook.getSheetAt(0).getLastRowNum());
        }
    }

    @ParameterizedTest
    @CsvSource({"roster,0,Nigerien,未知,尼日尔", "sensitive,0,Nigerien,未知,尼日尔", "summary,0,Nigerien,未知,尼日尔",
            "roster,1,Chinese,男,中国", "sensitive,2,Chinese,女,中国", "summary,1,Chinese,男,中国",
            "roster,2,French,女,French", "sensitive,1,French,男,French", "summary,2,French,女,French"})
    void exportsUseSeededSexAndNationalityLabels(String endpoint, int sex, String nationality, String sexLabel, String nationalityLabel) throws Exception {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        var employee = insertSummaryEmployee(12L, "Goumeri", "PLANT_1", nationality, "ON_DUTY_DAY");
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setSex(sex));
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        switch (endpoint) {
            case "summary" -> service.exportDeptSummary(12L, response);
            case "sensitive" -> service.exportSensitiveEmployees(new PersonnelEmployeePageReqVO(), response);
            default -> service.exportEmployees(new PersonnelEmployeePageReqVO(), response);
        }
        try (var workbook = org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
            var sheet = workbook.getSheetAt("summary".equals(endpoint) ? 1 : 0);
            var headers = new java.util.HashMap<String, Integer>();
            sheet.getRow(0).forEach(cell -> headers.put(cell.getStringCellValue(), cell.getColumnIndex()));
            assertAll(
                    () -> assertEquals(sexLabel, sheet.getRow(1).getCell(headers.get("性别")).getStringCellValue()),
                    () -> assertEquals(nationalityLabel, sheet.getRow(1).getCell(headers.get("国籍")).getStringCellValue()));
        }
    }

    @Test
    void summaryWorkbookUsesUnassignedPlantLabelInTeamSheet() throws Exception {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        insertSummaryEmployee(12L, null, null, "Chinese", "ON_DUTY_DAY");
        var response = new org.springframework.mock.web.MockHttpServletResponse();

        service.exportDeptSummary(12L, response);

        try (var workbook = org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals("未分配厂区", workbook.getSheetAt(0).getRow(2).getCell(0).getStringCellValue());
            assertEquals("未分配厂区", workbook.getSheetAt(1).getRow(1).getCell(6).getStringCellValue());
        }
    }

    @Test
    void summaryWorkbookKeepsSummaryFirstAndGroupsTeamMembersAcrossPlants() throws Exception {
        when(deptApi.getDept(12L)).thenReturn(new DeptRespDTO().setId(12L).setName("Production"));
        when(deptApi.getChildDeptList(12L)).thenReturn(List.of(
                new DeptRespDTO().setId(13L).setParentId(12L).setName("Team[]:*?/\\"),
                new DeptRespDTO().setId(14L).setParentId(13L).setName("Nested"),
                new DeptRespDTO().setId(15L).setParentId(12L).setName("Team")));
        insertSummaryEmployee(12L, null, "PLANT_1", "Chinese", "ON_HOLD");
        for (long deptId : List.of(13L, 14L, 15L)) {
            var employee = insertSummaryEmployee(deptId, deptId == 14L ? "Koulele" : "Goumeri",
                    deptId == 14L ? "PLANT_2" : "PLANT_1", "Nigerien", "ON_DUTY_DAY");
            employeeMapper.updateById(new PersonnelEmployeeDO().setId(employee.getId()).setChinaIdNo("CN" + deptId)
                    .setLocalIdNo("NE" + deptId).setPassportNo("PASSPORT" + deptId).setPhoneNo("+227 90123456"));
        }
        var response = new org.springframework.mock.web.MockHttpServletResponse();

        service.exportDeptSummary(12L, response);

        try (var workbook = org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals(4, workbook.getNumberOfSheets());
            assertEquals("合并总表", workbook.getSheetName(0));
            var summarySheet = workbook.getSheetAt(0);
            assertEquals(13, summarySheet.getRow(0).getLastCellNum());
            assertTrue(summarySheet.getNumMergedRegions() > 0);
            var grand = summarySheet.getRow(4);
            assertEquals("现场总数", grand.getCell(1).getStringCellValue());
            assertEquals(3.0, grand.getCell(2).getNumericCellValue());
            assertEquals(1.0, grand.getCell(12).getNumericCellValue());
            var team = workbook.getSheet("Team");
            assertNotNull(team);
            assertEquals(2, team.getLastRowNum());
            assertNotNull(workbook.getSheet("Team (2)"));
            for (int index = 1; index < workbook.getNumberOfSheets(); index++) {
                var sheet = workbook.getSheetAt(index);
                assertEquals(13, sheet.getRow(0).getLastCellNum());
                for (var row : sheet) {
                    for (var cell : row) {
                        String value = new org.apache.poi.ss.usermodel.DataFormatter().formatCellValue(cell);
                        assertFalse(value.contains("PASSPORT"));
                        assertFalse(value.matches("(CN|NE)1[345]"));
                        assertFalse(value.contains("身份证号"));
                        assertFalse(value.contains("护照号"));
                    }
                }
            }
            assertEquals("+227 90123456", team.getRow(1).getCell(10).getStringCellValue());
            assertAll(
                    () -> assertEquals("未知", team.getRow(1).getCell(3).getStringCellValue()),
                    () -> assertEquals("一厂", team.getRow(1).getCell(6).getStringCellValue()),
                    () -> assertEquals("当班", team.getRow(1).getCell(9).getStringCellValue()));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"roster", "sensitive", "summary"})
    void everyExportRejectsNonAdminUserTypeEvenWithMatchingPermission(String endpoint) {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(7L).setUserType(UserTypeEnum.MEMBER.getValue()),
                new org.springframework.mock.web.MockHttpServletRequest());
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> {
            switch (endpoint) {
                case "roster" -> service.exportEmployees(new PersonnelEmployeePageReqVO(), response);
                case "sensitive" -> service.exportSensitiveEmployees(new PersonnelEmployeePageReqVO(), response);
                default -> service.exportDeptSummary(12L, response);
            }
        });
        assertEquals(0, response.getContentAsByteArray().length);
    }

    @Test
    void summaryExportRejectsUncoveredDepartmentBeforeWriting() {
        scope(Set.of(99L), true);
        var response = new org.springframework.mock.web.MockHttpServletResponse();

        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.exportDeptSummary(12L, response));
        assertEquals(0, response.getContentAsByteArray().length);
    }

    @ParameterizedTest
    @CsvSource({"false,false", "false,true", "true,false"})
    void sensitiveExportRejectsEitherMissingPermission(boolean export, boolean query) {
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:export-sensitive")).thenReturn(export);
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:query-sensitive")).thenReturn(query);
        var response = new org.springframework.mock.web.MockHttpServletResponse();

        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), () -> service.exportSensitiveEmployees(new PersonnelEmployeePageReqVO(), response));
        assertEquals(0, response.getContentAsByteArray().length);
    }

    private PersonnelEmployeeDO insertSummaryEmployee(Long deptId, String area, String plant, String nationality, String duty) {
        PersonnelEmployeeDO employee = new PersonnelEmployeeDO().setDeptId(deptId).setEnglishName("Synthetic Employee")
                .setArea(area).setPlant(plant).setNationality(nationality).setDutyStatus(duty);
        employeeMapper.insert(employee);
        return employee;
    }

    private PersonnelEmployeeCreateReqVO createRequest(Long deptId) {
        PersonnelEmployeeCreateReqVO req = new PersonnelEmployeeCreateReqVO();
        req.setDeptId(deptId);
        req.setEnglishName("Test Employee");
        req.setNationality("Chinese");
        req.setArea("Goumeri");
        return req;
    }

    private PersonnelEmployeeDO insertEmployee(Long deptId) {
        PersonnelEmployeeDO employee = new PersonnelEmployeeDO();
        employee.setDeptId(deptId);
        employee.setEnglishName("Test Employee");
        employee.setNationality("Chinese");
        employee.setLivingCamp("Camp A");
        employeeMapper.insert(employee);
        return employeeMapper.selectById(employee.getId()) == null ? employee : employeeMapper.selectById(employee.getId());
    }

    private PersonnelEmployeeUpdateReqVO updateRequest(PersonnelEmployeeDO employee) {
        return BeanUtils.toBean(employee, PersonnelEmployeeUpdateReqVO.class);
    }

    private PersonnelEmployeeCnProfileDO insertProfile(Long employeeId) {
        PersonnelEmployeeCnProfileDO profile = new PersonnelEmployeeCnProfileDO();
        profile.setEmployeeId(employeeId);
        profile.setPersonnelAttribute("EXPERT");
        profile.setDepartmentName("Production");
        profile.setCnPosition("Engineer");
        profile.setDomesticPhone("13800000000");
        profile.setIsInProjectCountry(true);
        profile.setReportedCampName("Camp A");
        profileMapper.insert(profile);
        return profile;
    }

    private PersonnelEmployeeVisaPermitDO insertPermit(Long employeeId) {
        PersonnelEmployeeVisaPermitDO permit = new PersonnelEmployeeVisaPermitDO();
        permit.setEmployeeId(employeeId);
        permit.setPermitCategory("WORK_PERMIT");
        permit.setExpiryDate(LocalDate.of(2027, 1, 1));
        permitMapper.insert(permit);
        return permit;
    }

    private PersonnelProvisionAccountReqVO provisionRequest(Long employeeId) {
        PersonnelProvisionAccountReqVO req = new PersonnelProvisionAccountReqVO();
        req.setEmployeeId(employeeId);
        req.setUsername("testuser");
        req.setPassword("test1234");
        req.setRoleIds(Set.of(21L));
        return req;
    }

    private void scope(Set<Long> deptIds, boolean self) {
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(deptIds).setSelf(self));
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue()), new org.springframework.mock.web.MockHttpServletRequest());
    }

    private void assertCode(Integer code, org.junit.jupiter.api.function.Executable action) {
        assertEquals(code, assertThrows(ServiceException.class, action).getCode());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class PermissionTestConfiguration {

        @Bean
        JdbcTemplate jdbcTemplate(javax.sql.DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }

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
