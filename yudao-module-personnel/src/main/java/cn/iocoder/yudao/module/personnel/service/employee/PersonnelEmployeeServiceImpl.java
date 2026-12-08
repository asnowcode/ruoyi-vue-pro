package cn.iocoder.yudao.module.personnel.service.employee;

import java.lang.reflect.Modifier;
import java.lang.reflect.Field;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import cn.hutool.core.util.ReflectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelDeptSummaryRespVO.*;
import cn.iocoder.yudao.module.personnel.service.excel.PersonnelEmployeeExportUtils;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.visa.PersonnelEmployeeVisaPermitDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.cnprofile.PersonnelEmployeeCnProfileMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.visa.PersonnelEmployeeVisaPermitMapper;
import cn.iocoder.yudao.module.personnel.enums.EmploymentStatusEnum;
import cn.iocoder.yudao.module.personnel.enums.PersonnelDutyStatusEnum;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.personnel.util.PersonnelCodeNormalizeUtils;
import cn.iocoder.yudao.module.personnel.util.PersonnelSensitiveFieldUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.permission.dto.RoleRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserCreateForEmployeeReqDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserSyncOrgReqDTO;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.personnel.enums.LogRecordConstants.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DICT_DATA_NOT_ENABLE;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DICT_DATA_NOT_EXISTS;

@Service
@Validated
public class PersonnelEmployeeServiceImpl implements PersonnelEmployeeService {

