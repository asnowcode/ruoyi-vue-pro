package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelTestScopes;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionAnnotationAdvisor;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.cnprofile.PersonnelEmployeeCnProfileMapper;
import cn.iocoder.yudao.module.personnel.framework.datapermission.PersonnelDataPermissionRule;
import cn.iocoder.yudao.module.personnel.service.cnprofile.PersonnelCnProfileServiceImpl;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.personnel.enums.ImportConflictActionEnum.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({PersonnelImportServiceImpl.class, PersonnelCnProfileServiceImpl.class, PersonnelAccessGuard.class,
        DataPermissionAnnotationAdvisor.class, org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration.class,
        PersonnelImportServiceImplTest.PermissionTestConfiguration.class})
class PersonnelImportServiceImplTest extends BaseDbUnitTest {

    private static final List<String> ROSTER_1 = List.of("No.", "Area", "Chinese Name", "English Name", "Position",
            "Nationality", "Status", "Arrival Date of This Shift", "Vacation Date", "Work Location", "Living Camp",
            "Contract No.", "Contractor", "Company", "Medical Check-up", "Oversees Security Training",
            "Approval Status For Working at Niger", "Passport No.", "Passport End Date", "Phone No.", "China I.D. No.", "Remarks", "Uniform Size");
    private static final List<String> ROSTER_3 = List.of("Location", "No.", "Chinese Name", "English Name", "Position",
            "Nationality", "Status", "Arrival Date of This Shift", "Vacation Date", "Work Location", "LivingCamp",
            "Contract No.", "Contractor", "Company", "Passport No.", "Phone No.", "I.D. No.", "Remarks");
    private static final List<String> ROSTER_4 = List.of("Location", "No.", "Chinese Name", "English Name", "Position",
            "Nationality", "Status", "Arrival Date of This Shift", "Vacation Date", "Work Location", "Living Camp",
            "Contract No.", "Contractor", "Company", "Passport No.", "Phone No.", "I.D. No.", "Remarks", "Site Manager");
    private static final List<String> CN = List.of("*人员属性(中石油、非中石油）", "*企业名称\n（人员属性为“非中石油”时，必，填报人事关系所在单位名称）",
            "*姓名", "*血型", "*性别", "*年龄", "*身份证号码", "出生年月", "*护照号码", "*人员是否在项目所在国家",
            "*国内手机号", "*所在营地\n（如果人员在项目所在国家，必须填写所在营地，并与营地信息中营地名称保持一致）",
            "所在国地区（州/直辖市）", "所在国城市", "*部门名称", "*职位", "国内常住省（直辖市）",
            "市、区县、街道、小区等具体地址", "*人事关系所在单位", "出国日期", "*轮休周期", "备注", "Passportnumber", "单位", "位置", "备注");

    @Resource private PersonnelImportService service;
    @MockitoSpyBean private PersonnelEmployeeMapper employeeMapper;
    @MockitoSpyBean private PersonnelEmployeeCnProfileMapper profileMapper;
    @MockitoBean private PermissionCommonApi permissionApi;
    @MockitoBean private PersonnelScopeResolver scopeResolver;
    @MockitoBean private DeptApi deptApi;
    @MockitoBean private DictDataApi dictDataApi;
    @MockitoBean private ConfigApi configApi;
    @MockitoBean private AdminUserApi adminUserApi;

