package cn.iocoder.yudao.module.personnel.service.employee;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.transfer.PersonnelTransferMapper;
import cn.iocoder.yudao.module.personnel.enums.EmploymentStatusEnum;
import cn.iocoder.yudao.module.personnel.enums.PersonnelDutyStatusEnum;
import cn.iocoder.yudao.module.personnel.service.excel.PersonnelEmployeeExportUtils;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyService;
import cn.iocoder.yudao.module.personnel.util.PersonnelClock;
import cn.iocoder.yudao.module.personnel.util.PersonnelCodeNormalizeUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.validation.annotation.Validated;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.personnel.enums.LogRecordConstants.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DEPT_NOT_ENABLE;

@Service
@Validated
public class PersonnelEmployeeServiceImpl implements PersonnelEmployeeService {
    @Resource private PersonnelEmployeeMapper employeeMapper;
    @Resource private PersonnelTransferMapper transferMapper;
    @Resource private PersonnelAccessGuard accessGuard;
    @Resource private PersonnelScopeResolver scopeResolver;
    @Resource private AdminUserApi adminUserApi;
    @Resource private DeptApi deptApi;
    @Resource private PersonnelDictTopologyService topologyService;
    @Resource private PersonnelClock clock;
    @Resource private Validator validator;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = "创建员工", bizNo = "{{#employeeId}}", success = "创建员工 {{#employeeId}}")
    public Long createEmployee(PersonnelEmployeeCreateReqVO req) {
        accessGuard.assertPermission("personnel:employee:create");
        return DataPermissionUtils.executeIgnore(() -> {
            var employee = BeanUtils.toBean(req, PersonnelEmployeeDO.class);
            normalizeAndValidate(employee);
            accessGuard.assertCanWriteEmployee(employee.getDeptId(), employee.getPlant(), employee.getArea(), employee.getPersonnelType());
            if (!employeeMapper.selectListByEmployeeNos(List.of(employee.getEmployeeNo())).isEmpty()) {
                throw exception(EMPLOYEE_NO_DUPLICATE);
            }
            employee.setEmploymentStatus(EmploymentStatusEnum.ACTIVE.getStatus());
            try {
                employeeMapper.insert(employee);
            } catch (DuplicateKeyException ex) {
                // 同一工号的并发创建会撞 uk_pe_employee_no 唯一索引
                throw exception(EMPLOYEE_NO_DUPLICATE);
            }
            LogRecordContext.putVariable("employeeId", employee.getId());
            return employee.getId();
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = "更新员工", bizNo = "{{#req.id}}", success = "更新员工 {{#req.id}}")
    public void updateEmployee(PersonnelEmployeeUpdateReqVO req) {
        accessGuard.assertPermission("personnel:employee:update");
        DataPermissionUtils.executeIgnore(() -> {
            var old = lockEmployee(req.getId());
            if (EmploymentStatusEnum.DEMOBILIZED.getStatus().equals(old.getEmploymentStatus())
                    && !scopeResolver.resolve().canDemobilize()) {
                throw exception(EMPLOYEE_NOT_EXISTS);
            }
            var update = BeanUtils.toBean(req, PersonnelEmployeeDO.class);
            var topology = topologyService.loadSnapshot();
            // 表单只提交到生产部本身（未选 Section）时保留库内 Section（设计 4.1），并校验其仍被岗位允许
            if (PersonnelScopeResolver.PRODUCTION_DEPT_ID.equals(update.getDeptId()) && topology.isProductionSection(old.getDeptId())) {
                update.setDeptId(old.getDeptId());
            }
            normalizeAndValidate(update, topology);
            accessGuard.assertCanWriteEmployee(update.getDeptId(), update.getPlant(), update.getArea(), update.getPersonnelType());
            if (!Objects.equals(old.getEmployeeNo(), update.getEmployeeNo())) {
                throw exception(EMPLOYEE_NO_IMMUTABLE);
            }
            if (!Objects.equals(old.getArea(), update.getArea())) {
                throw exception(EMPLOYEE_AREA_DIRECT_EDIT_FORBIDDEN);
            }
            if (!Objects.equals(old.getWorkLocation(), update.getWorkLocation())) {
                assertNoPending(old.getId());
            }
            employeeMapper.update(update, new LambdaUpdateWrapper<PersonnelEmployeeDO>()
                    .eq(PersonnelEmployeeDO::getId, old.getId())
                    .set(update.getPostId() == null, PersonnelEmployeeDO::getPostId, null)
                    .set(update.getChineseName() == null, PersonnelEmployeeDO::getChineseName, null)
                    .set(update.getBloodType() == null, PersonnelEmployeeDO::getBloodType, null)
                    .set(update.getPassportEndDate() == null, PersonnelEmployeeDO::getPassportEndDate, null)
                    .set(update.getPlant() == null, PersonnelEmployeeDO::getPlant, null)
                    .set(update.getContractNo() == null, PersonnelEmployeeDO::getContractNo, null)
                    .set(update.getSiteManager() == null, PersonnelEmployeeDO::getSiteManager, null)
                    .set(update.getCertificates() == null, PersonnelEmployeeDO::getCertificates, null)
                    .set(update.getShiftArrivalDate() == null, PersonnelEmployeeDO::getShiftArrivalDate, null)
                    .set(update.getVacationDate() == null, PersonnelEmployeeDO::getVacationDate, null)
                    .set(update.getRemarks() == null, PersonnelEmployeeDO::getRemarks, null));
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = PERSONNEL_EMPLOYEE_DEMOBILIZE_SUB_TYPE,
            bizNo = "{{#id}}", success = PERSONNEL_EMPLOYEE_DEMOBILIZE_SUCCESS)
    public void demobilizeEmployee(Long id) {
        accessGuard.assertPermission("personnel:employee:demobilize");
        accessGuard.assertCanDemobilizeEmployee();
        DataPermissionUtils.executeIgnore(() -> {
            var employee = lockEmployee(id);
            if (EmploymentStatusEnum.DEMOBILIZED.getStatus().equals(employee.getEmploymentStatus())
                    && !scopeResolver.resolve().canDemobilize()) {
                throw exception(EMPLOYEE_NOT_EXISTS);
            }
            accessGuard.assertCanDeleteEmployee(employee.getDeptId(), employee.getPlant(), employee.getArea(), employee.getPersonnelType());
            assertNoPending(id);
            if (employee.getUserId() != null) {
                adminUserApi.disableUserAndRevokeTokens(employee.getUserId());
            }
            employeeMapper.update(new PersonnelEmployeeDO(), new LambdaUpdateWrapper<PersonnelEmployeeDO>()
                    .eq(PersonnelEmployeeDO::getId, id).set(PersonnelEmployeeDO::getEmploymentStatus, EmploymentStatusEnum.DEMOBILIZED.getStatus()));
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = PERSONNEL_EMPLOYEE_REACTIVATE_SUB_TYPE,
            bizNo = "{{#id}}", success = PERSONNEL_EMPLOYEE_REACTIVATE_SUCCESS)
    public void reactivateEmployee(Long id) {
        accessGuard.assertPermission("personnel:employee:reactivate");
        accessGuard.assertCanDemobilizeEmployee();
        DataPermissionUtils.executeIgnore(() -> {
            lockEmployee(id);
            assertNoPending(id);
            employeeMapper.update(new PersonnelEmployeeDO(), new LambdaUpdateWrapper<PersonnelEmployeeDO>()
                    .eq(PersonnelEmployeeDO::getId, id).set(PersonnelEmployeeDO::getEmploymentStatus, EmploymentStatusEnum.ACTIVE.getStatus()));
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = "删除员工", bizNo = "{{#id}}", success = "删除员工 {{#id}}")
    public void deleteEmployee(Long id) {
        accessGuard.assertPermission("personnel:employee:delete");
        accessGuard.assertCanDeleteEmployee();
        DataPermissionUtils.executeIgnore(() -> {
            var employee = lockEmployee(id);
            if (EmploymentStatusEnum.DEMOBILIZED.getStatus().equals(employee.getEmploymentStatus())
                    && !scopeResolver.resolve().canDemobilize()) {
                throw exception(EMPLOYEE_NOT_EXISTS);
            }
            accessGuard.assertCanDeleteEmployee(employee.getDeptId(), employee.getPlant(), employee.getArea(), employee.getPersonnelType());
            assertNoPending(id);
            if (employee.getUserId() != null) {
                adminUserApi.disableUserAndRevokeTokens(employee.getUserId());
            }
            employeeMapper.deleteById(id);
        });
    }

    private PersonnelEmployeeDO lockEmployee(Long id) {
        var employees = employeeMapper.selectListForUpdate(new LambdaQueryWrapper<PersonnelEmployeeDO>()
                .eq(PersonnelEmployeeDO::getId, id).orderByAsc(PersonnelEmployeeDO::getId));
        if (employees.isEmpty()) {
            throw exception(EMPLOYEE_NOT_EXISTS);
        }
        var employee = employees.getFirst();
        accessGuard.assertCanWriteEmployee(employee.getDeptId(), employee.getPlant(), employee.getArea(), employee.getPersonnelType());
        return employee;
    }

    private void assertNoPending(Long id) {
        if (!transferMapper.selectActivePendingEmployeeIds(List.of(id)).isEmpty()) {
            throw exception(EMPLOYEE_HAS_PENDING_TRANSFER);
        }
    }

    @Override
    public void normalizeAndValidate(PersonnelEmployeeDO employee) {
        normalizeAndValidate(employee, topologyService.loadSnapshot());
    }

    @Override
    public void normalizeAndValidate(PersonnelEmployeeDO employee, PersonnelDictTopologyService.TopologySnapshot topology) {
        employee.setEmployeeNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(employee.getEmployeeNo()));
        employee.setPassportNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(employee.getPassportNo()));
        employee.setNationality(PersonnelCodeNormalizeUtils.normalizeNationality(employee.getNationality()));
        employee.setCompany(PersonnelCodeNormalizeUtils.normalizeCompany(employee.getCompany()));
        employee.setPhoneNo(PersonnelCodeNormalizeUtils.normalizePhoneNo(employee.getPhoneNo()));
        employee.setCertificates(topology.normalizeCertificates(employee.getCertificates()));
        if ("Chinese".equals(employee.getNationality()) && StrUtil.isBlank(employee.getChineseName())) {
            throw exception(EMPLOYEE_CHINESE_NAME_REQUIRED);
        }
        var violations = validator.validate(BeanUtils.toBean(employee, PersonnelEmployeeCreateReqVO.class));
        if (!violations.isEmpty()) {
            throw invalidParamException(violations.iterator().next().getPropertyPath() + " 格式无效或未填写");
        }
        if (!Set.of("Chinese", "Nigerien", "Pakistani", "Indian", "Nigerian", "Sudanese", "Egyptian")
                .contains(employee.getNationality()) || employee.getBirthDate().isAfter(clock.today())) {
            throw invalidParamException("国籍或出生日期无效");
        }
        topology.validateAreaLocation(employee.getArea(), employee.getWorkLocation());
        employee.setPlant(topology.derivePlant(employee.getArea()));
        employee.setDeptId(topology.resolvePositionSection(employee.getDeptId(), employee.getPosition(), null));
        var department = topology.department(employee.getDeptId());
        if (department == null || !(Objects.equals(department.getParentId(), PersonnelScopeResolver.PRODUCTION_DEPT_ID)
                || Objects.equals(department.getParentId(), PersonnelScopeResolver.ORG_ROOT_DEPT_ID)
                && Set.of("管道部", "营地部", "作业部", "承包商").contains(department.getName()))) {
            throw invalidParamException("员工部门必须为生产部 Section 或其他业务部门");
        }
        if (!CommonStatusEnum.ENABLE.getStatus().equals(department.getStatus())) {
            throw exception(DEPT_NOT_ENABLE, department.getName());
        }
    }

    @Override
    public PersonnelEmployeeDetailRespVO getEmployee(Long id) {
        var employee = employeeMapper.selectById(id);
        if (employee == null || (EmploymentStatusEnum.DEMOBILIZED.getStatus().equals(employee.getEmploymentStatus())
                && !scopeResolver.resolve().canDemobilize())) {
            throw exception(EMPLOYEE_NOT_EXISTS);
        }
        var response = BeanUtils.toBean(employee, PersonnelEmployeeDetailRespVO.class);
        enrich(List.of(response));
        return response;
    }

    private Collection<Long> departments(Long deptId) {
        if (deptId == null) {
            return null;
        }
        return DataPermissionUtils.executeIgnore(() -> {
            var ids = new HashSet<Long>();
            ids.add(deptId);
            deptApi.getChildDeptList(deptId).forEach(dept -> ids.add(dept.getId()));
            return ids;
        });
    }

    private LambdaQueryWrapper<PersonnelEmployeeDO> rosterQuery(PersonnelEmployeePageReqVO req) {
        return rosterQuery(req, departments(req.getDeptId()));
    }

    private LambdaQueryWrapper<PersonnelEmployeeDO> rosterQuery(PersonnelEmployeePageReqVO req, Collection<Long> deptIds) {
        var today = clock.today();
        boolean alertOnly = Boolean.TRUE.equals(req.getVacationAlertOnly());
        var rules = alertOnly ? topologyService.getVacationRules() : null;
        boolean includeDemobilized = Boolean.TRUE.equals(req.getIncludeDemobilized())
                && scopeResolver.resolve().canDemobilize();
        var effectiveReq = resolveCertificateQuery(req);
        return employeeMapper.rosterQuery(effectiveReq, deptIds,
                effectiveReq.getMaxAge() == null ? null : today.minusYears(effectiveReq.getMaxAge() + 1L).plusDays(1),
                effectiveReq.getMinAge() == null ? null : today.minusYears(effectiveReq.getMinAge()),
                alertOnly ? chineseCutoff(today, rules) : null,
                alertOnly ? today.minusDays(rules.nonChineseDays() - rules.warningLeadDays()) : null,
                includeDemobilized);
    }

    private PersonnelEmployeePageReqVO resolveCertificateQuery(PersonnelEmployeePageReqVO req) {
        String raw = StrUtil.trimToNull(req.getCertificate());
        if (raw == null || "NONE".equalsIgnoreCase(raw) || "无".equals(raw)) {
            return req;
        }
        List<PersonnelDictTopologyService.CertificateTopology> certs = topologyService.getCertificates();
        if (certs == null || certs.isEmpty()) {
            return req;
        }
        String normalizedRaw = raw.replace("₂", "2").replace('（', '(').replace('）', ')')
                .replaceAll("[\\s\\p{Z}]+", "").toLowerCase(Locale.ROOT);
        for (var cert : certs) {
            String nCode = cert.code() == null ? "" : cert.code().toLowerCase(Locale.ROOT);
            String nName = cert.name() == null ? "" : cert.name().replace("₂", "2").replace('（', '(').replace('）', ')')
                    .replaceAll("[\\s\\p{Z}]+", "").toLowerCase(Locale.ROOT);
            String nEng = cert.englishName() == null ? "" : cert.englishName().replace("₂", "2").replace('（', '(').replace('）', ')')
                    .replaceAll("[\\s\\p{Z}]+", "").toLowerCase(Locale.ROOT);
            if (normalizedRaw.equals(nCode) || normalizedRaw.equals(nName) || (!nEng.isEmpty() && normalizedRaw.equals(nEng))) {
                var copy = BeanUtils.toBean(req, PersonnelEmployeePageReqVO.class);
                copy.setCertificate("NONE".equalsIgnoreCase(cert.code()) ? "NONE" : cert.name());
                return copy;
            }
        }
        return req;
    }

    /**
     * 行级规则是 shiftArrivalDate.plusMonths(m) 与 today+lead 比较；月份加减与月末收敛不可交换，
     * 直接用 today.minusMonths(m) 做 SQL 截点会在月末漏掉 WARNING 行、混入 NORMAL 行。
     * 这里取满足 plusMonths(m) <= horizon 的最大到达日作为截点，使 SQL 行集与行级规则恒等。
     */
    private LocalDate chineseCutoff(LocalDate today, PersonnelDictTopologyService.VacationRules rules) {
        var horizon = today.plusDays(rules.warningLeadDays());
        var cutoff = horizon.minusMonths(rules.chineseMonths());
        while (!cutoff.plusDays(1).plusMonths(rules.chineseMonths()).isAfter(horizon)) {
            cutoff = cutoff.plusDays(1);
        }
        return cutoff;
    }

    @Override
    public PageResult<PersonnelEmployeePageRespVO> getEmployeePage(PersonnelEmployeePageReqVO req) {
        var page = employeeMapper.selectPage(req, rosterQuery(req).orderByAsc(PersonnelEmployeeDO::getId));
        var rows = BeanUtils.toBean(page.getList(), PersonnelEmployeePageRespVO.class);
        enrich(rows);
        return new PageResult<>(rows, page.getTotal());
    }

    private void enrich(List<? extends PersonnelEmployeePageRespVO> rows) {
        var today = clock.today();
        var rules = topologyService.getVacationRules();
        var pending = transferMapper.selectActivePendingEmployeeIds(rows.stream().map(PersonnelEmployeePageRespVO::getId).toList());
        var names = new HashMap<Long, String[]>();
        for (var row : rows) {
            var org = names.computeIfAbsent(row.getDeptId(), id -> DataPermissionUtils.executeIgnore(() -> {
                var dept = deptApi.getDept(id);
                var parents = deptApi.getParentDeptList(id);
                boolean section = parents.stream().anyMatch(parent -> "生产部".equals(parent.getName()));
                return new String[]{section ? "生产部" : dept == null ? "" : dept.getName(), section && dept != null ? dept.getName() : null};
            }));
            row.setDepartmentName(org[0]);
            row.setSectionName(org[1]);
            row.setAge(clock.ageOn(row.getBirthDate(), today));
            row.setHasPendingTransfer(pending.contains(row.getId()));
            row.setVacationAlertLevel("NORMAL");
            if (EmploymentStatusEnum.ACTIVE.getStatus().equals(row.getEmploymentStatus()) && row.getShiftArrivalDate() != null
                    && Set.of(PersonnelDutyStatusEnum.ON_DUTY_DAY.getStatus(), PersonnelDutyStatusEnum.ON_DUTY_NIGHT.getStatus())
                            .contains(row.getDutyStatus())) {
                LocalDate expected = "Chinese".equals(row.getNationality())
                        ? row.getShiftArrivalDate().plusMonths(rules.chineseMonths())
                        : row.getShiftArrivalDate().plusDays(rules.nonChineseDays());
                row.setExpectedVacationDate(expected);
                row.setVacationAlertLevel(expected.isBefore(today) ? "OVERDUE"
                        : !expected.isAfter(today.plusDays(rules.warningLeadDays())) ? "WARNING" : "NORMAL");
            }
        }
    }

    @Override
    public PersonnelSummaryRespVO getSummary(Long deptId, String plant, String area) {
        var req = new PersonnelEmployeePageReqVO();
        req.setDeptId(deptId);
        req.setPlant(plant);
        req.setArea(area);
        var deptIds = departments(deptId);
        var query = rosterQuery(req, deptIds);
        var stats = employeeMapper.selectSummaryStats(query);
        var result = new PersonnelSummaryRespVO();
        var plants = new LinkedHashMap<String, PersonnelSummaryRespVO.Group>();
        var areas = new LinkedHashMap<String, PersonnelSummaryRespVO.Group>();
        var sections = new ArrayList<PersonnelSummaryRespVO.Group>();
        var deptNames = new HashMap<Long, String>();
        DataPermissionUtils.executeIgnore(() -> {
            var subtree = deptApi.getChildDeptList(PersonnelScopeResolver.ORG_ROOT_DEPT_ID);
            if (subtree != null) {
                for (var d : subtree) {
                    if (d != null && d.getId() != null) {
                        deptNames.putIfAbsent(d.getId(), d.getName());
                    }
                }
            }
        });
        for (var stat : stats) {
            result.setOnDutyCount(result.getOnDutyCount() + stat.getOnDutyCount());
            result.setOnDutyChineseCount(result.getOnDutyChineseCount() + stat.getOnDutyChineseCount());
            result.setOnDutyNigerienCount(result.getOnDutyNigerienCount() + stat.getOnDutyNigerienCount());
            result.setOnDutyInternationalCount(result.getOnDutyInternationalCount() + stat.getOnDutyInternationalCount());
            result.setOnLeaveCount(result.getOnLeaveCount() + stat.getOnLeaveCount());
            result.setOnLeaveChineseCount(result.getOnLeaveChineseCount() + stat.getOnLeaveChineseCount());
            result.setOnLeaveNigerienCount(result.getOnLeaveNigerienCount() + stat.getOnLeaveNigerienCount());
            result.setOnLeaveInternationalCount(result.getOnLeaveInternationalCount() + stat.getOnLeaveInternationalCount());
            result.setOnHoldCount(result.getOnHoldCount() + stat.getOnHoldCount());
            result.setTotalActiveCount(result.getTotalActiveCount() + stat.getTotalActiveCount());

            var sectionGroup = BeanUtils.toBean(stat, PersonnelSummaryRespVO.Group.class);
            if (stat.getDeptId() != null) {
                sectionGroup.setSectionName(deptNames.computeIfAbsent(stat.getDeptId(), id -> DataPermissionUtils.executeIgnore(() -> {
                    var dept = deptApi.getDept(id);
                    return dept == null ? "" : dept.getName();
                })));
            }
            sections.add(sectionGroup);

            String areaKey = (stat.getPlant() == null ? "" : stat.getPlant()) + "|" + (stat.getArea() == null ? "" : stat.getArea());
            var areaGroup = areas.computeIfAbsent(areaKey, key -> {
                var value = new PersonnelSummaryRespVO.Group();
                value.setPlant(stat.getPlant());
                value.setArea(stat.getArea());
                return value;
            });
            accumulateSummaryGroup(areaGroup, stat);

            var plantGroup = plants.computeIfAbsent(stat.getPlant(), key -> {
                var value = new PersonnelSummaryRespVO.Group();
                value.setPlant(key);
                return value;
            });
            accumulateSummaryGroup(plantGroup, stat);
        }
        var plantList = new ArrayList<>(plants.values());
        plantList.sort(Comparator.comparingInt(g -> plantOrder(g.getPlant())));
        var areaList = new ArrayList<>(areas.values());
        areaList.sort(Comparator.comparingInt((PersonnelSummaryRespVO.Group g) -> plantOrder(g.getPlant()))
                .thenComparingInt(g -> areaOrder(g.getArea()))
                .thenComparing(g -> Objects.toString(g.getArea(), "")));
        sections.sort(Comparator.comparingInt((PersonnelSummaryRespVO.Group g) -> plantOrder(g.getPlant()))
                .thenComparingInt(g -> areaOrder(g.getArea()))
                .thenComparing(g -> g.getDeptId() == null ? Long.MAX_VALUE : g.getDeptId()));
        result.setPlants(plantList);
        result.setAreas(areaList);
        result.setSections(sections);
        // 计数按动迁矩阵可见性统计（转入目标片区的滞留单员工仍在源片区，不得按花名册过滤后的员工清单算），
        // 并行于 scopedQuery 的员工子查询，须避开花名册数据权限规则的改写
        var scope = scopeResolver.resolve();
        DataPermissionUtils.executeIgnore(() -> {
            result.setPendingTransferCount(transferMapper.selectScopedPendingCount(plant, area, deptIds,
                    SecurityFrameworkUtils.getLoginUserId(), scope, null));
            result.setOverdueTransferCount(transferMapper.selectScopedPendingCount(plant, area, deptIds,
                    SecurityFrameworkUtils.getLoginUserId(), scope, clock.now().minusHours(48)));
        });
        return result;
    }

    private void accumulateSummaryGroup(PersonnelSummaryRespVO.Group target, PersonnelEmployeeMapper.SummaryStat stat) {
        target.setOnDutyCount(target.getOnDutyCount() + stat.getOnDutyCount());
        target.setOnDutyChineseCount(target.getOnDutyChineseCount() + stat.getOnDutyChineseCount());
        target.setOnDutyNigerienCount(target.getOnDutyNigerienCount() + stat.getOnDutyNigerienCount());
        target.setOnDutyInternationalCount(target.getOnDutyInternationalCount() + stat.getOnDutyInternationalCount());
        target.setOnLeaveCount(target.getOnLeaveCount() + stat.getOnLeaveCount());
        target.setOnLeaveChineseCount(target.getOnLeaveChineseCount() + stat.getOnLeaveChineseCount());
        target.setOnLeaveNigerienCount(target.getOnLeaveNigerienCount() + stat.getOnLeaveNigerienCount());
        target.setOnLeaveInternationalCount(target.getOnLeaveInternationalCount() + stat.getOnLeaveInternationalCount());
        target.setOnHoldCount(target.getOnHoldCount() + stat.getOnHoldCount());
        target.setTotalActiveCount(target.getTotalActiveCount() + stat.getTotalActiveCount());
    }

    private int plantOrder(String plant) {
        if ("PLANT_1".equals(plant)) return 0;
        if ("PLANT_2".equals(plant)) return 1;
        return 2;
    }

    private int areaOrder(String area) {
        int idx = PersonnelScopeResolver.AREAS.indexOf(area);
        return idx >= 0 ? idx : PersonnelScopeResolver.AREAS.size();
    }

    @Override
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = "导出花名册", bizNo = "0", success = "导出人员花名册")
    public void exportRoster(PersonnelEmployeePageReqVO req, HttpServletResponse response) throws IOException {
        accessGuard.assertCanExport();
        var employees = employeeMapper.selectList(rosterQuery(req).orderByAsc(PersonnelEmployeeDO::getId).last("LIMIT 10001"));
        if (employees.size() > 10000) {
            throw exception(EMPLOYEE_EXPORT_LIMIT_EXCEEDED);
        }
        var rows = BeanUtils.toBean(employees, PersonnelEmployeePageRespVO.class);
        enrich(rows);
        PersonnelEmployeeExportUtils.writeRoster(response, rows);
    }
}