    @Resource private PersonnelEmployeeMapper employeeMapper;
    @Resource private PersonnelEmployeeCnProfileMapper profileMapper;
    @Resource private PersonnelEmployeeVisaPermitMapper permitMapper;
    @Resource private PersonnelAccessGuard accessGuard;
    @Resource private AdminUserApi adminUserApi;
    @Resource private DeptApi deptApi;
    @Resource private RoleApi roleApi;
    @Resource private ConfigApi configApi;
    @Resource private PermissionCommonApi permissionApi;
    @Resource private cn.iocoder.yudao.module.system.api.dict.DictDataApi dictDataApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createEmployee(PersonnelEmployeeCreateReqVO reqVO) {
        accessGuard.assertCanCreateEmployee(reqVO.getDeptId(), reqVO.getSiteManagerUserId());
        validateOrganization(reqVO.getDeptId(), null, reqVO.getSiteManagerUserId());
        PersonnelEmployeeDO employee = BeanUtils.toBean(reqVO, PersonnelEmployeeDO.class);
        PersonnelCodeNormalizeUtils.normalizeCodes(employee, dictDataApi.getDictDataList("personnel_area"));
        employee.setDutyStatus(PersonnelCodeNormalizeUtils.normalizeDutyStatus(employee.getDutyStatus()));
        normalize(employee);
        validatePlant(employee.getPlant());
        employee.setEmploymentStatus(EmploymentStatusEnum.ACTIVE.getStatus());
        if (employee.getSex() == null) {
            employee.setSex(0);
        }
        employee.setPlant(derivePlant(employee.getArea(), employee.getPlant()));
        validateNaturalKeys(employee);
        employeeMapper.insert(employee);
        return employee.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateEmployee(PersonnelEmployeeUpdateReqVO reqVO) {
        PersonnelEmployeeDO old = accessGuard.assertCanHrEditEmployee(reqVO.getId());
        accessGuard.assertDepartmentScope(reqVO.getDeptId());
        accessGuard.assertCanAssignSiteManager(old.getSiteManagerUserId(), reqVO.getSiteManagerUserId());
        validateOrganization(reqVO.getDeptId(), old.getSiteManagerUserId(), reqVO.getSiteManagerUserId());
        PersonnelEmployeeDO update = toFormUpdate(reqVO, old);
        normalize(update);
        validatePlant(update.getPlant());
        update.setPlant(derivePlant(update.getArea(), update.getPlant()));
        validateNaturalKeys(update);
        updateForm(update, PersonnelEmployeeUpdateReqVO.class);
        syncCamp(old, update.getNationality(), update.getLivingCamp());
        if (old.getUserId() != null) {
            syncAccount(old.getUserId(), update.getDeptId(), null);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void siteUpdateEmployee(PersonnelEmployeeSiteUpdateReqVO reqVO) {
        PersonnelEmployeeDO old = accessGuard.assertCanSiteEditEmployee(reqVO.getId());
        PersonnelEmployeeDO update = toFormUpdate(reqVO, old);
        update.setPlant(derivePlant(old.getArea(), old.getPlant()));
        update.setWorkLocation(StrUtil.trimToNull(update.getWorkLocation()));
        update.setLivingCamp(StrUtil.trimToNull(update.getLivingCamp()));
        update.setPhoneNo(StrUtil.trimToNull(update.getPhoneNo()));
        update.setRemarks(StrUtil.trimToNull(update.getRemarks()));
        updateForm(update, PersonnelEmployeeSiteUpdateReqVO.class);
        syncCamp(old, old.getNationality(), update.getLivingCamp());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = PERSONNEL_EMPLOYEE_CORRECT_IDENTITY_SUB_TYPE,
            bizNo = "{{#reqVO.id}}", success = "身份纠错，改前：{{#before}}，改后：{{#after}}，原因：{{#reqVO.correctionReason}}")
    public void correctIdentity(PersonnelEmployeeIdentityCorrectReqVO reqVO) {
        PersonnelEmployeeDO old = accessGuard.assertCanManageEmployee(reqVO.getId(),
                "personnel:employee:correct-identity");
        if (StrUtil.contains(reqVO.getChinaIdNo(), '*') || StrUtil.contains(reqVO.getLocalIdNo(), '*')) {
            throw exception(EMPLOYEE_ID_NO_MASKED);
        }
        PersonnelEmployeeDO update = BeanUtils.toBean(reqVO, PersonnelEmployeeDO.class);
        normalize(update);
        validateNaturalKeys(update);
        employeeMapper.update(update, new LambdaUpdateWrapper<PersonnelEmployeeDO>()
                .eq(PersonnelEmployeeDO::getId, update.getId())
                .set(reqVO.getChinaIdNo() != null && update.getChinaIdNo() == null, PersonnelEmployeeDO::getChinaIdNo, null)
                .set(reqVO.getLocalIdNo() != null && update.getLocalIdNo() == null, PersonnelEmployeeDO::getLocalIdNo, null));
        if (old.getUserId() != null && update.getSex() != null && !Objects.equals(old.getSex(), update.getSex())) {
            syncAccount(old.getUserId(), null, update.getSex());
        }
        LogRecordContext.putVariable("before", BeanUtils.toBean(old, PersonnelEmployeeIdentityCorrectReqVO.class));
        LogRecordContext.putVariable("after", BeanUtils.toBean(employeeMapper.selectById(old.getId()),
                PersonnelEmployeeIdentityCorrectReqVO.class));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void demobilizeEmployee(Long id) {
        PersonnelEmployeeDO employee = accessGuard.assertCanManageEmployee(id, "personnel:employee:demobilize");
        disableAccount(employee);
        PersonnelEmployeeDO update = new PersonnelEmployeeDO();
        update.setId(id);
        update.setEmploymentStatus(EmploymentStatusEnum.DEMOBILIZED.getStatus());
        employeeMapper.updateById(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reactivateEmployee(Long id) {
        accessGuard.assertCanManageEmployee(id, "personnel:employee:reactivate");
        PersonnelEmployeeDO update = new PersonnelEmployeeDO();
        update.setId(id);
        update.setEmploymentStatus(EmploymentStatusEnum.ACTIVE.getStatus());
        employeeMapper.updateById(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteEmployee(Long id) {
        PersonnelEmployeeDO employee = accessGuard.assertCanManageEmployee(id, "personnel:employee:delete");
        disableAccount(employee);
        employeeMapper.update(new PersonnelEmployeeDO(), new LambdaUpdateWrapper<PersonnelEmployeeDO>()
                .eq(PersonnelEmployeeDO::getId, id).set(PersonnelEmployeeDO::getUserId, null));
        profileMapper.delete(PersonnelEmployeeCnProfileDO::getEmployeeId, id);
        permitMapper.delete(PersonnelEmployeeVisaPermitDO::getEmployeeId, id);
        employeeMapper.deleteById(id);
    }

    @Override
    public PersonnelEmployeeDO getEmployee(Long id) {
        PersonnelEmployeeDO employee = employeeMapper.selectById(id);
        if (employee == null) {
            throw exception(EMPLOYEE_NOT_EXISTS);
        }
        return employee;
    }

    @Override
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = PERSONNEL_EMPLOYEE_QUERY_SENSITIVE_SUB_TYPE,
            bizNo = "{{#id}}", success = "查看员工敏感信息，员工编号：{{#id}}")
    public PersonnelEmployeeSensitiveRespVO getSensitiveEmployee(Long id) {
        PersonnelEmployeeSensitiveRespVO response = BeanUtils.toBean(getEmployee(id), PersonnelEmployeeSensitiveRespVO.class);
        response.setDeptPath(getDeptPath(response.getDeptId()));
        return response;
    }

    @Override
    public PageResult<PersonnelEmployeeDO> getEmployeePage(PersonnelEmployeePageReqVO reqVO) {
        Set<Long> deptIds = reqVO.getDeptId() == null ? null : DataPermissionUtils.executeIgnore(() -> {
            Set<Long> ids = new java.util.HashSet<>();
            ids.add(reqVO.getDeptId());
            deptApi.getChildDeptList(reqVO.getDeptId()).forEach(dept -> ids.add(dept.getId()));
            return ids;
        });
        return employeeMapper.selectEmployeePage(reqVO, deptIds);
    }

    @Override
    public PersonnelDeptSummaryRespVO getDeptSummary(Long deptId) {
        return getDeptSummary(deptId, null);
    }

    private PersonnelDeptSummaryRespVO getDeptSummary(Long deptId, Integer limit) {
        accessGuard.assertDepartmentScope(deptId);
        Map<Long, DeptRespDTO> departments = DataPermissionUtils.executeIgnore(() -> {
            DeptRespDTO department = deptApi.getDept(deptId);
            if (department == null) {
                throw exception(cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DEPT_NOT_FOUND);
            }
            Map<Long, DeptRespDTO> result = new LinkedHashMap<>();
            result.put(deptId, department);
            deptApi.getChildDeptList(deptId).forEach(child -> result.put(child.getId(), child));
            return result;
        });
        PersonnelDeptSummaryRespVO result = new PersonnelDeptSummaryRespVO();
        result.setDeptId(deptId);
        result.setDeptName(departments.get(deptId).getName());
        Map<Long, Long> teamIds = new HashMap<>();
        Map<Long, String> paths = new HashMap<>();
        String rootPath = getDeptPath(deptId);
        for (DeptRespDTO department : departments.values()) {
            DeptRespDTO team = department;
            List<String> names = new ArrayList<>();
            while (!Objects.equals(team.getId(), deptId)) {
                names.addFirst(team.getName());
                if (Objects.equals(team.getParentId(), deptId)) {
                    break;
                }
                team = departments.get(team.getParentId());
            }
            teamIds.put(department.getId(), team.getId());
            paths.put(department.getId(), rootPath + (names.isEmpty() ? "" : " / " + String.join(" / ", names)));
        }
        Map<String, Plant> plants = new LinkedHashMap<>();
        Map<String, Area> areas = new HashMap<>();
        Map<String, Team> teams = new HashMap<>();
        Map<Long, TeamCompare> comparisons = new LinkedHashMap<>();
        String mapping = configApi.getConfigValueByKey("personnel.area.plant-mapping");
        Map<String, Object> areaPlants = StrUtil.isBlank(mapping) ? Map.of() : JsonUtils.parseMap(mapping);
        List<PersonnelEmployeeDO> employees = employeeMapper.selectActiveByDepartments(departments.keySet(), limit);
        if (limit != null && employees.size() > 10_000) {
            throw exception(EMPLOYEE_EXPORT_LIMIT_EXCEEDED);
        }
        for (PersonnelEmployeeDO employee : employees) {
            String areaName = StrUtil.blankToDefault(StrUtil.trimToNull(employee.getArea()), "未分配片区");
            String plantId = PersonnelCodeNormalizeUtils.derivePlant(employee.getArea(), employee.getPlant(), areaPlants);
            plantId = StrUtil.blankToDefault(plantId, "UNASSIGNED");
            Long teamId = teamIds.get(employee.getDeptId());
            String teamName = Objects.equals(teamId, deptId) ? "直属人员" : departments.get(teamId).getName();
            Member member = BeanUtils.toBean(employee, Member.class);
            member.setDeptName(result.getDeptName());
            member.setTeamId(teamId);
            member.setTeamName(teamName);
            member.setDeptPath(paths.get(employee.getDeptId()));
            member.setPlant(plantId);
            member.setArea(areaName);
            member.setDutyStatus(PersonnelCodeNormalizeUtils.normalizeDutyStatus(employee.getDutyStatus()));
            result.getRecords().add(member);
            Plant plant = plants.computeIfAbsent(plantId, id -> {
                Plant value = new Plant();
                value.setPlantId(id);
                value.setPlantLabel(PersonnelCodeNormalizeUtils.plantLabel(id));
                result.getPlants().add(value);
                return value;
            });
            String areaKey = plantId + "\0" + areaName;
            Area area = areas.computeIfAbsent(areaKey, key -> {
                Area value = new Area();
                value.setPlantId(plant.getPlantId());
                value.setPlantLabel(plant.getPlantLabel());
                value.setArea(areaName);
                plant.getAreas().add(value);
                return value;
            });
            Team team = teams.computeIfAbsent(areaKey + "\0" + teamId, key -> {
                Team value = new Team();
                value.setTeamId(teamId);
                value.setArea(areaName);
                value.setTeamName(teamName);
                area.getTeams().add(value);
                return value;
            });
            team.getMembers().add(member);
            TeamCompare comparison = comparisons.computeIfAbsent(teamId, id -> {
                TeamCompare value = new TeamCompare();
                value.setTeamId(id);
                value.setTeamName(teamName);
                result.getTeamCompare().add(value);
                return value;
            });
            countMember(result.getGrandStats(), member);
            countMember(plant.getStats(), member);
            countMember(area.getStats(), member);
            countMember(team.getStats(), member);
            countMember(comparison.getTotal(), member);
            if ("PLANT_1".equals(plantId)) {
                countMember(comparison.getPlant1(), member);
            } else if ("PLANT_2".equals(plantId)) {
                countMember(comparison.getPlant2(), member);
            }
        }
        return result;
    }

    @Override
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = PERSONNEL_EMPLOYEE_EXPORT_DEPT_SUMMARY_SUB_TYPE,
            bizNo = "{{#deptId}}", success = "导出部门人员汇总，部门编号：{{#deptId}}")
    public void exportDeptSummary(Long deptId, HttpServletResponse response) throws IOException {
        accessGuard.assertPermission("personnel:employee:export-dept-summary");
        PersonnelEmployeeExportUtils.writeDeptSummary(
                response, getDeptSummary(deptId, 10_001));
    }

    @Override
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = PERSONNEL_EMPLOYEE_EXPORT_SUB_TYPE,
            bizNo = "0", success = "导出脱敏人员花名册")
    public void exportEmployees(PersonnelEmployeePageReqVO reqVO, HttpServletResponse response) throws IOException {
        accessGuard.assertPermission("personnel:employee:export");
        exportRoster(reqVO, response, false);
    }

    @Override
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = PERSONNEL_EMPLOYEE_EXPORT_SENSITIVE_SUB_TYPE,
            bizNo = "0", success = "导出全量明文人员花名册")
    public void exportSensitiveEmployees(PersonnelEmployeePageReqVO reqVO, HttpServletResponse response) throws IOException {
        accessGuard.assertPermission("personnel:employee:export-sensitive");
        accessGuard.assertPermission("personnel:employee:query-sensitive");
        exportRoster(reqVO, response, true);
    }

    private void exportRoster(PersonnelEmployeePageReqVO reqVO, HttpServletResponse response,
                              boolean sensitive) throws IOException {
        PersonnelEmployeePageReqVO exportReq = BeanUtils.toBean(reqVO, PersonnelEmployeePageReqVO.class);
        exportReq.setPageNo(1);
        exportReq.setPageSize(10_001);
        PageResult<PersonnelEmployeeDO> page = getEmployeePage(exportReq);
        if (page.getTotal() > 10_000 || page.getList().size() > 10_000) {
            throw exception(EMPLOYEE_EXPORT_LIMIT_EXCEEDED);
        }
        Map<Long, String> paths = new HashMap<>();
        for (PersonnelEmployeeDO employee : page.getList()) {
            paths.computeIfAbsent(employee.getDeptId(), this::getDeptPath);
        }
        PersonnelEmployeeExportUtils.writeRoster(
                response, page.getList(), paths, sensitive);
    }

    private void countMember(Stats stats, Member member) {
        if ("ON_HOLD".equals(member.getDutyStatus())) {
            stats.setStandby(stats.getStandby() + 1);
            return;
        }
        boolean duty = PersonnelDutyStatusEnum.valueOf(member.getDutyStatus()).isOnDuty();
        switch (PersonnelCodeNormalizeUtils.normalizeNationalityBucket(member.getNationality())) {
            case "Chinese" -> {
                if (duty) stats.setDCn(stats.getDCn() + 1);
                else stats.setVCn(stats.getVCn() + 1);
            }
            case "Nigerien" -> {
                if (duty) stats.setDNi(stats.getDNi() + 1);
                else stats.setVNi(stats.getVNi() + 1);
            }
            default -> {
                if (duty) stats.setDIn(stats.getDIn() + 1);
                else stats.setVIn(stats.getVIn() + 1);
            }
        }
        stats.setDTot(stats.getDCn() + stats.getDNi() + stats.getDIn());
        stats.setVTot(stats.getVCn() + stats.getVNi() + stats.getVIn());
        stats.setAll(stats.getDTot() + stats.getVTot());
        stats.setPct((int) Math.round(100.0 * stats.getDTot() / stats.getAll()));
    }

    @Override
    public String getDeptPath(Long deptId) {
        return DataPermissionUtils.executeIgnore(() -> {
            List<DeptRespDTO> parents = new ArrayList<>(deptApi.getParentDeptList(deptId));
            Collections.reverse(parents);
            DeptRespDTO dept = deptApi.getDept(deptId);
            if (dept != null) {
                parents.add(dept);
            }
            if (parents.size() > 1 && Long.valueOf(0L).equals(parents.getFirst().getParentId())) {
                parents.removeFirst();
            }
            return String.join(" / ", parents.stream().map(DeptRespDTO::getName).toList());
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long provisionSystemAccount(PersonnelProvisionAccountReqVO reqVO) {
        PersonnelEmployeeDO employee = accessGuard.assertCanManageEmployee(reqVO.getEmployeeId(),
                "personnel:employee:manage-account");
        assertUnbound(employee);
        if (reqVO.getRoleIds() != null && !reqVO.getRoleIds().isEmpty()) {
            if (!permissionApi.hasAnyPermissions(SecurityFrameworkUtils.getLoginUserId(), "system:permission:assign-user-role")) {
                throw exception(EMPLOYEE_ACCOUNT_ROLE_ASSIGN_DENIED);
            }
            for (Long roleId : reqVO.getRoleIds()) {
                RoleRespDTO role = roleApi.getRole(roleId);
                if (role == null || !CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus())
                        || java.util.Arrays.stream(RoleCodeEnum.values())
                                .anyMatch(adminRole -> adminRole.getCode().equals(role.getCode()))) {
                    throw exception(EMPLOYEE_ACCOUNT_ROLE_INVALID);
                }
            }
        }
        AdminUserCreateForEmployeeReqDTO create = BeanUtils.toBean(reqVO, AdminUserCreateForEmployeeReqDTO.class);
        create.setNickname(StrUtil.sub(StrUtil.blankToDefault(employee.getChineseName(), employee.getEnglishName()), 0, 30));
        create.setDeptId(employee.getDeptId());
        create.setSex(employee.getSex());
        create.setEmail(employee.getEmail());
        create.setPostIds(employee.getPostId() == null ? null : Set.of(employee.getPostId()));
        PersonnelEmployeeCnProfileDO profile = profileMapper.selectOne(PersonnelEmployeeCnProfileDO::getEmployeeId, employee.getId());
        if (profile != null && "Chinese".equals(employee.getNationality())) {
            create.setCnMobile(profile.getDomesticPhone());
        }
        Long userId = adminUserApi.createUserForEmployee(create);
        setAccount(employee.getId(), userId);
        return userId;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindSystemAccount(PersonnelBindAccountReqVO reqVO) {
        PersonnelEmployeeDO employee = accessGuard.assertCanManageEmployee(reqVO.getEmployeeId(),
                "personnel:employee:manage-account");
        assertUnbound(employee);
        AdminUserRespDTO user = adminUserApi.getUser(reqVO.getUserId());
        if (user == null || !CommonStatusEnum.ENABLE.getStatus().equals(user.getStatus())) {
            throw exception(EMPLOYEE_USER_DISABLED);
        }
        accessGuard.assertDepartmentScope(user.getDeptId());
        PersonnelEmployeeDO bound = DataPermissionUtils.executeIgnore(() ->
                employeeMapper.selectOne(PersonnelEmployeeDO::getUserId, user.getId()));
        if (bound != null) {
            throw exception(EMPLOYEE_USER_ALREADY_BOUND);
        }
        setAccount(employee.getId(), user.getId());
        syncAccount(user.getId(), employee.getDeptId(), employee.getSex());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unbindSystemAccount(PersonnelUnbindAccountReqVO reqVO) {
        PersonnelEmployeeDO employee = accessGuard.assertCanManageEmployee(reqVO.getEmployeeId(),
                "personnel:employee:manage-account");
        if (reqVO.isDisableAccount()) {
            disableAccount(employee);
        }
        setAccount(employee.getId(), null);
    }

    private PersonnelEmployeeDO toFormUpdate(Object form, PersonnelEmployeeDO old) {
        PersonnelEmployeeDO update = BeanUtils.toBean(form, PersonnelEmployeeDO.class);
        if (update.getDutyStatus() == null) {
            update.setDutyStatus(old.getDutyStatus());
        }
        PersonnelCodeNormalizeUtils.normalizeCodes(update, dictDataApi.getDictDataList("personnel_area"));
        update.setPhoneNo(StrUtil.trimToNull(update.getPhoneNo()));
        update.setPassportNo(PersonnelSensitiveFieldUtils.keepStoredIfMasked(update.getPassportNo(), old.getPassportNo()));
        return update;
    }

    private void updateForm(PersonnelEmployeeDO update, Class<?> formType) {
        UpdateWrapper<PersonnelEmployeeDO> wrapper = new UpdateWrapper<PersonnelEmployeeDO>().eq("id", update.getId());
        for (Field field : ReflectUtil.getFields(formType)) {
            if (!Modifier.isStatic(field.getModifiers()) && ReflectUtil.getFieldValue(update, field.getName()) == null) {
                wrapper.set(StrUtil.toUnderlineCase(field.getName()), null);
            }
        }
        employeeMapper.update(update, wrapper);
    }

    private void normalize(PersonnelEmployeeDO employee) {
        employee.setEmployeeNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(employee.getEmployeeNo()));
        employee.setChinaIdNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(employee.getChinaIdNo()));
        employee.setLocalIdNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(employee.getLocalIdNo()));
        employee.setPassportNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(employee.getPassportNo()));
        if (StrUtil.length(employee.getEmployeeNo()) > 64 || StrUtil.length(employee.getPassportNo()) > 64
                || StrUtil.length(employee.getLocalIdNo()) > 64 || StrUtil.length(employee.getChinaIdNo()) > 32) {
            throw exception(EMPLOYEE_NATURAL_KEY_TOO_LONG);
        }
        employee.setPlant(StrUtil.trimToNull(employee.getPlant()));
    }

    private void validatePlant(String plant) {
        if (plant == null) {
            return;
        }
        try {
            dictDataApi.validateDictDataList("personnel_plant", List.of(plant));
        } catch (ServiceException ex) {
            if (DICT_DATA_NOT_EXISTS.getCode().equals(ex.getCode()) || DICT_DATA_NOT_ENABLE.getCode().equals(ex.getCode())) {
                throw exception(EMPLOYEE_PLANT_INVALID);
            }
            throw ex;
        }
    }

    private String derivePlant(String area, String plant) {
        String mapping = configApi.getConfigValueByKey("personnel.area.plant-mapping");
        return PersonnelCodeNormalizeUtils.derivePlant(area, plant, StrUtil.isBlank(mapping) ? Map.of() : JsonUtils.parseMap(mapping));
    }

    private void validateNaturalKeys(PersonnelEmployeeDO employee) {
        List<PersonnelEmployeeDO> matches = DataPermissionUtils.executeIgnore(() ->
                employeeMapper.selectListByNaturalKeys(singleKey(employee.getEmployeeNo()), singleKey(employee.getChinaIdNo()),
                        singleKey(employee.getPassportNo()), singleKey(employee.getLocalIdNo())));
        for (PersonnelEmployeeDO other : matches) {
            if (Objects.equals(other.getId(), employee.getId())) {
                continue;
            }
            if (employee.getEmployeeNo() != null && employee.getEmployeeNo().equals(other.getEmployeeNo())) {
                throw exception(EMPLOYEE_NO_DUPLICATE);
            }
            if (employee.getChinaIdNo() != null && employee.getChinaIdNo().equals(other.getChinaIdNo())) {
                throw exception(EMPLOYEE_CHINA_ID_NO_DUPLICATE);
            }
            if (employee.getLocalIdNo() != null && employee.getLocalIdNo().equals(other.getLocalIdNo())) {
                throw exception(EMPLOYEE_LOCAL_ID_NO_DUPLICATE);
            }
            if (employee.getPassportNo() != null && employee.getPassportNo().equals(other.getPassportNo())) {
                throw exception(EMPLOYEE_PASSPORT_NO_DUPLICATE);
            }
        }
    }

    private List<String> singleKey(String value) {
        return value == null ? List.of() : List.of(value);
    }

    private void validateOrganization(Long deptId, Long oldManagerId, Long managerId) {
        deptApi.validateDeptList(List.of(deptId));
        if (managerId != null && !Objects.equals(oldManagerId, managerId)) {
            // Site managers work across subcontractors, so the system_users dept rule must not hide them.
            DataPermissionUtils.executeIgnore(() -> adminUserApi.validateUser(managerId));
        }
    }

    private void syncCamp(PersonnelEmployeeDO employee, String nationality, String camp) {
        camp = StrUtil.trimToNull(camp);
        if (!"Chinese".equals(nationality)
                || Objects.equals(StrUtil.trimToNull(employee.getLivingCamp()), camp)) {
            return;
        }
        PersonnelEmployeeCnProfileDO profile = profileMapper.selectOne(PersonnelEmployeeCnProfileDO::getEmployeeId, employee.getId());
        if (profile == null) {
            return;
        }
        if (Boolean.TRUE.equals(profile.getIsInProjectCountry()) && camp == null) {
            throw exception(CN_PROFILE_REPORTED_CAMP_REQUIRED);
        }
        if (Boolean.TRUE.equals(profile.getIsInProjectCountry()) || camp == null) {
            profileMapper.update(new PersonnelEmployeeCnProfileDO(), new LambdaUpdateWrapper<PersonnelEmployeeCnProfileDO>()
                    .eq(PersonnelEmployeeCnProfileDO::getId, profile.getId())
                    .set(PersonnelEmployeeCnProfileDO::getReportedCampName, camp));
        }
    }

    private void syncAccount(Long userId, Long deptId, Integer sex) {
        adminUserApi.syncUserDeptAndSex(new AdminUserSyncOrgReqDTO().setUserId(userId).setDeptId(deptId).setSex(sex));
    }

    private void disableAccount(PersonnelEmployeeDO employee) {
        if (employee.getUserId() != null) {
            adminUserApi.disableUserAndRevokeTokens(employee.getUserId());
        }
    }

    private void assertUnbound(PersonnelEmployeeDO employee) {
        if (employee.getUserId() != null) {
            throw exception(EMPLOYEE_ACCOUNT_ALREADY_BOUND);
        }
    }

    private void setAccount(Long employeeId, Long userId) {
        employeeMapper.update(new PersonnelEmployeeDO(), new LambdaUpdateWrapper<PersonnelEmployeeDO>()
                .eq(PersonnelEmployeeDO::getId, employeeId).set(PersonnelEmployeeDO::getUserId, userId));
    }

}
