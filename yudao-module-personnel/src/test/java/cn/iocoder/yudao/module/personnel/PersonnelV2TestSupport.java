package cn.iocoder.yudao.module.personnel;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.transfer.PersonnelTransferDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.transfer.PersonnelTransferMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.archive.PersonnelDailyArchiveMapper;
import cn.iocoder.yudao.module.personnel.framework.datapermission.PersonnelDataPermissionRule;
import cn.iocoder.yudao.module.personnel.service.employee.*;
import cn.iocoder.yudao.module.personnel.service.excel.*;
import cn.iocoder.yudao.module.personnel.service.security.*;
import cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyService;
import cn.iocoder.yudao.module.personnel.util.PersonnelClock;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.*;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@Import({PersonnelEmployeeServiceImpl.class, PersonnelImportServiceImpl.class, PersonnelAccessGuard.class,
        org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration.class,
        PersonnelV2TestSupport.Configuration.class})
public abstract class PersonnelV2TestSupport extends BaseDbUnitTest {
    @Resource protected PersonnelEmployeeService service;
    @Resource protected PersonnelImportService importService;
    @Resource protected PersonnelEmployeeMapper employeeMapper;
    @Resource protected PersonnelTransferMapper transferMapper;
    @Resource protected PersonnelDailyArchiveMapper archiveMapper;
    @Resource protected JdbcTemplate jdbc;
    @MockitoBean protected PermissionCommonApi permissionApi;
    @MockitoBean protected PersonnelScopeResolver scopeResolver;
    @MockitoBean protected DeptApi deptApi;
    @MockitoBean protected AdminUserApi adminUserApi;
    @MockitoBean protected PersonnelDictTopologyService topologyService;
    @MockitoBean protected PersonnelClock clock;