    @BeforeEach
    void setUp() {
        when(scopeResolver.resolve()).thenAnswer(invocation -> PersonnelTestScopes.resolve(permissionApi));
        TenantContextHolder.setTenantId(1L);
        login();
        when(permissionApi.hasAnyPermissions(eq(7L), anyString())).thenReturn(true);
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setAll(true));
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(12L);
        dept.setName("Production");
        when(deptApi.getDeptListByNames(anyCollection()))
                .thenReturn(List.of(dept));
        when(dictDataApi.getDictDataList("personnel_cn_attribute"))
                .thenReturn(List.of(new DictDataRespDTO().setValue("CNPC").setLabel("中石油"),
                        new DictDataRespDTO().setValue("NON_CNPC").setLabel("非中石油")));
        when(configApi.getConfigValueByKey("personnel.area.plant-mapping")).thenReturn("{\"Goumeri\":\"PLANT_1\"}");
        when(dictDataApi.getDictDataList("personnel_area")).thenReturn(List.of(
                new DictDataRespDTO().setValue("Goumeri"), new DictDataRespDTO().setValue("CustomArea")));
        when(dictDataApi.getDictDataList("personnel_plant")).thenReturn(List.of(
                new DictDataRespDTO().setValue("PLANT_1").setLabel("一厂"),
                new DictDataRespDTO().setValue("PLANT_2").setLabel("二厂"),
                new DictDataRespDTO().setValue("PLANT_3").setLabel("Plant Three"),
                new DictDataRespDTO().setValue("PLANT_OLD").setLabel("旧厂")
                        .setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.DISABLE.getStatus())));
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void previewAndCommitRequireImportPermission(boolean canQuerySensitive) throws Exception {
        var file = file(ROSTER_1, 1, List.of(roster("Alice", "P1")));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:import")).thenReturn(false);
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:query-sensitive")).thenReturn(canQuerySensitive);
        assertAll(
                () -> assertEquals(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), assertThrows(ServiceException.class,
                        () -> service.previewImport(file, "ROSTER_GENERAL", 12L)).getCode()),
                () -> assertEquals(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(), assertThrows(ServiceException.class,
                        () -> service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview))).getCode()));
        assertEquals(0L, employeeMapper.selectCount());
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:import")).thenReturn(true);
        when(permissionApi.hasAnyPermissions(7L, "personnel:employee:query-sensitive")).thenReturn(true);
        var allowed = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertEquals("CREATE", allowed.getRows().getFirst().getStatus());
        assertTrue(service.commitImport(file, "ROSTER_GENERAL", 12L, payload(allowed)).isSuccess());
    }

    @ParameterizedTest
    @CsvSource({"On Vacation,ON_LEAVE", "Vacation,ON_LEAVE", "休假中,ON_LEAVE", "unknown,ON_HOLD", ",ON_HOLD"})
    void importStoresCanonicalDutyStatusOnCreateAndUpdate(String raw, String expected) throws Exception {
        var data = roster("Alice", "P1");
        data.put("Status", raw);
        var file = file(ROSTER_1, 1, List.of(data));
        assertTrue(commit(file, "ROSTER_GENERAL").isSuccess());
        var saved = employeeMapper.selectList().getFirst();
        assertEquals(expected, saved.getDutyStatus());
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(saved.getId()).setDutyStatus("ON_DUTY_DAY"));
        assertTrue(commit(file, "ROSTER_GENERAL").isSuccess());
        assertEquals(expected, employeeMapper.selectById(saved.getId()).getDutyStatus());
    }

    @ParameterizedTest
    @CsvSource({"CNPC_CN_REPORT,ON_DUTY_DAY", "CNPC_CN_REPORT,ON_LEAVE", "ROSTER_GENERAL,ON_DUTY_DAY", "ROSTER_GENERAL,ON_LEAVE"})
    void importWithoutDutyColumnDefaultsOnCreateAndPreservesDutyOnUpdate(String template, String duty) throws Exception {
        boolean cnReport = "CNPC_CN_REPORT".equals(template);
        var headers = cnReport ? CN : ROSTER_1.stream().filter(header -> !"Status".equals(header)).toList();
        var data = cnReport ? cn("张三", "P1") : roster("Alice", "P1");
        var file = file(headers, cnReport ? 6 : 1, List.of(data));
        assertTrue(commit(file, template).isSuccess());
        var saved = employeeMapper.selectList().getFirst();
        assertEquals("ON_HOLD", saved.getDutyStatus());
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(saved.getId()).setDutyStatus(duty));

        assertTrue(commit(file, template).isSuccess());

        assertEquals(duty, employeeMapper.selectById(saved.getId()).getDutyStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"尼日尔", "尼方", "Niger", "NE", "nigerien", "Nigérien", "Nigérienne"})
    void importStoresCanonicalNigerienNationality(String raw) throws Exception {
        var data = roster("Alice", "P1");
        data.put("Nationality", raw);
        var file = file(ROSTER_1, 1, List.of(data));
        assertTrue(commit(file, "ROSTER_GENERAL").isSuccess());
        assertEquals("Nigerien", employeeMapper.selectList().getFirst().getNationality());
    }

    @ParameterizedTest
    @CsvSource({" goumeri ,Goumeri,PLANT_1", " customarea ,CustomArea,"})
    void importUsesDictionaryAreaBeforePlantDerivationOnCreateAndUpdate(String raw, String area, String plant) throws Exception {
        var data = roster("Alice", "P1");
        data.put("Area", raw);
        var file = file(ROSTER_1, 1, List.of(data));
        assertTrue(commit(file, "ROSTER_GENERAL").isSuccess());
        var saved = employeeMapper.selectList().getFirst();
        assertEquals(area, saved.getArea());
        assertEquals(plant, saved.getPlant());
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(saved.getId()).setArea("OldArea"));
        assertTrue(commit(file, "ROSTER_GENERAL").isSuccess());
        assertEquals(area, employeeMapper.selectById(saved.getId()).getArea());
        assertEquals(plant, employeeMapper.selectById(saved.getId()).getPlant());
    }

    @ParameterizedTest
    @CsvSource({"true,Niamey,,", "true,,,", "true,Niamey,PLANT_2,PLANT_2", "true,,PLANT_2,PLANT_2",
            "false,Niamey,PLANT_2,PLANT_2", "false,,PLANT_2,PLANT_2", "true,Goumeri,PLANT_2,PLANT_1"})
    void importPlantUsesMappingOrExplicitValueAndClearsStalePlant(boolean update, String area, String plant, String expected) throws Exception {
        if (update) {
            var existing = employee("Alice", "P1", "E1");
            employeeMapper.updateById(new PersonnelEmployeeDO().setId(existing.getId()).setArea("Goumeri").setPlant("PLANT_1"));
        }
        var headers = new ArrayList<>(ROSTER_1);
        headers.add("Plant");
        var data = roster("Alice", "P1");
        data.put("Area", area);
        data.put("Plant", plant);

        assertTrue(commit(file(headers, 1, List.of(data)), "ROSTER_GENERAL").isSuccess());

        var saved = employeeMapper.selectList().getFirst();
        assertEquals(area, saved.getArea());
        assertEquals(expected, saved.getPlant());
    }

    @Test
    void cnReportWithoutAreaKeepsStoredAreaAndPlant() throws Exception {
        var file = file(CN, 6, List.of(cn("张三", "P1")));
        assertTrue(commit(file, "CNPC_CN_REPORT").isSuccess());
        var saved = employeeMapper.selectList().getFirst();
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(saved.getId()).setArea("Goumeri").setPlant("PLANT_1"));

        assertTrue(commit(file, "CNPC_CN_REPORT").isSuccess());

        assertEquals("Goumeri", employeeMapper.selectById(saved.getId()).getArea());
        assertEquals("PLANT_1", employeeMapper.selectById(saved.getId()).getPlant());
    }

    @Test
    void rosterUpdateWithoutAreaOrPlantColumnKeepsStoredValues() throws Exception {
        var existing = employee("Alice", "P1", "E1");
        employeeMapper.updateById(new PersonnelEmployeeDO().setId(existing.getId())
                .setArea("Goumeri").setPlant("PLANT_1").setDutyStatus("ON_DUTY_DAY"));

        var noAreaNoPlant = ROSTER_1.stream().filter(h -> !"Area".equals(h)).toList();
        var row1 = roster("Alice", "P1");
        row1.put("Position", "Lead Operator");
        row1.put("Status", "ON_DUTY_DAY");
        assertTrue(commit(file(noAreaNoPlant, 1, List.of(row1)), "ROSTER_GENERAL").isSuccess());
        var after1 = employeeMapper.selectById(existing.getId());
        assertEquals("Goumeri", after1.getArea());
        assertEquals("PLANT_1", after1.getPlant());
        assertEquals("Lead Operator", after1.getPosition());

        var plantOnly = new ArrayList<>(noAreaNoPlant);
        plantOnly.add("Plant");
        var row2 = roster("Alice", "P1");
        row2.put("Plant", "PLANT_2");
        row2.put("Status", "ON_DUTY_DAY");
        assertTrue(commit(file(plantOnly, 1, List.of(row2)), "ROSTER_GENERAL").isSuccess());
        var after2 = employeeMapper.selectById(existing.getId());
        assertEquals("Goumeri", after2.getArea());
        assertEquals("PLANT_1", after2.getPlant());

        employeeMapper.updateById(new PersonnelEmployeeDO().setId(existing.getId())
                .setArea("Niamey").setPlant("PLANT_1"));
        assertTrue(commit(file(plantOnly, 1, List.of(row2)), "ROSTER_GENERAL").isSuccess());
        var after3 = employeeMapper.selectById(existing.getId());
        assertEquals("Niamey", after3.getArea());
        assertEquals("PLANT_2", after3.getPlant());

        var row4 = roster("Alice", "P1");
        row4.put("Area", "");
        row4.put("Status", "ON_DUTY_DAY");
        assertTrue(commit(file(ROSTER_1, 1, List.of(row4)), "ROSTER_GENERAL").isSuccess());
        var after4 = employeeMapper.selectById(existing.getId());
        assertNull(after4.getArea());
        assertEquals("PLANT_2", after4.getPlant());
    }

    @ParameterizedTest
    @CsvSource({"PLANT_1,PLANT_1", "plant_1,PLANT_1", "一厂,PLANT_1", " 一厂 ,PLANT_1", "plant three,PLANT_3"})
    void importResolvesPlantCodeAndLabelCaseInsensitively(String raw, String expected) throws Exception {
        var headers = new ArrayList<>(ROSTER_1);
        headers.add("所属厂区");
        var data = roster("Alice", "P1");
        data.put("所属厂区", raw);

        assertTrue(commit(file(headers, 1, List.of(data)), "ROSTER_GENERAL").isSuccess());

        assertEquals(expected, employeeMapper.selectList().getFirst().getPlant());
    }

    @ParameterizedTest
    @ValueSource(strings = {"未分配厂区", "未知厂区", "BOGUS", "PLANT_OLD", "旧厂"})
    void importRejectsUnknownOrDisabledPlantTextInPreview(String raw) throws Exception {
        var headers = new ArrayList<>(ROSTER_1);
        headers.add("所属厂区");
        var data = roster("Alice", "P1");
        data.put("所属厂区", raw);
        var file = file(headers, 1, List.of(data));

        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);

        assertEquals("INVALID", preview.getRows().getFirst().getStatus());
        assertFalse(service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview)).isSuccess());
        assertEquals(0L, employeeMapper.selectCount());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 4})
    void adaptsExactRosterHeadersAndNormalizesNationalityAndKeys(int headerRow) throws Exception {
        List<String> headers = switch (headerRow) { case 1 -> ROSTER_1; case 3 -> ROSTER_3; default -> ROSTER_4; };
        Map<String, String> data = roster("Alice", " p - 123 ");
        data.put("No.", "42");
        data.put("Nationality", " CN ");
        data.put("Area", "Goumeri");
        data.put("Location", "Goumeri");
        data.put("Living Camp", "Camp A");
        data.put("LivingCamp", "Camp A");
        data.put("China I.D. No.", "110105199001010010");
        data.put("I.D. No.", "110105199001010010");
        data.put("Oversees Security Training", "Passed");
        data.put("Site Manager", "Manager text");
        data.put("Arrival Date of This Shift", "2026-3-4");
        var file = file(headers, headerRow, List.of(data));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertEquals(headerRow + 1, preview.getRows().getFirst().getRowIndex());
        assertEquals("CREATE", preview.getRows().getFirst().getStatus());
        assertEquals(0L, employeeMapper.selectCount());
        assertTrue(service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview)).isSuccess());
        PersonnelEmployeeDO employee = employeeMapper.selectList().getFirst();
        assertEquals("Chinese", employee.getNationality());
        assertEquals("P123", employee.getPassportNo());
        assertEquals("110105199001010010", employee.getChinaIdNo());
        assertNull(employee.getLocalIdNo());
        assertNull(employee.getEmployeeNo());
        assertEquals("PLANT_1", employee.getPlant());
        assertEquals("Camp A", employee.getLivingCamp());
        assertEquals(LocalDate.of(2026, 3, 4), employee.getShiftArrivalDate());
        assertEquals(headerRow == 1 ? "Passed" : null, employee.getOverseasSecurityTraining());
        assertEquals(headerRow == 4 ? "Manager text" : null, employee.getSiteManager());
        assertNull(employee.getSiteManagerUserId());
        verifyNoInteractions(adminUserApi);
    }

    @ParameterizedTest
    @CsvSource({"ROSTER_GENERAL, false", "ROSTER_GENERAL, true", "CNPC_CN_REPORT, false"})
    void importsHeadersWithWhitespaceAndAsciiCaseVariants(String template, boolean lowercase) throws Exception {
        boolean cnReport = "CNPC_CN_REPORT".equals(template);
        List<String> original = new ArrayList<>(cnReport ? CN.subList(0, 22) : ROSTER_1);
        Map<String, String> data = cnReport ? cn("张三", "CN1") : roster("Alice", "P1");
        if (cnReport) {
            data.put(CN.get(0), "非中石油");
            data.put(CN.get(1), "Enterprise");
        } else {
            original.add("Department");
            data.put("Department", "Production");
            data.put("Living Camp", "Camp A");
            data.put("Oversees Security Training", "Passed");
        }
        List<String> headers = new ArrayList<>();
        Map<String, String> cells = new HashMap<>();
        for (String header : original) {
            String variant = " \t" + header.replaceAll("\\s+", "  \t ") + "  ";
            if (lowercase) {
                variant = variant.toLowerCase(Locale.ROOT);
            }
            headers.add(variant);
            cells.put(variant, data.get(header));
        }
        var file = file(headers, cnReport ? 6 : 3, List.of(cells));
        var preview = assertDoesNotThrow(() -> service.previewImport(file, template, null));
        assertEquals("CREATE", preview.getRows().getFirst().getStatus());
        assertTrue(service.commitImport(file, template, null, payload(preview)).isSuccess());
        var employee = employeeMapper.selectList().getFirst();
        assertEquals(12L, employee.getDeptId());
        assertEquals(cnReport ? "CN1" : "P1", employee.getPassportNo());
        if (cnReport) {
            var profile = profileMapper.selectList().getFirst();
            assertEquals("Enterprise", profile.getEnterpriseName());
            assertEquals("clean remark", profile.getRemarks());
        } else {
            assertEquals("Alice", employee.getEnglishName());
            assertEquals("Camp A", employee.getLivingCamp());
            assertEquals("Passed", employee.getOverseasSecurityTraining());
        }
    }

    @Test
    void supportsOverseasAliasAndForeignIdentityRouting() throws Exception {
        List<String> headers = new ArrayList<>(ROSTER_1);
        headers.set(15, "Overseas Security Training");
        Map<String, String> row = roster("Alice", "P1");
        row.put("China I.D. No.", "local - 42");
        row.put("Overseas Security Training", "Passed");
        var file = file(headers, 1, List.of(row));
        assertTrue(commit(file, "ROSTER_GENERAL").isSuccess());
        var employee = employeeMapper.selectList().getFirst();
        assertEquals("LOCAL42", employee.getLocalIdNo());
        assertNull(employee.getChinaIdNo());
        assertEquals("Passed", employee.getOverseasSecurityTraining());
    }

    @Test
    void employeeNumberWinsWaterfallButCrossEmployeeKeysAbortBatch() throws Exception {
        var first = employee("Alice", "P1", "E1");
        var second = employee("Other", "P2", "E2");
        List<String> headers = new ArrayList<>(ROSTER_1);
        headers.add("Employee No.");
        var row = roster("Alice", "P2");
        row.put("Employee No.", " e - 1 ");
        var file = file(headers, 1, List.of(roster("New", "P3"), row));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertEquals(first.getId(), preview.getRows().get(1).getEmployeeId());
        assertEquals("UPDATE", preview.getRows().get(1).getStatus());
        var result = service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview));
        assertFalse(result.isSuccess());
        assertEquals(3, result.getConflicts().getFirst().getRowIndex());
        assertEquals(2L, employeeMapper.selectCount());
        assertEquals("P2", employeeMapper.selectById(second.getId()).getPassportNo());
    }

    @Test
    void nationalityCnHeaderDirtyColumnsAndIdBirthDateAreAdapted() throws Exception {
        var data = cn("张三", "CN1");
        data.put("*身份证号码", "110105199001150013");
        data.put("出生年月", "1990-01");
        var file = file(CN, 6, List.of(data));
        var preview = service.previewImport(file, "CNPC_CN_REPORT", null);
        assertEquals("CREATE", preview.getRows().getFirst().getStatus());
        assertTrue(service.commitImport(file, "CNPC_CN_REPORT", null, payload(preview)).isSuccess());
        var employee = employeeMapper.selectList().getFirst();
        assertEquals(LocalDate.of(1990, 1, 15), employee.getBirthDate());
        assertEquals("Chinese", employee.getNationality());
        assertEquals("CN1", employee.getPassportNo());
        assertNull(employee.getCompany());
        assertNull(employee.getArea());
        var profile = profileMapper.selectList().getFirst();
        assertEquals("CNPC", profile.getPersonnelAttribute());
        assertEquals("clean remark", profile.getRemarks());
        assertNull(profile.getRotationCycle());
        assertNull(profile.getHrAffiliatedUnit());
        verify(dictDataApi, atLeastOnce()).validateDictDataList("personnel_cn_attribute", List.of("CNPC"));
    }

    @Test
    void conflictingBirthMonthIsInvalidAndImpossibleIdFallsBack() throws Exception {
        var data = cn("张三", "CN1");
        data.put("*身份证号码", "110105199001150013");
        data.put("出生年月", "1991-02");
        var invalid = service.previewImport(file(CN, 6, List.of(data)), "CNPC_CN_REPORT", 12L);
        assertEquals("INVALID", invalid.getRows().getFirst().getStatus());
        data.put("*身份证号码", "110105199013450013");
        var file = file(CN, 6, List.of(data));
        assertTrue(commit(file, "CNPC_CN_REPORT").isSuccess());
        assertEquals(LocalDate.of(1991, 2, 1), employeeMapper.selectList().getFirst().getBirthDate());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROSTER_GENERAL", "CNPC_CN_REPORT"})
    void numericChinaIdCorruptionIsInvalidAndTextReimportCreatesOnlyOneEmployee(String template) throws Exception {
        boolean cnReport = "CNPC_CN_REPORT".equals(template);
        List<String> headers = cnReport ? CN : ROSTER_1;
        Map<String, Object> data = new HashMap<>(cnReport ? cn("张三", null) : roster("Alice", null));
        data.put("Nationality", "Chinese");
        String idHeader = cnReport ? "*身份证号码" : "China I.D. No.";
        data.put(idHeader, 110101199001011234.0);
        var numeric = file(headers, 1, List.of(data));
        var preview = service.previewImport(numeric, template, 12L);
        var row = preview.getRows().getFirst();
        assertEquals("INVALID", row.getStatus());
        assertTrue(row.getReason().contains("校验码"));
        assertTrue(row.getReason().contains("数字"));
        var result = service.commitImport(numeric, template, 12L, payload(preview));
        assertFalse(result.isSuccess());
        assertEquals(row.getReason(), result.getConflicts().getFirst().getReason());
        assertEquals(0L, employeeMapper.selectCount());
        data.put(idHeader, "110101199001011237");
        var text = file(headers, 1, List.of(data));
        assertTrue(commit(text, template).isSuccess());
        assertTrue(commit(text, template).isSuccess());
        assertEquals(1L, employeeMapper.selectCount());
        assertEquals("110101199001011237", employeeMapper.selectList().getFirst().getChinaIdNo());
    }

    @ParameterizedTest
    @CsvSource({"110101199001011237, CREATE", "11010519491231002x, CREATE",
            "110101199001011234, INVALID", "110101199001011000, INVALID",
            "11010119900101123A, INVALID", "110105491231002, CREATE", "LEGACY-ID, CREATE"})
    void chinaIdChecksumAcceptsValidIdsAndKeepsLegacyValues(String id, String status) throws Exception {
        var data = roster("Alice", "P1");
        data.put("Nationality", "Chinese");
        data.put("China I.D. No.", id);
        var preview = service.previewImport(file(ROSTER_1, 1, List.of(data)), "ROSTER_GENERAL", 12L);
        assertEquals(status, preview.getRows().getFirst().getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROSTER_GENERAL", "CNPC_CN_REPORT"})
    void departmentLookupUsesOnlyDistinctSheetNamesOncePerRequest(String template) throws Exception {
        boolean cnReport = "CNPC_CN_REPORT".equals(template);
        List<String> headers = new ArrayList<>(cnReport ? CN : ROSTER_1);
        String deptHeader = cnReport ? "*部门名称" : "Department";
        if (!cnReport) {
            headers.add(deptHeader);
        }
        List<Map<String, String>> data = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            var row = cnReport ? cn("员工" + i, "P" + i) : roster("Employee" + i, "P" + i);
            row.put(deptHeader, switch (i) {
                case 0, 2 -> "Production";
                case 1 -> "Unknown";
                default -> cnReport ? "Production" : "";
            });
            data.add(row);
        }
        var file = file(headers, 1, data);
        var preview = service.previewImport(file, template, 12L);
        assertEquals(List.of("CREATE", "CREATE", "CREATE", "CREATE"),
                preview.getRows().stream().map(PersonnelImportPreviewRespVO.Row::getStatus).toList());
        verify(deptApi).getDeptListByNames(argThat(names -> names.size() == 2
                && new HashSet<>(names).equals(Set.of("Production", "Unknown"))));
        clearInvocations(deptApi);
        assertTrue(service.commitImport(file, template, 12L, payload(preview)).isSuccess());
        verify(deptApi).getDeptListByNames(argThat(names -> names.size() == 2
                && new HashSet<>(names).equals(Set.of("Production", "Unknown"))));
    }

    @ParameterizedTest
    @CsvSource({"ROSTER_GENERAL, false", "ROSTER_GENERAL, true", "CNPC_CN_REPORT, false", "CNPC_CN_REPORT, true"})
    void ambiguousDepartmentIsInvalidEvenWithMatchedOrDefaultDepartment(String template, boolean existing) throws Exception {
        if (existing) {
            employee("Alice", "P1", "E1");
        }
        DeptRespDTO first = new DeptRespDTO();
        first.setId(12L);
        first.setName("一班");
        DeptRespDTO second = new DeptRespDTO();
        second.setId(13L);
        second.setName("一班");
        when(deptApi.getDeptListByNames(anyCollection()))
                .thenReturn(List.of(first, second));
        boolean cnReport = "CNPC_CN_REPORT".equals(template);
        List<String> headers = new ArrayList<>(cnReport ? CN : ROSTER_1);
        String deptHeader = cnReport ? "*部门名称" : "Department";
        if (!cnReport) {
            headers.add(deptHeader);
        }
        var data = cnReport ? cn("张三", "P1") : roster("Alice", "P1");
        data.put(deptHeader, "一班");
        var file = file(headers, 1, List.of(data));
        var preview = service.previewImport(file, template, 99L);
        assertEquals("INVALID", preview.getRows().getFirst().getStatus());
        assertEquals("部门名称不唯一", preview.getRows().getFirst().getReason());
        var result = service.commitImport(file, template, 99L, payload(preview));
        assertFalse(result.isSuccess());
        assertEquals("部门名称不唯一", result.getConflicts().getFirst().getReason());
        assertEquals(existing ? 1L : 0L, employeeMapper.selectCount());
    }

    @Test
    void departmentFallsBackAndAttributeUsesExistingValidation() throws Exception {
        var data = cn("张三", "CN1");
        data.put("*部门名称", "Unknown");
        assertEquals("INVALID", service.previewImport(file(CN, 6, List.of(data)), "CNPC_CN_REPORT", null).getRows().getFirst().getStatus());
        data.put("*人员属性(中石油、非中石油）", "非中石油");
        assertEquals("INVALID", service.previewImport(file(CN, 6, List.of(data)), "CNPC_CN_REPORT", 12L).getRows().getFirst().getStatus());
        data.put(CN.get(1), "Company");
        assertTrue(commit(file(CN, 6, List.of(data)), "CNPC_CN_REPORT").isSuccess());
        assertEquals("NON_CNPC", profileMapper.selectList().getFirst().getPersonnelAttribute());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void staleEmployeeOrProfileTimestampAbortsBothTables(boolean profileDrift) throws Exception {
        var original = file(CN, 6, List.of(cn("张三", "CN1")));
        assertTrue(commit(original, "CNPC_CN_REPORT").isSuccess());
        var employee = employeeMapper.selectList().getFirst();
        var file = file(CN, 6, List.of(cn("New", "CN2"), cn("张三", "CN1")));
        var preview = service.previewImport(file, "CNPC_CN_REPORT", 12L);
        if (profileDrift) {
            profileMapper.update(null, new UpdateWrapper<PersonnelEmployeeCnProfileDO>().eq("employee_id", employee.getId())
                    .set("update_time", LocalDateTime.of(2001, 1, 1, 0, 0)).set("remarks", "concurrent"));
        } else {
            employeeMapper.update(null, new UpdateWrapper<PersonnelEmployeeDO>().eq("id", employee.getId())
                    .set("update_time", LocalDateTime.of(2001, 1, 1, 0, 0)).set("remarks", "concurrent"));
        }
        var result = service.commitImport(file, "CNPC_CN_REPORT", 12L, payload(preview));
        assertFalse(result.isSuccess());
        assertEquals(8, result.getConflicts().getFirst().getRowIndex());
        assertEquals(1L, employeeMapper.selectCount());
        assertEquals(1L, profileMapper.selectCount());
    }

    @Test
    void databaseConflictAfterFirstWriteRollsBackEmployeeAndProfileInserts() throws Exception {
        doThrow(new DuplicateKeyException("simulated concurrent insert")).when(profileMapper)
                .insert(argThat((PersonnelEmployeeCnProfileDO p) -> "Second".equals(p.getRemarks())));
        var changed = cn("Second", "CN2");
        changed.put("备注", "Second");
        var file = file(CN, 6, List.of(cn("First", "CN1"), changed));
        var preview = service.previewImport(file, "CNPC_CN_REPORT", 12L);
        var result = service.commitImport(file, "CNPC_CN_REPORT", 12L, payload(preview));
        assertFalse(result.isSuccess());
        assertEquals(8, result.getConflicts().getFirst().getRowIndex());
        assertEquals(0, result.getCreated());
        assertEquals(0L, employeeMapper.selectCount());
        assertEquals(0L, profileMapper.selectCount());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CNPC_CN_REPORT", "ROSTER_GENERAL"})
    void matchingReadsGrowBy200RowChunksInPreviewAndCommit(String template) throws Exception {
        boolean cnReport = "CNPC_CN_REPORT".equals(template);
        var rows = new ArrayList<Map<String, String>>();
        for (int i = 0; i < 401; i++) {
            rows.add(cnReport ? cn("员工" + i, "P" + i) : roster("Employee " + i, "P" + i));
        }
        var file = file(cnReport ? CN : ROSTER_1, 6, rows);
        List<Long> previewReads = new ArrayList<>();
        List<Long> commitReads = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) {
            clearInvocations(employeeMapper, profileMapper);
            var preview = service.previewImport(file, template, 12L);
            previewReads.add(matchingReads());
            String status = pass == 0 ? "CREATE" : "UPDATE";
            assertTrue(preview.getRows().stream().allMatch(row -> status.equals(row.getStatus())));
            clearInvocations(employeeMapper, profileMapper);
            var result = service.commitImport(file, template, 12L, payload(preview));
            commitReads.add(matchingReads());
            assertTrue(result.isSuccess(), result.toString());
            assertEquals(401, pass == 0 ? result.getCreated() : result.getUpdated());
        }
        if (!cnReport) {
            rows.forEach(row -> row.put("Passport No.", "NEW" + row.get("Passport No.")));
            var conflicts = file(ROSTER_1, 6, rows);
            clearInvocations(employeeMapper, profileMapper);
            var preview = service.previewImport(conflicts, template, 12L);
            previewReads.add(matchingReads());
            assertTrue(preview.getRows().stream().allMatch(row -> "CONFLICT_NEED_REVIEW".equals(row.getStatus())
                    && row.getCandidates().size() == 1));
            var request = payload(preview);
            preview.getRows().forEach(row -> {
                var resolution = new PersonnelImportCommitReqVO.Resolution();
                resolution.setRowIndex(row.getRowIndex());
                resolution.setAction(SKIP);
                request.getResolutions().add(resolution);
            });
            clearInvocations(employeeMapper, profileMapper);
            var result = service.commitImport(conflicts, template, 12L, request);
            commitReads.add(matchingReads());
            assertTrue(result.isSuccess());
            assertEquals(401, result.getSkipped());
        }
        System.out.printf("401-row %s matching reads: preview=%s, commit=%s%n", template, previewReads, commitReads);
        assertAll(
                () -> assertTrue(previewReads.stream().allMatch(count -> count <= 3 * 3), previewReads.toString()),
                () -> assertTrue(commitReads.stream().allMatch(count -> count <= 3 * 6), commitReads.toString()));
        assertEquals(401L, employeeMapper.selectCount());
        assertEquals(cnReport ? 401L : 0L, profileMapper.selectCount());
    }

    private long matchingReads() {
        return List.of(employeeMapper, profileMapper).stream()
                .flatMap(mapper -> mockingDetails(mapper).getInvocations().stream())
                .filter(call -> switch (call.getMethod().getName()) {
                    case "selectListByNaturalKeys", "selectList" -> true;
                    case "selectOne" -> call.getArguments().length == 2;
                    default -> false;
                }).count();
    }

    @Test
    void rejects5001RowsAndOversizedFile() throws Exception {
        var rows = new ArrayList<Map<String, String>>();
        for (int i = 0; i < 5001; i++) {
            rows.add(roster("Name " + i, "P" + i));
        }
        var file = file(ROSTER_1, 1, rows);
        assertCode(IMPORT_ROW_LIMIT_EXCEEDED.getCode(), () -> service.previewImport(file, "ROSTER_GENERAL", 12L));
        var oversized = new MockMultipartFile("file", "large.xlsx", "application/octet-stream", new byte[5 * 1024 * 1024 + 1]);
        assertCode(IMPORT_FILE_TOO_LARGE.getCode(), () -> service.previewImport(oversized, "ROSTER_GENERAL", 12L));
    }

    @Test
    void duplicateNormalizedKeysInvalidateBothRowsAndCannotCommit() throws Exception {
        var file = file(ROSTER_1, 1, List.of(roster("One", "p - 1"), roster("Two", "P1")));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertTrue(preview.getRows().stream().allMatch(row -> "INVALID".equals(row.getStatus())));
        var result = service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview));
        assertFalse(result.isSuccess());
        assertEquals(2, result.getConflicts().size());
        assertEquals(0L, employeeMapper.selectCount());
    }

    @Test
    void identityLockedRowsAreSkippedAndBindingsArePreservedOnUpdate() throws Exception {
        var employee = employee("Alice", "P1", "E1");
        employee.setSiteManagerUserId(90L);
        employee.setPostId(91L);
        employee.setUserId(92L);
        employeeMapper.updateById(employee);
        var file = file(ROSTER_4, 1, List.of(roster("Different", "P1")));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertEquals("IDENTITY_LOCKED_SKIP", preview.getRows().getFirst().getStatus());
        assertEquals(1, service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview)).getSkipped());
        employeeMapper.update(null, new UpdateWrapper<PersonnelEmployeeDO>().eq("id", employee.getId())
                .set("update_time", LocalDateTime.of(2001, 1, 1, 0, 0)));
        assertFalse(service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview)).isSuccess());
        var row = roster("Alice", "P1");
        row.put("Site Manager", "new text");
        row.put("Living Camp", "new camp");
        assertTrue(commit(file(ROSTER_4, 1, List.of(row)), "ROSTER_GENERAL").isSuccess());
        var after = employeeMapper.selectById(employee.getId());
        assertEquals("Alice", after.getEnglishName());
        assertEquals(90L, after.getSiteManagerUserId());
        assertEquals(91L, after.getPostId());
        assertEquals(92L, after.getUserId());
        assertEquals("new camp", after.getLivingCamp());
        verifyNoInteractions(adminUserApi);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void nameCompanyConflictSupportsBindAndForceCreateWithMaskedSummary(boolean bind) throws Exception {
        var employee = employee("Alice", "OLD", "E1");
        employee.setCompany(" Company ");
        employeeMapper.updateById(employee);
        var file = file(ROSTER_1, 1, List.of(roster("Alice", "NEW")));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        var row = preview.getRows().getFirst();
        assertEquals("CONFLICT_NEED_REVIEW", row.getStatus());
        assertEquals("A***", row.getCandidates().getFirst().getSummary());
        assertFalse(service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview)).isSuccess());
        var payload = payload(preview);
        var resolution = new PersonnelImportCommitReqVO.Resolution();
        resolution.setRowIndex(2);
        resolution.setAction(bind ? BIND_EMPLOYEE : FORCE_CREATE);
        if (bind) {
            resolution.setTargetEmployeeId(employee.getId());
            var candidate = row.getCandidates().getFirst();
            payload.getExpectedRows().getFirst().setEmployeeId(candidate.getEmployeeId());
            payload.getExpectedRows().getFirst().setEmployeeUpdateTime(candidate.getEmployeeUpdateTime());
            payload.getExpectedRows().getFirst().setCnProfileUpdateTime(candidate.getCnProfileUpdateTime());
        }
        payload.getResolutions().add(resolution);
        assertTrue(service.commitImport(file, "ROSTER_GENERAL", 12L, payload).isSuccess());
        assertEquals(bind ? 1L : 2L, employeeMapper.selectCount());
        assertEquals(bind ? "NEW" : "OLD", employeeMapper.selectById(employee.getId()).getPassportNo());
    }

    @Test
    void cnpcImportValidatesEachDistinctAttributeOncePerRequest() throws Exception {
        List<Map<String, String>> rows = new ArrayList<>();
        List<String> attributes = List.of("CNPC", "NON_CNPC", "CENTRAL_SOE");
        for (int i = 0; i < 300; i++) {
            var row = cn("员工" + i, "P" + i);
            row.put(CN.get(0), attributes.get(i % 3));
            row.put(CN.get(1), "Enterprise");
            rows.add(row);
        }
        var file = file(CN, 6, rows);
        var preview = service.previewImport(file, "CNPC_CN_REPORT", 12L);
        assertTrue(preview.getRows().stream().allMatch(row -> "CREATE".equals(row.getStatus())));
        for (String attribute : attributes) {
            verify(dictDataApi, times(1)).validateDictDataList("personnel_cn_attribute", List.of(attribute));
        }
        clearInvocations(dictDataApi);
        var result = service.commitImport(file, "CNPC_CN_REPORT", 12L, payload(preview));
        assertTrue(result.isSuccess());
        assertEquals(300, result.getCreated());
        for (String attribute : attributes) {
            verify(dictDataApi, times(1)).validateDictDataList("personnel_cn_attribute", List.of(attribute));
        }
    }

    @Test
    void cachedAttributeFailuresAndProfileFieldChecksKeepEachRowsOwnResult() throws Exception {
        var valid = cn("Valid", "P1");
        var disabled = cn("Disabled", "P2");
        disabled.put(CN.get(0), "NON_CNPC");
        disabled.put(CN.get(1), "Enterprise");
        var missingEnterprise = cn("Missing enterprise", "P3");
        missingEnterprise.put(CN.get(0), "CENTRAL_SOE");
        var missingCamp = cn("Missing camp", "P4");
        missingCamp.put("*人员是否在项目所在国家", "是");
        var enabled = cn("Enabled", "P5");
        enabled.put(CN.get(0), "CENTRAL_SOE");
        enabled.put(CN.get(1), "Enterprise");
        var alsoDisabled = new HashMap<>(disabled);
        alsoDisabled.put("*姓名", "Also disabled");
        alsoDisabled.put("*护照号码", "P6");
        var file = file(CN, 6, List.of(valid, disabled, missingEnterprise, missingCamp, enabled, alsoDisabled));
        doThrow(new ServiceException(cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DICT_DATA_NOT_ENABLE))
                .when(dictDataApi).validateDictDataList("personnel_cn_attribute", List.of("NON_CNPC"));
        var preview = service.previewImport(file, "CNPC_CN_REPORT", 12L);
        assertEquals(List.of("CREATE", "INVALID", "INVALID", "INVALID", "CREATE", "INVALID"),
                preview.getRows().stream().map(PersonnelImportPreviewRespVO.Row::getStatus).toList());
        assertEquals(CN_PROFILE_ATTRIBUTE_INVALID.getMsg(), preview.getRows().get(1).getReason());
        assertEquals(CN_PROFILE_ATTRIBUTE_INVALID.getMsg(), preview.getRows().get(5).getReason());
        assertEquals(CN_PROFILE_ENTERPRISE_NAME_REQUIRED.getMsg(), preview.getRows().get(2).getReason());
        assertEquals(CN_PROFILE_REPORTED_CAMP_REQUIRED.getMsg(), preview.getRows().get(3).getReason());
        for (String attribute : List.of("CNPC", "NON_CNPC", "CENTRAL_SOE")) {
            verify(dictDataApi, times(1)).validateDictDataList("personnel_cn_attribute", List.of(attribute));
        }
        clearInvocations(dictDataApi);
        var result = service.commitImport(file, "CNPC_CN_REPORT", 12L, payload(preview));
        assertFalse(result.isSuccess());
        assertEquals(4, result.getConflicts().size());
        assertEquals(0L, employeeMapper.selectCount());
        for (String attribute : List.of("CNPC", "NON_CNPC", "CENTRAL_SOE")) {
            verify(dictDataApi, times(1)).validateDictDataList("personnel_cn_attribute", List.of(attribute));
        }
        doNothing().when(dictDataApi).validateDictDataList("personnel_cn_attribute", List.of("NON_CNPC"));
        var fresh = service.previewImport(file, "CNPC_CN_REPORT", 12L);
        assertEquals(List.of("CREATE", "CREATE", "INVALID", "INVALID", "CREATE", "CREATE"),
                fresh.getRows().stream().map(PersonnelImportPreviewRespVO.Row::getStatus).toList());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void updateImportBoundsScopeAndDepartmentValidationCallsPerRequest(boolean commit) throws Exception {
        List<Map<String, String>> rows = new ArrayList<>();
        for (int i = 0; i < 401; i++) {
            employee("Employee " + i, "P" + i, "E" + i);
            rows.add(roster("Employee " + i, "P" + i));
        }
        var file = file(ROSTER_1, 1, rows);
        clearInvocations(permissionApi, deptApi);
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertTrue(preview.getRows().stream().allMatch(row -> "UPDATE".equals(row.getStatus())));
        if (commit) {
            clearInvocations(permissionApi, deptApi);
            var result = service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview));
            assertTrue(result.isSuccess());
            assertEquals(401, result.getUpdated());
        }
        assertAll(
                () -> verify(permissionApi, atMost(2)).getDeptDataPermission(7L),
                () -> verify(deptApi, times(1)).validateDeptList(List.of(12L)));
    }

    @Test
    void naturalKeyUpdateDoesNotFetchNameCompanyReviewCandidates() throws Exception {
        employee("Alice", "P1", "E1");
        employee("Alice", "OTHER", "E2");
        var file = file(ROSTER_1, 1, List.of(roster("Alice", "P1")));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertEquals("UPDATE", preview.getRows().getFirst().getStatus());
        var result = service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview));
        assertTrue(result.isSuccess());
        assertEquals(1, result.getUpdated());
        verify(employeeMapper, never()).selectList(argThat(query -> query != null
                && query.getSqlSegment().contains("LOWER(TRIM(company))")));
    }

    @Test
    void departmentValidationRetainsEachRowErrorAndRefreshesBetweenRequests() throws Exception {
        List<String> headers = new ArrayList<>(ROSTER_1);
        headers.add("Department");
        DeptRespDTO disabled = new DeptRespDTO();
        disabled.setId(99L);
        disabled.setName("Disabled");
        DeptRespDTO enabled = new DeptRespDTO();
        enabled.setId(12L);
        enabled.setName("Production");
        when(deptApi.getDeptListByNames(anyCollection()))
                .thenReturn(List.of(enabled, disabled));
        var first = roster("Alice", "P1");
        first.put("Department", "Disabled");
        var second = roster("Bob", "P2");
        second.put("Department", "Disabled");
        var file = file(headers, 1, List.of(first, second, roster("Carol", "P3")));
        doThrow(new ServiceException(123, "department disabled")).when(deptApi).validateDeptList(List.of(99L));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertEquals(List.of("INVALID", "INVALID", "CREATE"),
                preview.getRows().stream().map(PersonnelImportPreviewRespVO.Row::getStatus).toList());
        assertEquals("department disabled", preview.getRows().get(0).getReason());
        assertEquals("department disabled", preview.getRows().get(1).getReason());
        verify(deptApi, times(1)).validateDeptList(List.of(99L));
        verify(deptApi, times(1)).validateDeptList(List.of(12L));
        clearInvocations(deptApi);
        var result = service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview));
        assertFalse(result.isSuccess());
        assertEquals(2, result.getConflicts().size());
        assertEquals(0L, employeeMapper.selectCount());
        verify(deptApi, times(1)).validateDeptList(List.of(99L));
        verify(deptApi, times(1)).validateDeptList(List.of(12L));
        doNothing().when(deptApi).validateDeptList(List.of(99L));
        assertTrue(service.previewImport(file, "ROSTER_GENERAL", 12L).getRows().stream()
                .allMatch(row -> "CREATE".equals(row.getStatus())));
    }

    @Test
    void nullDepartmentScopeDeniesPreviewAndCommit() throws Exception {
        employee("Alice", "P1", "E1");
        var file = file(ROSTER_1, 1, List.of(roster("Alice", "P1")));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(null);
        login();
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(),
                () -> service.previewImport(file, "ROSTER_GENERAL", 12L));
        assertCode(EMPLOYEE_WRITE_ACCESS_DENIED.getCode(),
                () -> service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview)));
    }

    @Test
    void importRejectsRowsOutsideDepartmentScopeAndPreservesTenantFiltering() throws Exception {
        var employee = employee("Alice", "P1", "E1");
        var file = file(ROSTER_1, 1, List.of(roster("Alice", "P1")));
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(Set.of(99L)));
        login();
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertEquals("INVALID", preview.getRows().getFirst().getStatus(), preview.toString());
        assertNull(preview.getRows().getFirst().getEmployeeId());
        assertFalse(service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview)).isSuccess());
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(Set.of(12L)));
        login();
        assertTrue(commit(file, "ROSTER_GENERAL").isSuccess());
        TenantContextHolder.setTenantId(2L);
        assertEquals("CREATE", service.previewImport(file, "ROSTER_GENERAL", 12L).getRows().getFirst().getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Wrong Guess", "Secret Person"})
    void hiddenNaturalMatchNeverRevealsIdentityOrTimestampsAndCannotCommit(String name) throws Exception {
        var hidden = employee("Secret Person", "SECRET1", "SECRET-E1");
        hidden.setDeptId(99L);
        employeeMapper.updateById(hidden);
        var profile = new PersonnelEmployeeCnProfileDO();
        profile.setEmployeeId(hidden.getId());
        profile.setPersonnelAttribute("CNPC");
        profile.setDepartmentName("Hidden department");
        profile.setCnPosition("Engineer");
        profile.setDomesticPhone("13812345678");
        profile.setIsInProjectCountry(false);
        profileMapper.insert(profile);
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO()
                .setDeptIds(Set.of(12L)).setSelf(true));
        when(permissionApi.hasAnyRoles(7L, "personnel_hr")).thenReturn(true);
        login();
        assertNull(employeeMapper.selectById(hidden.getId()));
        var file = file(ROSTER_1, 1, List.of(roster(name, "SECRET1")));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        var row = preview.getRows().getFirst();
        assertAll(
                () -> assertEquals("INVALID", row.getStatus()),
                () -> assertEquals("匹配到无权访问的员工", row.getReason()),
                () -> assertNull(row.getEmployeeId()),
                () -> assertNull(row.getEmployeeUpdateTime()),
                () -> assertNull(row.getCnProfileUpdateTime()),
                () -> assertTrue(row.getCandidates().isEmpty()));
        var request = payload(preview);
        var resolution = new PersonnelImportCommitReqVO.Resolution();
        resolution.setRowIndex(row.getRowIndex());
        resolution.setAction(FORCE_CREATE);
        request.getResolutions().add(resolution);
        var result = service.commitImport(file, "ROSTER_GENERAL", 12L, request);
        assertFalse(result.isSuccess());
        assertEquals("匹配到无权访问的员工", result.getConflicts().getFirst().getReason());
        assertEquals(1L, DataPermissionUtils.executeIgnore(() -> employeeMapper.selectCount()));
    }

    @Test
    void nameConflictCandidatesHideOtherDepartmentsAndForgedBindingIsRefused() throws Exception {
        var hidden = employee("Alice", "HIDDEN", "HIDDEN-E1");
        hidden.setDeptId(99L);
        hidden.setCompany("Company");
        employeeMapper.updateById(hidden);
        when(permissionApi.getDeptDataPermission(7L)).thenReturn(new DeptDataPermissionRespDTO().setDeptIds(Set.of(12L)));
        when(permissionApi.hasAnyRoles(7L, "personnel_hr")).thenReturn(true);
        login();
        var file = file(ROSTER_1, 1, List.of(roster("Alice", "NEW")));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertEquals("CREATE", preview.getRows().getFirst().getStatus());
        assertTrue(preview.getRows().getFirst().getCandidates().isEmpty());
        var visible = employee("Alice", "VISIBLE", "VISIBLE-E1");
        visible.setCompany("Company");
        employeeMapper.updateById(visible);
        preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        var candidates = preview.getRows().getFirst().getCandidates();
        assertEquals(List.of(visible.getId()), candidates.stream().map(PersonnelImportPreviewRespVO.Candidate::getEmployeeId).toList());
        var request = payload(preview);
        var resolution = new PersonnelImportCommitReqVO.Resolution();
        resolution.setRowIndex(2);
        resolution.setAction(BIND_EMPLOYEE);
        resolution.setTargetEmployeeId(hidden.getId());
        request.getResolutions().add(resolution);
        request.getExpectedRows().getFirst().setEmployeeId(hidden.getId());
        request.getExpectedRows().getFirst().setEmployeeUpdateTime(hidden.getUpdateTime().toString());
        var result = service.commitImport(file, "ROSTER_GENERAL", 12L, request);
        assertFalse(result.isSuccess());
        assertEquals("匹配到无权访问的员工", result.getConflicts().getFirst().getReason());
    }

    @Test
    void explicitSkipResolvesConflictWithoutWriting() throws Exception {
        employee("Alice", "OLD", "E1");
        var file = file(ROSTER_1, 1, List.of(roster("Alice", "NEW")));
        var payload = payload(service.previewImport(file, "ROSTER_GENERAL", 12L));
        var resolution = new PersonnelImportCommitReqVO.Resolution();
        resolution.setRowIndex(2);
        resolution.setAction(SKIP);
        payload.getResolutions().add(resolution);
        var result = service.commitImport(file, "ROSTER_GENERAL", 12L, payload);
        assertTrue(result.isSuccess());
        assertEquals(1, result.getSkipped());
        assertEquals(1L, employeeMapper.selectCount());
    }

    @Test
    void bindCannotChangeLockedIdentityAndRejectsMultipleRowsForOneTarget() throws Exception {
        var employee = employee("Alice", "OLD", "E1");
        employee.setCompany("Company");
        employee.setBloodType("A");
        employeeMapper.updateById(employee);
        List<String> headers = new ArrayList<>(ROSTER_1);
        headers.add("Blood Type");
        var mismatchRow = roster("Alice", "NEW");
        mismatchRow.put("Blood Type", "B");
        var caseFile = file(headers, 1, List.of(mismatchRow));
        var casePreview = service.previewImport(caseFile, "ROSTER_GENERAL", 12L);
        var casePayload = payload(casePreview);
        bind(casePayload, casePreview.getRows().getFirst());
        var locked = service.commitImport(caseFile, "ROSTER_GENERAL", 12L, casePayload);
        assertFalse(locked.isSuccess());
        assertEquals(IMPORT_IDENTITY_LOCKED.getMsg(), locked.getConflicts().getFirst().getReason());
        var file = file(ROSTER_1, 1, List.of(roster("Alice", "P2"), roster("Alice", "P3")));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        assertTrue(preview.getRows().stream().allMatch(row -> "CONFLICT_NEED_REVIEW".equals(row.getStatus())));
        var payload = payload(preview);
        preview.getRows().forEach(row -> bind(payload, row));
        var multiBind = service.commitImport(file, "ROSTER_GENERAL", 12L, payload);
        assertFalse(multiBind.isSuccess());
        assertEquals("多行绑定同一员工", multiBind.getConflicts().getFirst().getReason());
        assertFalse(service.commitImport(file, "ROSTER_GENERAL", 12L, payload).isSuccess());
        assertEquals("OLD", employeeMapper.selectById(employee.getId()).getPassportNo());
    }

    @Test
    void cnImportClearsNullableProfileFieldsWithoutChangingId() throws Exception {
        var data = cn("张三", "CN1");
        List<String> optionalHeaders = List.of(CN.get(1), CN.get(11), CN.get(12), CN.get(13),
                CN.get(16), CN.get(17), CN.get(18), CN.get(20), CN.get(21));
        optionalHeaders.forEach(header -> data.put(header, "Previously filled"));
        data.put("出国日期", "2026-01-02");
        assertTrue(commit(file(CN, 6, List.of(data)), "CNPC_CN_REPORT").isSuccess());
        var before = profileMapper.selectList().getFirst();
        assertEquals("Previously filled", before.getEnterpriseName());
        assertEquals(LocalDate.of(2026, 1, 2), before.getDepartureAbroadDate());
        optionalHeaders.forEach(data::remove);
        data.remove("出国日期");
        assertTrue(commit(file(CN, 6, List.of(data)), "CNPC_CN_REPORT").isSuccess());
        var after = profileMapper.selectList().getFirst();
        assertEquals(before.getId(), after.getId());
        assertAll(
                () -> assertNull(after.getEnterpriseName()),
                () -> assertNull(after.getReportedCampName()),
                () -> assertNull(after.getHostCountryRegion()),
                () -> assertNull(after.getHostCountryCity()),
                () -> assertNull(after.getDomesticProvince()),
                () -> assertNull(after.getDomesticAddress()),
                () -> assertNull(after.getHrAffiliatedUnit()),
                () -> assertNull(after.getRotationCycle()),
                () -> assertNull(after.getDepartureAbroadDate()),
                () -> assertNull(after.getRemarks()));
    }

    @Test
    void timestampStringsSurviveJsonRoundTripAndProfileUpsertKeepsId() throws Exception {
        var file = file(CN, 6, List.of(cn("张三", "CN1")));
        assertTrue(commit(file, "CNPC_CN_REPORT").isSuccess());
        var employee = employeeMapper.selectList().getFirst();
        var profile = profileMapper.selectList().getFirst();
        LocalDateTime precise = LocalDateTime.of(2026, 1, 2, 3, 4, 5, 123456000);
        employeeMapper.update(null, new UpdateWrapper<PersonnelEmployeeDO>().eq("id", employee.getId()).set("update_time", precise));
        profileMapper.update(null, new UpdateWrapper<PersonnelEmployeeCnProfileDO>().eq("id", profile.getId()).set("update_time", precise));
        var preview = service.previewImport(file, "CNPC_CN_REPORT", 12L);
        assertEquals(precise.toString(), preview.getRows().getFirst().getEmployeeUpdateTime());
        var original = payload(preview);
        var json = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(original);
        var roundTripped = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(json, PersonnelImportCommitReqVO.class);
        assertTrue(service.commitImport(file, "CNPC_CN_REPORT", 12L, roundTripped).isSuccess());
        assertEquals(profile.getId(), profileMapper.selectList().getFirst().getId());
    }

    private void bind(PersonnelImportCommitReqVO payload, PersonnelImportPreviewRespVO.Row row) {
        var candidate = row.getCandidates().getFirst();
        var expected = payload.getExpectedRows().stream().filter(e -> e.getRowIndex().equals(row.getRowIndex())).findFirst().orElseThrow();
        expected.setEmployeeId(candidate.getEmployeeId());
        expected.setEmployeeUpdateTime(candidate.getEmployeeUpdateTime());
        expected.setCnProfileUpdateTime(candidate.getCnProfileUpdateTime());
        var resolution = new PersonnelImportCommitReqVO.Resolution();
        resolution.setRowIndex(row.getRowIndex());
        resolution.setAction(BIND_EMPLOYEE);
        resolution.setTargetEmployeeId(candidate.getEmployeeId());
        payload.getResolutions().add(resolution);
    }

    @Test
    void changedFileAndCreateToUpdateDriftAreRejected() throws Exception {
        var file = file(ROSTER_1, 1, List.of(roster("Alice", "P1")));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        var changed = file(ROSTER_1, 1, List.of(roster("Alice", "P2")));
        assertFalse(service.commitImport(changed, "ROSTER_GENERAL", 12L, payload(preview)).isSuccess());
        employee("Alice", "P1", "E1");
        assertFalse(service.commitImport(file, "ROSTER_GENERAL", 12L, payload(preview)).isSuccess());
        assertEquals(1L, employeeMapper.selectCount());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void updateAndBindPreserveDepartmentWhenFileHasNoMatchingDepartment(boolean bindRow) throws Exception {
        var employee = employee("Alice", "OLD", "E1");
        employee.setCompany("Company");
        employee.setUserId(92L);
        employeeMapper.updateById(employee);
        var data = roster("Alice", bindRow ? "NEW" : "OLD");
        List<String> headers = new ArrayList<>(ROSTER_1);
        if (bindRow) {
            headers.add("Department");
            data.put("Department", "Unknown");
        }
        var file = file(headers, 1, List.of(data));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 13L);
        var payload = payload(preview);
        if (bindRow) {
            bind(payload, preview.getRows().getFirst());
        }
        assertTrue(service.commitImport(file, "ROSTER_GENERAL", 13L, payload).isSuccess());
        assertEquals(12L, employeeMapper.selectById(employee.getId()).getDeptId());
        verifyNoInteractions(adminUserApi);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void updateAndBindSyncExplicitDepartmentChangesToBoundAccount(boolean bindRow) throws Exception {
        var employee = employee("Alice", "OLD", "E1");
        employee.setCompany("Company");
        employee.setUserId(92L);
        employeeMapper.updateById(employee);
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(13L);
        dept.setName("New department");
        when(deptApi.getDeptListByNames(anyCollection()))
                .thenReturn(List.of(dept));
        List<String> headers = new ArrayList<>(ROSTER_1);
        headers.add("Department");
        var data = roster("Alice", bindRow ? "NEW" : "OLD");
        data.put("Department", "New department");
        var file = file(headers, 1, List.of(data));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);
        var payload = payload(preview);
        if (bindRow) {
            bind(payload, preview.getRows().getFirst());
        }
        assertTrue(service.commitImport(file, "ROSTER_GENERAL", 12L, payload).isSuccess());
        assertEquals(13L, employeeMapper.selectById(employee.getId()).getDeptId());
        verify(adminUserApi).syncUserDeptAndSex(argThat(dto -> dto.getUserId().equals(92L)
                && dto.getDeptId().equals(13L) && dto.getSex() == null));
    }

    @Test
    void existingCnEmployeeCanBeEnrichedWithoutResolvedOrDefaultDepartment() throws Exception {
        var original = file(CN, 6, List.of(cn("张三", "CN1")));
        assertTrue(commit(original, "CNPC_CN_REPORT").isSuccess());
        var employee = employeeMapper.selectList().getFirst();
        var data = cn("张三", "CN1");
        data.put("*部门名称", "RenamedDept");
        data.put("备注", "enriched");
        var file = file(CN, 6, List.of(data));
        var preview = service.previewImport(file, "CNPC_CN_REPORT", null);
        assertEquals("UPDATE", preview.getRows().getFirst().getStatus());
        assertTrue(service.commitImport(file, "CNPC_CN_REPORT", null, payload(preview)).isSuccess());
        assertEquals(12L, employeeMapper.selectById(employee.getId()).getDeptId());
        assertEquals("enriched", profileMapper.selectList().getFirst().getRemarks());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void cnImportEnrichesUnknownSexFromRosterAndSyncsBoundAccount(boolean bindRow) throws Exception {
        var roster = roster("Alice", "OLD");
        roster.put("Chinese Name", "张三");
        roster.put("Nationality", "Chinese");
        roster.put("China I.D. No.", "110105199001010010");
        roster.remove("Company");
        assertTrue(commit(file(ROSTER_1, 1, List.of(roster)), "ROSTER_GENERAL").isSuccess());
        var employee = employeeMapper.selectList().getFirst();
        assertEquals(0, employee.getSex());
        employee.setUserId(92L);
        employeeMapper.updateById(employee);
        var data = cn("张三", bindRow ? "NEW" : "OLD");
        data.put("出生年月", "1990-01");
        var file = file(CN, 6, List.of(data));
        var preview = service.previewImport(file, "CNPC_CN_REPORT", 12L);
        assertEquals(bindRow ? "CONFLICT_NEED_REVIEW" : "UPDATE", preview.getRows().getFirst().getStatus());
        var payload = payload(preview);
        if (bindRow) {
            var target = employeeMapper.selectById(employee.getId());
            payload.getExpectedRows().getFirst().setEmployeeId(target.getId());
            payload.getExpectedRows().getFirst().setEmployeeUpdateTime(target.getUpdateTime().toString());
            var resolution = new PersonnelImportCommitReqVO.Resolution();
            resolution.setRowIndex(preview.getRows().getFirst().getRowIndex());
            resolution.setAction(BIND_EMPLOYEE);
            resolution.setTargetEmployeeId(target.getId());
            payload.getResolutions().add(resolution);
        }
        var result = service.commitImport(file, "CNPC_CN_REPORT", 12L, payload);
        assertTrue(result.isSuccess());
        assertEquals(0, result.getSkipped());
        var after = employeeMapper.selectById(employee.getId());
        assertEquals(1, after.getSex());
        assertEquals(LocalDate.of(1990, 1, 1), after.getBirthDate());
        assertEquals(1L, profileMapper.selectCount());
        verify(adminUserApi).syncUserDeptAndSex(argThat(dto -> dto.getUserId().equals(92L)
                && dto.getSex().equals(1)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"truncated", "text", "empty", "noRows", "template", "null"})
    void invalidFilesUseDedicatedErrorInPreviewAndCommit(String kind) throws Exception {
        var valid = file(ROSTER_1, 1, List.of(roster("Alice", "P1")));
        MockMultipartFile file = switch (kind) {
            case "truncated" -> new MockMultipartFile("file", "broken.xlsx", "application/octet-stream",
                    Arrays.copyOf(valid.getBytes(), valid.getBytes().length / 2));
            case "text" -> new MockMultipartFile("file", "bad.xlsx", "application/octet-stream", new byte[]{1, 2, 3});
            case "empty" -> new MockMultipartFile("file", new byte[0]);
            case "noRows" -> file(ROSTER_1, 1, List.of());
            case "null" -> null;
            default -> valid;
        };
        String template = "template".equals(kind) ? "UNKNOWN" : "ROSTER_GENERAL";
        var payload = payload(service.previewImport(valid, "ROSTER_GENERAL", 12L));
        assertAll(
                () -> assertCode(1_055_115_006, () -> service.previewImport(file, template, 12L)),
                () -> assertCode(1_055_115_006, () -> service.commitImport(file, template, 12L, payload)));
        assertEquals(0L, employeeMapper.selectCount());
    }

    private PersonnelImportCommitRespVO commit(MockMultipartFile file, String type) throws Exception {
        return service.commitImport(file, type, 12L, payload(service.previewImport(file, type, 12L)));
    }

    private PersonnelImportCommitReqVO payload(PersonnelImportPreviewRespVO preview) {
        var payload = new PersonnelImportCommitReqVO();
        payload.setFileSha256(preview.getFileSha256());
        payload.setExpectedRows(preview.getRows().stream().map(row -> {
            var expected = new PersonnelImportCommitReqVO.ExpectedRow();
            expected.setRowIndex(row.getRowIndex());
            expected.setStatus(row.getStatus());
            expected.setEmployeeId(row.getEmployeeId());
            expected.setEmployeeUpdateTime(row.getEmployeeUpdateTime());
            expected.setCnProfileUpdateTime(row.getCnProfileUpdateTime());
            return expected;
        }).toList());
        return payload;
    }

    private Map<String, String> roster(String name, String passport) {
        Map<String, String> row = new HashMap<>();
        row.put("English Name", name);
        row.put("Nationality", "Nigerien");
        row.put("Passport No.", passport);
        row.put("Company", "Company");
        return row;
    }

    private Map<String, String> cn(String name, String passport) {
        Map<String, String> row = new HashMap<>();
        row.put(CN.get(0), "中石油");
        row.put("*姓名", name);
        row.put("*血型", "O");
        row.put("*性别", "男");
        row.put("*年龄", "not a valid age");
        row.put("*护照号码", passport);
        row.put("*人员是否在项目所在国家", "否");
        row.put("*国内手机号", "13812345678");
        row.put("*部门名称", "Production");
        row.put("*职位", "Engineer");
        row.put("备注", "clean remark");
        return row;
    }

    private MockMultipartFile file(List<String> headers, int headerRow, List<? extends Map<String, ?>> rows) throws Exception {
        try (var workbook = new XSSFWorkbook(); var bytes = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Sheet1");
            var header = sheet.createRow(headerRow - 1);
            for (int i = 0; i < headers.size(); i++) {
                header.createCell(i).setCellValue(headers.get(i));
            }
            for (int r = 0; r < rows.size(); r++) {
                var row = sheet.createRow(headerRow + r);
                for (int c = 0; c < headers.size(); c++) {
                    Object value = headers == CN && c >= 22 ? "DIRTY" : rows.get(r).get(headers.get(c));
                    if (value instanceof Number number) {
                        row.createCell(c).setCellValue(number.doubleValue());
                    } else if (value != null) {
                        row.createCell(c).setCellValue(value.toString());
                    }
                }
            }
            workbook.write(bytes);
            return new MockMultipartFile("file", "personnel.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes.toByteArray());
        }
    }

    @Test
    void threeTupleDuplicateMatchesChineseAndForeignWithoutCompany() throws Exception {
        var cnExisting = new PersonnelEmployeeDO().setDeptId(12L).setChineseName("李强")
                .setEnglishName("Li Qiang").setNationality("Chinese");
        var neExisting = new PersonnelEmployeeDO().setDeptId(12L)
                .setEnglishName("Moussa Abdou").setNationality("Nigerien");
        DataPermissionUtils.executeIgnore(() -> {
            employeeMapper.insert(cnExisting);
            employeeMapper.insert(neExisting);
        });
        var cnRow = new LinkedHashMap<String, String>();
        cnRow.put("Chinese Name", "李强");
        cnRow.put("English Name", "Li Qiang");
        cnRow.put("Nationality", "中国 (Chinese)");
        cnRow.put("China I.D. No.", "110101199001011237");
        cnRow.put("Position", "Supervisor");
        var neRow = new LinkedHashMap<String, String>();
        neRow.put("English Name", "moussa   abdou");
        neRow.put("Nationality", "Nigérien");
        neRow.put("Position", "Operator");

        var file = file(ROSTER_1, 1, List.of(cnRow, neRow));
        var preview = service.previewImport(file, "ROSTER_GENERAL", 12L);

        assertEquals(2, preview.getRows().size());
        assertEquals("CONFLICT_NEED_REVIEW", preview.getRows().get(0).getStatus());
        assertEquals(List.of(cnExisting.getId()), preview.getRows().get(0).getCandidates().stream()
                .map(PersonnelImportPreviewRespVO.Candidate::getEmployeeId).toList());
        assertEquals("CONFLICT_NEED_REVIEW", preview.getRows().get(1).getStatus());
        assertEquals(List.of(neExisting.getId()), preview.getRows().get(1).getCandidates().stream()
                .map(PersonnelImportPreviewRespVO.Candidate::getEmployeeId).toList());

        var req = payload(preview);
        var bindRes = new PersonnelImportCommitReqVO.Resolution();
        bindRes.setRowIndex(2);
        bindRes.setAction(BIND_EMPLOYEE);
        bindRes.setTargetEmployeeId(cnExisting.getId());
        req.getExpectedRows().get(0).setEmployeeId(cnExisting.getId());
        req.getExpectedRows().get(0).setEmployeeUpdateTime(preview.getRows().get(0).getCandidates().getFirst().getEmployeeUpdateTime());
        var neBindRes = new PersonnelImportCommitReqVO.Resolution();
        neBindRes.setRowIndex(3);
        neBindRes.setAction(BIND_EMPLOYEE);
        neBindRes.setTargetEmployeeId(neExisting.getId());
        req.getExpectedRows().get(1).setEmployeeId(neExisting.getId());
        req.getExpectedRows().get(1).setEmployeeUpdateTime(preview.getRows().get(1).getCandidates().getFirst().getEmployeeUpdateTime());
        req.getResolutions().addAll(List.of(bindRes, neBindRes));

        var committed = service.commitImport(file, "ROSTER_GENERAL", 12L, req);
        assertTrue(committed.isSuccess(), committed.toString());
        assertEquals(2, committed.getUpdated());
        assertEquals("Supervisor", employeeMapper.selectById(cnExisting.getId()).getPosition());
        assertEquals("Operator", employeeMapper.selectById(neExisting.getId()).getPosition());
        // Preserves canonical DB spelling when binding case/whitespace variant
        assertEquals("Moussa Abdou", employeeMapper.selectById(neExisting.getId()).getEnglishName());
    }

    @Test
    void commitBlocksInvalidEvenWithSkipAndRejectsForgedBindOnCreate() throws Exception {
        var validRow = roster("Valid One", "P1");
        var badRow = roster("Bad Sex", "P2");
        List<String> headers = new ArrayList<>(ROSTER_1);
        headers.add("性别");
        badRow.put("性别", "INVALID_SEX");
        var badFile = file(headers, 1, List.of(validRow, badRow));
        var badPreview = service.previewImport(badFile, "ROSTER_GENERAL", 12L);
        assertEquals("INVALID", badPreview.getRows().get(1).getStatus());
        assertEquals("Bad Sex", badPreview.getRows().get(1).getEnglishName());

        var skipInvalidReq = payload(badPreview);
        var skipRes = new PersonnelImportCommitReqVO.Resolution();
        skipRes.setRowIndex(3);
        skipRes.setAction(SKIP);
        skipInvalidReq.getResolutions().add(skipRes);
        var blocked = service.commitImport(badFile, "ROSTER_GENERAL", 12L, skipInvalidReq);
        assertFalse(blocked.isSuccess());
        assertEquals(0L, employeeMapper.selectCount());

        var existing = employee("Target", "P99", "E99");
        var createFile = file(ROSTER_1, 1, List.of(roster("Brand New", "P88")));
        var createPreview = service.previewImport(createFile, "ROSTER_GENERAL", 12L);
        var forgedReq = payload(createPreview);
        var forgedRes = new PersonnelImportCommitReqVO.Resolution();
        forgedRes.setRowIndex(2);
        forgedRes.setAction(BIND_EMPLOYEE);
        forgedRes.setTargetEmployeeId(existing.getId());
        forgedReq.getResolutions().add(forgedRes);
        assertFalse(service.commitImport(createFile, "ROSTER_GENERAL", 12L, forgedReq).isSuccess());
        assertEquals(1L, employeeMapper.selectCount());
    }

    @Test
    void updateRowCanBeExplicitlySkippedAndInFileTriplesAndCrossTemplateAreCaught() throws Exception {
        var existing = employee("Alice", "P1", "E1");
        var updateFile = file(ROSTER_1, 1, List.of(roster("Alice", "P1")));
        var updatePreview = service.previewImport(updateFile, "ROSTER_GENERAL", 12L);
        assertEquals("UPDATE", updatePreview.getRows().getFirst().getStatus());
        var skipReq = payload(updatePreview);
        var skip = new PersonnelImportCommitReqVO.Resolution();
        skip.setRowIndex(2);
        skip.setAction(SKIP);
        skipReq.getResolutions().add(skip);
        var skipResult = service.commitImport(updateFile, "ROSTER_GENERAL", 12L, skipReq);
        assertTrue(skipResult.isSuccess());
        assertEquals(1, skipResult.getSkipped());
        assertEquals(0, skipResult.getUpdated());

        // Cross-template: CNPC_CN_REPORT (no englishName) vs ROSTER_GENERAL (with englishName) + legacy DB nationality
        var cnLegacy = new PersonnelEmployeeDO().setDeptId(12L).setChineseName("王强").setNationality("中国");
        DataPermissionUtils.executeIgnore(() -> employeeMapper.insert(cnLegacy));
        var rosterRow = new LinkedHashMap<String, String>();
        rosterRow.put("Chinese Name", "王强");
        rosterRow.put("English Name", "Wang Qiang");
        rosterRow.put("Nationality", "Chinese");
        rosterRow.put("China I.D. No.", "110101199001011237");
        var crossPreview = service.previewImport(file(ROSTER_1, 1, List.of(rosterRow)), "ROSTER_GENERAL", 12L);
        assertEquals("CONFLICT_NEED_REVIEW", crossPreview.getRows().getFirst().getStatus());
        assertEquals(List.of(cnLegacy.getId()), crossPreview.getRows().getFirst().getCandidates().stream()
                .map(PersonnelImportPreviewRespVO.Candidate::getEmployeeId).toList());

        // In-file 3-tuple duplicate without natural keys marks both rows INVALID
        var dup1 = new LinkedHashMap<String, String>();
        dup1.put("English Name", "Same Person");
        dup1.put("Nationality", "Nigerien");
        var dup2 = new LinkedHashMap<String, String>();
        dup2.put("English Name", "same   person");
        dup2.put("Nationality", "Nigérien");
        var dupPreview = service.previewImport(file(ROSTER_1, 1, List.of(dup1, dup2)), "ROSTER_GENERAL", 12L);
        assertEquals("INVALID", dupPreview.getRows().get(0).getStatus());
        assertEquals("INVALID", dupPreview.getRows().get(1).getStatus());

        // Chinese-only headers with * required markers + bloodType + bilingual nationality + new duty status + China ID
        List<String> cnHeaders = List.of("*所属部门", "*中文姓名", "*英文姓名", "*国籍", "中国身份证号", "性别", "出生日期", "血型", "排班状态");
        var cnOnlyRow = new LinkedHashMap<String, String>();
        cnOnlyRow.put("*所属部门", "Production");
        cnOnlyRow.put("*中文姓名", "赵六");
        cnOnlyRow.put("*英文姓名", "Zhao Liu");
        cnOnlyRow.put("*国籍", "中国 (Chinese)");
        cnOnlyRow.put("中国身份证号", "11010519491231002X");
        cnOnlyRow.put("性别", "女");
        cnOnlyRow.put("出生日期", "1992-08-09 00:00:00");
        cnOnlyRow.put("血型", "AB型");
        cnOnlyRow.put("排班状态", "在岗(OnDuty)");
        var cnOnlyPreview = service.previewImport(file(cnHeaders, 1, List.of(cnOnlyRow)), "ROSTER_GENERAL", null);
        assertEquals("CREATE", cnOnlyPreview.getRows().getFirst().getStatus());
        assertTrue(service.commitImport(file(cnHeaders, 1, List.of(cnOnlyRow)), "ROSTER_GENERAL", null, payload(cnOnlyPreview)).isSuccess());
        var savedCn = employeeMapper.selectList().stream().filter(e -> "赵六".equals(e.getChineseName())).findFirst().orElseThrow();
        assertEquals(2, savedCn.getSex());
        assertEquals(LocalDate.of(1992, 8, 9), savedCn.getBirthDate());
        assertEquals("AB", savedCn.getBloodType());
        assertEquals("ON_DUTY_DAY", savedCn.getDutyStatus());
        assertEquals(existing.getId(), employeeMapper.selectById(existing.getId()).getId());

        // Missing China ID for Chinese employee is strictly rejected as INVALID
        var cnMissingId = new LinkedHashMap<String, String>(cnOnlyRow);
        cnMissingId.put("*中文姓名", "无证人员");
        cnMissingId.put("*英文姓名", "No Id");
        cnMissingId.put("中国身份证号", "");
        var missingIdPreview = service.previewImport(file(cnHeaders, 1, List.of(cnMissingId)), "ROSTER_GENERAL", null);
        assertEquals("INVALID", missingIdPreview.getRows().getFirst().getStatus());
        assertTrue(missingIdPreview.getRows().getFirst().getReason().contains("中国身份证号"));
    }

    @Test
    void homonymsWithDistinctKeysSlashDeptInvalidBloodTypeCreateSkipAndNonCandidateBind() throws Exception {
        // Two homonyms with distinct passports & China IDs succeed in one file
        var hom1 = roster("Same Name", "PASS1");
        hom1.put("Chinese Name", "张伟");
        hom1.put("Nationality", "Chinese");
        hom1.put("China I.D. No.", "110101199001011237");
        var hom2 = roster("Same Name", "PASS2");
        hom2.put("Chinese Name", "张伟");
        hom2.put("Nationality", "Chinese");
        hom2.put("China I.D. No.", "11010519491231002X");
        var homFile = file(ROSTER_1, 1, List.of(hom1, hom2));
        var homPreview = service.previewImport(homFile, "ROSTER_GENERAL", 12L);
        assertTrue(homPreview.getRows().stream().allMatch(r -> "CREATE".equals(r.getStatus())));
        assertTrue(service.commitImport(homFile, "ROSTER_GENERAL", 12L, payload(homPreview)).isSuccess());

        // Slash-only department placeholder falls back cleanly to defaultDeptId without throwing
        List<String> deptHeaders = new ArrayList<>(ROSTER_1);
        deptHeaders.addAll(List.of("Department", "Blood Type"));
        var slashRow = roster("Slash Dept", "PASS3");
        slashRow.put("Department", "///");
        slashRow.put("Blood Type", "A+");
        var slashFile = file(deptHeaders, 1, List.of(slashRow));
        var slashPreview = service.previewImport(slashFile, "ROSTER_GENERAL", 12L);
        assertEquals("CREATE", slashPreview.getRows().getFirst().getStatus());

        // Invalid blood type is rejected as INVALID
        var badBlood = roster("Bad Blood", "PASS4");
        badBlood.put("Blood Type", "C型");
        var badBloodPreview = service.previewImport(file(deptHeaders, 1, List.of(badBlood)), "ROSTER_GENERAL", 12L);
        assertEquals("INVALID", badBloodPreview.getRows().getFirst().getStatus());

        // SKIP on a CREATE row is rejected
        var skipCreateReq = payload(slashPreview);
        var skipCreate = new PersonnelImportCommitReqVO.Resolution();
        skipCreate.setRowIndex(2);
        skipCreate.setAction(SKIP);
        skipCreateReq.getResolutions().add(skipCreate);
        assertFalse(service.commitImport(slashFile, "ROSTER_GENERAL", 12L, skipCreateReq).isSuccess());

        // BIND_EMPLOYEE on CONFLICT_NEED_REVIEW with an in-scope non-candidate employeeId is rejected
        var unrelated = employee("Unrelated Person", "PASS99", "EMP99");
        var conflictRow = new LinkedHashMap<String, String>();
        conflictRow.put("Chinese Name", "张伟");
        conflictRow.put("English Name", "Same Name");
        conflictRow.put("Nationality", "Chinese");
        conflictRow.put("China I.D. No.", "110105199001010010");
        var conflictFile = file(ROSTER_1, 1, List.of(conflictRow));
        var conflictPreview = service.previewImport(conflictFile, "ROSTER_GENERAL", 12L);
        assertEquals("CONFLICT_NEED_REVIEW", conflictPreview.getRows().getFirst().getStatus());
        var badBindReq = payload(conflictPreview);
        var badBind = new PersonnelImportCommitReqVO.Resolution();
        badBind.setRowIndex(2);
        badBind.setAction(BIND_EMPLOYEE);
        badBind.setTargetEmployeeId(unrelated.getId());
        badBindReq.getExpectedRows().getFirst().setEmployeeId(unrelated.getId());
        badBindReq.getExpectedRows().getFirst().setEmployeeUpdateTime(unrelated.getUpdateTime().toString());
        badBindReq.getResolutions().add(badBind);
        assertFalse(service.commitImport(conflictFile, "ROSTER_GENERAL", 12L, badBindReq).isSuccess());
    }

    @Test
    void standardHeadersPopulatePreviewSummaryAndExtraColumns() throws Exception {
        List<String> headers = new ArrayList<>(ROSTER_1);
        headers.addAll(List.of("Department", "Employee No.", "Sex", "Birth Date", "Blood Type", "Email"));
        var row = roster("Li Ming", "P99");
        row.put("Department", "Production");
        row.put("Employee No.", "EMP-99");
        row.put("Chinese Name", "李明");
        row.put("Nationality", "Chine");
        row.put("China I.D. No.", "110101199001011237");
        row.put("Sex", "男");
        row.put("Birth Date", "1990-05-15");
        row.put("Blood Type", "O型");
        row.put("Email", "liming@example.com");

        var file = file(headers, 1, List.of(row));
        var preview = service.previewImport(file, "ROSTER_GENERAL", null);
        var previewRow = preview.getRows().getFirst();
        assertEquals("CREATE", previewRow.getStatus());
        assertEquals("EMP99", previewRow.getEmployeeNo());
        assertEquals("李明", previewRow.getChineseName());
        assertEquals("Li Ming", previewRow.getEnglishName());
        assertEquals("Chinese", previewRow.getNationality());
        assertEquals("Production", previewRow.getDeptName());

        assertTrue(service.commitImport(file, "ROSTER_GENERAL", null, payload(preview)).isSuccess());
        var saved = employeeMapper.selectList().getFirst();
        assertEquals(1, saved.getSex());
        assertEquals(LocalDate.of(1990, 5, 15), saved.getBirthDate());
        assertEquals("O", saved.getBloodType());
        assertEquals("liming@example.com", saved.getEmail());
    }

    private PersonnelEmployeeDO employee(String name, String passport, String number) {
        PersonnelEmployeeDO employee = new PersonnelEmployeeDO();
        employee.setDeptId(12L);
        employee.setEnglishName(name);
        employee.setNationality("Nigerien");
        employee.setPassportNo(passport);
        employee.setEmployeeNo(number);
        DataPermissionUtils.executeIgnore(() -> employeeMapper.insert(employee));
        return employee;
    }

    private void login() {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue()), new MockHttpServletRequest());
    }

    private void assertCode(Integer code, org.junit.jupiter.api.function.Executable action) {
        assertEquals(code, assertThrows(ServiceException.class, action).getCode());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class PermissionTestConfiguration {
        @Bean @Lazy(false)
        TenantLineInnerInterceptor tenantInterceptor(MybatisPlusInterceptor interceptor) {
            var inner = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }
        @Bean @Lazy(false)
        DataPermissionRuleHandler permissionHandler(MybatisPlusInterceptor interceptor, PersonnelScopeResolver scopeResolver) {
            var handler = new DataPermissionRuleHandler(new DataPermissionRuleFactoryImpl(List.of(new PersonnelDataPermissionRule(scopeResolver))));
            MyBatisUtils.addInterceptor(interceptor, new DataPermissionInterceptor(handler), 0);
            return handler;
        }
    }
}