    protected static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
    // The 100 尼日尔公司 subtree the import resolves department names in (mock seed).
    protected static final List<DeptRespDTO> SUBTREE_DEPTS = List.of(
            new DeptRespDTO().setId(101L).setName("生产部").setParentId(100L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(102L).setName("管道部").setParentId(100L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(118L).setName("营地部").setParentId(100L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(122L).setName("作业部").setParentId(100L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(123L).setName("承包商").setParentId(100L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(103L).setName("管理层").setParentId(101L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(106L).setName("运行路").setParentId(101L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(112L).setName("维护路").setParentId(101L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(120L).setName("电站路").setParentId(101L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(121L).setName("工程师路").setParentId(101L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(124L).setName("生产支持").setParentId(101L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(125L).setName("生产路").setParentId(101L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(126L).setName("厂家技服人员").setParentId(101L).setStatus(CommonStatusEnum.ENABLE.getStatus()),
            new DeptRespDTO().setId(127L).setName("培训路").setParentId(101L).setStatus(CommonStatusEnum.ENABLE.getStatus()));
    // Mock topology: every area accepts the locations the fixtures use; Supervisor defaults to 维护路 112
    // (the seed default) while 运行路/维护路 stay allowed, and Engineer defaults to 运行路 106.
    protected static final PersonnelDictTopologyService.TopologySnapshot TOPOLOGY = new PersonnelDictTopologyService.TopologySnapshot(
            List.of("Goumeri", "Sokor", "Jaouro", "Dibeilla", "Koulele", "Niamey").stream()
                    .map(area -> new PersonnelDictTopologyService.AreaTopology(area,
                            "Niamey".equals(area) ? null : "Dibeilla".equals(area) || "Koulele".equals(area) ? "PLANT_2" : "PLANT_1",
                            List.of("CPF", "Office", "Niamey Office"))).toList(),
            List.of(new PersonnelDictTopologyService.PositionTopology(101L, "Engineer", 106L, List.of(106L, 112L)),
                    new PersonnelDictTopologyService.PositionTopology(101L, "Supervisor", 112L, List.of(106L, 112L))),
            Set.of(106L, 112L),
            SUBTREE_DEPTS.stream().collect(java.util.stream.Collectors.toMap(DeptRespDTO::getId, dept -> dept)),
            List.of(
                    new PersonnelDictTopologyService.CertificateTopology("ELECTRICIAN", "电工证", "Electrician Certificate", 1),
                    new PersonnelDictTopologyService.CertificateTopology("AGT", "气体检测员证 (AGT)", "Authorized Gas Tester (AGT)", 3),
                    new PersonnelDictTopologyService.CertificateTopology("H2S", "硫化氢防护证 (H2S)", "H2S Safety Certificate", 4),
                    new PersonnelDictTopologyService.CertificateTopology("NONE", "无", "None", 12)));

    @BeforeEach
    void initialize() {
        TenantContextHolder.setTenantId(1L);
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(7L).setUserType(UserTypeEnum.ADMIN.getValue()), new MockHttpServletRequest());
        scope(true, Set.of(), Set.of(), false);
        when(permissionApi.hasAnyPermissions(eq(7L), any(String.class))).thenReturn(true);
        when(clock.today()).thenReturn(TODAY);
        when(clock.now()).thenReturn(TODAY.atTime(12, 0));
        when(clock.ageOn(any(), any())).thenAnswer(call -> Period.between(call.getArgument(0), call.getArgument(1)).getYears());
        when(topologyService.getVacationRules()).thenReturn(new PersonnelDictTopologyService.VacationRules(2, 35, 7));
        when(topologyService.loadSnapshot()).thenReturn(TOPOLOGY);
        when(topologyService.derivePlant(anyString())).thenAnswer(call -> switch ((String)call.getArgument(0)) {
            case "Niamey" -> null;
            case "Koulele", "Dibeilla" -> "PLANT_2";
            default -> "PLANT_1";
        });
        when(deptApi.getChildDeptList(anyLong())).thenAnswer(inv ->
                Objects.equals(inv.getArgument(0), 100L) ? SUBTREE_DEPTS : List.of());
        when(deptApi.getParentDeptList(anyLong())).thenReturn(List.of());
        when(deptApi.getDept(anyLong())).thenAnswer(call -> new DeptRespDTO().setId(call.getArgument(0)).setName("管道部").setParentId(100L));
    }

    @AfterEach
    void cleanupContext() {
        TenantContextHolder.clear();
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    protected void scope(boolean admin, Set<Long> departments, Set<String> plants, boolean supervisor) {
        var read = new PersonnelScope.Scope(departments, Set.of(), Set.of(), !admin);
        var write = new PersonnelScope.Scope(departments, plants, Set.of(), !admin);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(read), List.of(write), true, supervisor, admin));
    }

    protected PersonnelEmployeeCreateReqVO request(String number) {
        var req = new PersonnelEmployeeCreateReqVO();
        req.setDeptId(102L);
        req.setEmployeeNo(number);
        req.setChineseName("张三");
        req.setEnglishName("Zhang San");
        req.setSex(1);
        req.setBirthDate(LocalDate.of(1974, 12, 8));
        req.setNationality("Chinese");
        req.setPassportNo("P" + number);
        req.setPhoneNo("12345678");
        req.setEmail("employee@example.com");
        req.setArea("Goumeri");
        req.setWorkLocation("CPF");
        req.setCompany("CPTDC");
        req.setPersonnelType("OWN_DIRECT");
        req.setPosition("Engineer");
        req.setDutyStatus("ON_DUTY_DAY");
        return req;
    }

    protected PersonnelEmployeeDO insert(String number) {
        return employeeMapper.selectById(service.createEmployee(request(number)));
    }

    protected PersonnelTransferDO pending(PersonnelEmployeeDO employee) {
        var row = new PersonnelTransferDO();
        row.setBatchNo("B1"); row.setEmployeeId(employee.getId()); row.setEmployeeNo(employee.getEmployeeNo());
        row.setEmployeeName(employee.getEnglishName()); row.setSourceArea(employee.getArea());
        row.setSourcePlant(employee.getPlant()); row.setSourceWorkLocation(employee.getWorkLocation());
        row.setTargetArea("Niamey"); row.setTargetWorkLocation("Office"); row.setReason("Rotation");
        row.setStatus("PENDING"); row.setInitiatorUserId(7L); row.setCreateTime(clock.now().minusHours(49));
        transferMapper.insert(row);
        return row;
    }

    @TestConfiguration
    public static class Configuration {
        @Bean JdbcTemplate jdbcTemplate(javax.sql.DataSource source) { return new JdbcTemplate(source); }
        @Bean @Lazy(false)
        TenantLineInnerInterceptor tenantInterceptor(MybatisPlusInterceptor interceptor) {
            var inner = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }
        @Bean @Lazy(false)
        DataPermissionRuleHandler permissionHandler(MybatisPlusInterceptor interceptor, PersonnelScopeResolver resolver) {
            var handler = new DataPermissionRuleHandler(new DataPermissionRuleFactoryImpl(List.of(new PersonnelDataPermissionRule(resolver))));
            MyBatisUtils.addInterceptor(interceptor, new DataPermissionInterceptor(handler), 0);
            return handler;
        }
    }
}
