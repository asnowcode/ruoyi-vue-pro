package cn.iocoder.yudao.module.personnel.service.excel;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ReflectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo.PersonnelCnProfileSaveReqVO;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.cnprofile.PersonnelEmployeeCnProfileMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.service.cnprofile.PersonnelCnProfileService;
import cn.iocoder.yudao.module.personnel.service.excel.adapter.CnpcCnReportExcelAdapter;
import cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.personnel.util.PersonnelCodeNormalizeUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserSyncOrgReqDTO;
import jakarta.annotation.Resource;
import jakarta.validation.Validator;
import lombok.Data;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.read.listener.ReadListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.personnel.enums.ImportConflictActionEnum.*;
import static cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter.value;

@Service
@Validated
public class PersonnelImportServiceImpl implements PersonnelImportService {

    private static final String OUT_OF_SCOPE_REASON = "匹配到无权访问的员工";
    private static final Pattern IDENTITY_SPACE_PATTERN = Pattern.compile("[\\s\\p{Z}]+");
    private static final List<String> IDENTITY_FIELDS = List.of("chineseName", "englishName", "chinaIdNo",
            "localIdNo", "sex", "birthDate", "bloodType");
    private static final List<String> KEY_FIELDS = List.of("employeeNo", "chinaIdNo", "passportNo", "localIdNo");

    @Resource private PersonnelEmployeeMapper employeeMapper;
    @Resource private PersonnelEmployeeCnProfileMapper profileMapper;
    @Resource private PersonnelAccessGuard accessGuard;
    @Resource private PermissionCommonApi permissionApi;
    @Resource private PersonnelCnProfileService profileService;
    @Resource private DeptApi deptApi;
    @Resource private AdminUserApi adminUserApi;
    @Resource private DictDataApi dictDataApi;
    @Resource private ConfigApi configApi;
    @Resource private Validator validator;

    @Override
    public PersonnelImportPreviewRespVO previewImport(MultipartFile file, String templateType, Long defaultDeptId) throws IOException {
        accessGuard.assertCanImport(false);
        return DataPermissionUtils.executeIgnore(() -> preview(file, templateType, defaultDeptId));
    }

    private PersonnelImportPreviewRespVO preview(MultipartFile file, String templateType, Long defaultDeptId) throws IOException {
        DeptDataPermissionRespDTO scope = permissionApi.getDeptDataPermission(SecurityFrameworkUtils.getLoginUserId());
        Map<Long, RuntimeException> departmentValidations = new HashMap<>();
        List<ImportRow> rows = parse(file, templateType, defaultDeptId, scope, departmentValidations, true);
        PersonnelImportPreviewRespVO response = new PersonnelImportPreviewRespVO();
        response.setFileSha256(digest(file));
        rows.forEach(row -> response.getRows().add(row.getResult()));
        return response;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PersonnelImportCommitRespVO commitImport(MultipartFile file, String templateType, Long defaultDeptId,
                                                    PersonnelImportCommitReqVO payload) throws IOException {
        accessGuard.assertCanImport(true);
        return DataPermissionUtils.executeIgnore(() -> commit(file, templateType, defaultDeptId, payload));
    }

    private PersonnelImportCommitRespVO commit(MultipartFile file, String templateType, Long defaultDeptId,
                                              PersonnelImportCommitReqVO payload) throws IOException {
        DeptDataPermissionRespDTO scope = permissionApi.getDeptDataPermission(SecurityFrameworkUtils.getLoginUserId());
        Map<Long, RuntimeException> departmentValidations = new HashMap<>();
        List<ImportRow> rows = parse(file, templateType, defaultDeptId, scope, departmentValidations, false);
        PersonnelImportCommitRespVO response = new PersonnelImportCommitRespVO();
        if (!digest(file).equals(payload.getFileSha256())) {
            rows.forEach(row -> conflict(response, row, "文件与预检不一致"));
            return response;
        }
        Map<Integer, PersonnelImportCommitReqVO.ExpectedRow> expected = new HashMap<>();
        Map<Integer, PersonnelImportCommitReqVO.Resolution> resolutions = new HashMap<>();
        Set<Integer> indices = new HashSet<>();
        rows.forEach(row -> indices.add(row.getResult().getRowIndex()));
        for (var item : payload.getExpectedRows()) {
            if (!indices.contains(item.getRowIndex()) || expected.put(item.getRowIndex(), item) != null) {
                throw exception(IMPORT_CONFLICT_UNRESOLVED);
            }
        }
        for (var item : payload.getResolutions()) {
            if (!indices.contains(item.getRowIndex()) || resolutions.put(item.getRowIndex(), item) != null
                    || item.getAction() == BIND_EMPLOYEE && item.getTargetEmployeeId() == null) {
                throw exception(IMPORT_CONFLICT_UNRESOLVED);
            }
        }
        // Lock in sorted ID chunks; every personnel child writer also locks its parent employee.
        Set<Long> lockIds = new TreeSet<>();
        for (ImportRow row : rows) {
            if (row.getMatched() != null) {
                lockIds.add(row.getMatched().getId());
            }
        }
        expected.values().stream().map(PersonnelImportCommitReqVO.ExpectedRow::getEmployeeId)
                .filter(Objects::nonNull).forEach(lockIds::add);
        resolutions.values().stream().filter(r -> r.getAction() == BIND_EMPLOYEE)
                .forEach(r -> lockIds.add(r.getTargetEmployeeId()));
        Map<Long, PersonnelEmployeeDO> lockedEmployees = new LinkedHashMap<>();
        Map<Long, PersonnelEmployeeCnProfileDO> lockedProfiles = new LinkedHashMap<>();
        for (List<Long> chunk : CollUtil.split(new ArrayList<>(lockIds), 500)) {
            employeeMapper.selectListForUpdate(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<PersonnelEmployeeDO>()
                            .in(PersonnelEmployeeDO::getId, chunk)
                            .orderByAsc(PersonnelEmployeeDO::getId))
                    .forEach(employee -> lockedEmployees.put(employee.getId(), employee));
            profileMapper.selectListForUpdate(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<PersonnelEmployeeCnProfileDO>()
                            .in(PersonnelEmployeeCnProfileDO::getEmployeeId, chunk)
                            .orderByAsc(PersonnelEmployeeCnProfileDO::getEmployeeId))
                    .forEach(profile -> lockedProfiles.put(profile.getEmployeeId(), profile));
        }
        List<Long> bindingIds = resolutions.values().stream().filter(r -> r.getAction() == BIND_EMPLOYEE)
                .map(PersonnelImportCommitReqVO.Resolution::getTargetEmployeeId).distinct().toList();
        MatchData matches = prefetch(rows, bindingIds, true, lockedEmployees, lockedProfiles, lockIds);
        Set<Long> writtenIds = new HashSet<>();
        for (ImportRow row : rows) {
            var resolution = resolutions.get(row.getResult().getRowIndex());
            match(row, matches, scope);
            if ("INVALID".equals(row.getResult().getStatus())) {
                conflict(response, row, row.getResult().getReason());
                continue;
            }
            var old = expected.get(row.getResult().getRowIndex());
            if (old == null || !Objects.equals(old.getStatus(), row.getResult().getStatus())) {
                conflict(response, row, IMPORT_CONCURRENT_MODIFICATION.getMsg());
                continue;
            }
            if (resolution != null && resolution.getAction() == SKIP) {
                if ("CREATE".equals(row.getResult().getStatus())) {
                    conflict(response, row, IMPORT_CONFLICT_UNRESOLVED.getMsg());
                    continue;
                }
                if ("UPDATE".equals(row.getResult().getStatus()) || "IDENTITY_LOCKED_SKIP".equals(row.getResult().getStatus())) {
                    PersonnelEmployeeDO lockedTarget = row.getMatched();
                    PersonnelEmployeeCnProfileDO lockedProfile = lockedTarget == null ? null : matches.profiles.get(lockedTarget.getId());
                    if (!Objects.equals(old.getEmployeeId(), lockedTarget == null ? null : lockedTarget.getId())
                            || !Objects.equals(old.getEmployeeUpdateTime(), lockedTarget == null ? null : time(lockedTarget.getUpdateTime()))
                            || !Objects.equals(old.getCnProfileUpdateTime(), lockedProfile == null ? null : time(lockedProfile.getUpdateTime()))) {
                        conflict(response, row, IMPORT_CONCURRENT_MODIFICATION.getMsg());
                        continue;
                    }
                }
                row.setSkip(true);
                continue;
            }
            if (resolution != null && resolution.getAction() == BIND_EMPLOYEE) {
                if (!"CONFLICT_NEED_REVIEW".equals(row.getResult().getStatus())) {
                    conflict(response, row, IMPORT_CONFLICT_UNRESOLVED.getMsg());
                    continue;
                }
                PersonnelEmployeeDO targetCandidate = matches.employees.get(resolution.getTargetEmployeeId());
                if (targetCandidate == null) {
                    conflict(response, row, IMPORT_CONCURRENT_MODIFICATION.getMsg());
                    continue;
                }
                if (!canAccessDepartment(targetCandidate, scope)) {
                    conflict(response, row, OUT_OF_SCOPE_REASON);
                    continue;
                }
                boolean isCandidate = row.getResult().getCandidates().stream()
                        .anyMatch(c -> Objects.equals(c.getEmployeeId(), resolution.getTargetEmployeeId()));
                if (!isCandidate) {
                    conflict(response, row, IMPORT_CONFLICT_UNRESOLVED.getMsg());
                    continue;
                }
                row.setMatched(targetCandidate);
            } else if (resolution != null && resolution.getAction() == FORCE_CREATE) {
                if (!"CONFLICT_NEED_REVIEW".equals(row.getResult().getStatus())) {
                    conflict(response, row, IMPORT_CONFLICT_UNRESOLVED.getMsg());
                    continue;
                }
                row.setMatched(null);
            } else if ("CONFLICT_NEED_REVIEW".equals(row.getResult().getStatus())) {
                conflict(response, row, IMPORT_CONFLICT_UNRESOLVED.getMsg());
                continue;
            }
            PersonnelEmployeeDO target = row.getMatched();
            if (target != null && !lockIds.contains(target.getId())) {
                conflict(response, row, IMPORT_CONCURRENT_MODIFICATION.getMsg());
                continue;
            }
            if (target != null && !canAccessDepartment(target, scope)) {
                conflict(response, row, OUT_OF_SCOPE_REASON);
                continue;
            }
            PersonnelEmployeeCnProfileDO profile = target == null ? null : matches.profiles.get(target.getId());
            if (!Objects.equals(old.getEmployeeId(), target == null ? null : target.getId())
                    || !Objects.equals(old.getEmployeeUpdateTime(), target == null ? null : time(target.getUpdateTime()))
                    || !Objects.equals(old.getCnProfileUpdateTime(), profile == null ? null : time(profile.getUpdateTime()))) {
                conflict(response, row, IMPORT_CONCURRENT_MODIFICATION.getMsg());
                continue;
            }
            if ("IDENTITY_LOCKED_SKIP".equals(row.getResult().getStatus())) {
                row.setSkip(true);
                continue;
            }
            if (target != null && identityDiffers(row.getEmployee(), target)) {
                conflict(response, row, IMPORT_IDENTITY_LOCKED.getMsg());
                continue;
            }
            row.getEmployee().setDeptId(row.getResolvedDeptId() != null ? row.getResolvedDeptId()
                    : target != null ? target.getDeptId() : defaultDeptId);
            if (row.getEmployee().getDeptId() == null) {
                conflict(response, row, "部门未匹配且未指定默认部门");
                continue;
            }
            validateDepartment(row.getEmployee().getDeptId(), departmentValidations);
            accessGuard.assertDepartmentScope(row.getEmployee().getDeptId(), scope);
            if (target != null) {
                accessGuard.assertDepartmentScope(target.getDeptId(), scope);
                if (!writtenIds.add(target.getId())) {
                    conflict(response, row, "多行绑定同一员工");
                }
            }
            if (naturalMatches(row.getEmployee(), matches).stream().anyMatch(other -> target == null || !other.getId().equals(target.getId()))) {
                conflict(response, row, "自然键已属于其他员工");
            }
        }
        if (!response.getConflicts().isEmpty()) {
            return response;
        }
        String plantConfig = configApi.getConfigValueByKey("personnel.area.plant-mapping");
        Map<String, Object> plants = StrUtil.isBlank(plantConfig) ? Map.of() : JsonUtils.parseMap(plantConfig);
        for (ImportRow row : rows) {
            if (row.isSkip()) {
                response.setSkipped(response.getSkipped() + 1);
                continue;
            }
            try {
                write(row, matches, plants);
            } catch (DataIntegrityViolationException ex) {
                TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
                response.setCreated(0);
                response.setUpdated(0);
                response.setSkipped(0);
                conflict(response, row, "写入冲突，请重新预检");
                return response;
            }
            if (row.getMatched() == null) {
                response.setCreated(response.getCreated() + 1);
            } else {
                response.setUpdated(response.getUpdated() + 1);
            }
        }
        response.setSuccess(true);
        return response;
    }

    private List<ImportRow> parse(MultipartFile file, String templateType, Long defaultDeptId,
                                  DeptDataPermissionRespDTO scope, Map<Long, RuntimeException> departmentValidations,
                                  boolean includeFuzzyMatch) throws IOException {
        if (file == null || file.isEmpty() || templateType == null
                || !Set.of("ROSTER_GENERAL", "CNPC_CN_REPORT").contains(templateType)) {
            throw exception(IMPORT_FILE_INVALID);
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw exception(IMPORT_FILE_TOO_LARGE);
        }
        boolean cn = "CNPC_CN_REPORT".equals(templateType);
        RosterGeneralExcelAdapter roster = new RosterGeneralExcelAdapter();
        CnpcCnReportExcelAdapter report = new CnpcCnReportExcelAdapter();
        List<ImportRow> rows = new ArrayList<>();
        Set<String> deptNames = new HashSet<>();
        Map<String, String> attributes = new HashMap<>();
        if (cn) {
            for (var dict : dictDataApi.getDictDataList("personnel_cn_attribute")) {
                attributes.put(dict.getLabel(), dict.getValue());
                attributes.put(dict.getValue(), dict.getValue());
            }
        }
        var areas = dictDataApi.getDictDataList("personnel_area");
        List<DictDataRespDTO> plantDicts = cn ? List.of() : dictDataApi.getDictDataList("personnel_plant");
        try (InputStream stream = file.getInputStream()) {
            FesodSheet.read(stream, new ReadListener<Map<Integer, String>>() {
                private Map<Integer, String> headers;

                @Override
                public void invoke(Map<Integer, String> data, AnalysisContext context) {
                    if (cn ? report.isHeader(data) : roster.isHeader(data)) {
                        headers = new HashMap<>(data);
                        return;
                    }
                    if (headers == null || data.values().stream().allMatch(StrUtil::isBlank)) {
                        return;
                    }
                    if (rows.size() == 5000) {
                        throw exception(IMPORT_ROW_LIMIT_EXCEEDED);
                    }
                    ImportRow row = new ImportRow();
                    row.getResult().setRowIndex(context.readRowHolder().getRowIndex() + 1);
                    rows.add(row);
                    Map<String, String> rawCells = new HashMap<>();
                    headers.forEach((index, header) -> {
                        if (!cn || index < 22) {
                            rawCells.put(header, data.get(index));
                        }
                    });
                    Map<String, String> cells = RosterGeneralExcelAdapter.normalizeRow(rawCells);
                    String deptName = cn
                            ? value(cells, "*部门名称")
                            : value(cells, "Department", "*Department", "Dept", "部门", "部门名称", "所属部门", "*所属部门", "所属部门 / 路");
                    if (deptName != null && deptName.contains("/")) {
                        List<String> parts = StrUtil.splitTrim(deptName, '/');
                        deptName = parts.isEmpty() ? null : parts.getLast();
                    }
                    if (deptName != null) {
                        deptNames.add(deptName);
                    }
                    row.setDeptName(deptName);
                    row.getResult().setDeptName(deptName);
                    row.getResult().setEmployeeNo(cn ? null : value(cells, "Employee No.", "Employee No", "Employee Number", "员工工号", "工号"));
                    row.getResult().setChineseName(cn ? value(cells, "*姓名") : value(cells, "Chinese Name", "*Chinese Name", "中文姓名", "*中文姓名"));
                    row.getResult().setEnglishName(cn ? null : value(cells, "English Name", "*English Name", "英文姓名", "*英文姓名"));
                    row.getResult().setNationality(cn ? "Chinese" : value(cells, "Nationality", "*Nationality", "国籍", "*国籍"));
                    try {
                        PersonnelEmployeeDO employee = cn ? report.adaptEmployee(cells) : roster.adapt(cells);
                        row.setEmployee(employee);
                        if (!cn) {
                            row.setHasAreaColumn(roster.hasAreaHeader(cells));
                            row.setHasPlantColumn(roster.hasPlantHeader(cells));
                            employee.setPlant(PersonnelCodeNormalizeUtils.resolvePlant(employee.getPlant(), plantDicts));
                        }
                        PersonnelCodeNormalizeUtils.normalizeCodes(employee, areas);
                        employee.setEmployeeNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(employee.getEmployeeNo()));
                        employee.setChinaIdNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(employee.getChinaIdNo()));
                        if (!cn && "Chinese".equals(employee.getNationality()) && StrUtil.isBlank(employee.getChinaIdNo())) {
                            throw new IllegalArgumentException("中国籍人员必须填写中国身份证号");
                        }
                        validateChinaIdChecksum(employee.getChinaIdNo());
                        employee.setPassportNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(employee.getPassportNo()));
                        employee.setLocalIdNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(employee.getLocalIdNo()));
                        row.getResult().setEmployeeNo(employee.getEmployeeNo());
                        row.getResult().setChineseName(employee.getChineseName());
                        row.getResult().setEnglishName(employee.getEnglishName());
                        row.getResult().setNationality(employee.getNationality());
                        if (cn) {
                            PersonnelEmployeeCnProfileDO profile = report.adaptProfile(cells);
                            row.setProfile(profile);
                            profile.setPersonnelAttribute(attributes.getOrDefault(profile.getPersonnelAttribute(), profile.getPersonnelAttribute()));
                        }
                    } catch (ServiceException ex) {
                        invalid(row, ex.getMessage());
                    } catch (IllegalArgumentException ex) {
                        invalid(row, ex.getMessage());
                    } catch (RuntimeException ex) {
                        invalid(row, "字段、日期或部门无效");
                    }
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                }
            }).autoCloseStream(false).headRowNumber(0).sheet().doRead();
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException | IOException ex) {
            throw exception(IMPORT_FILE_INVALID);
        }
        if (rows.isEmpty()) {
            throw exception(IMPORT_FILE_INVALID);
        }
        Map<String, Long> depts = new HashMap<>();
        Set<String> ambiguousDepts = new HashSet<>();
        for (var dept : deptApi.getDeptListByNames(deptNames)) {
            if (depts.putIfAbsent(dept.getName(), dept.getId()) != null) {
                ambiguousDepts.add(dept.getName());
            }
        }
        Map<String, RuntimeException> attributeValidations = new HashMap<>();
        MatchData matches = prefetch(rows, List.of(), includeFuzzyMatch, Map.of(), Map.of(), Set.of());
        for (ImportRow row : rows) {
            if (ambiguousDepts.contains(row.getDeptName())) {
                invalid(row, "部门名称不唯一");
            }
            row.setResolvedDeptId(depts.get(row.getDeptName()));
            match(row, matches, scope);
            if ("INVALID".equals(row.getResult().getStatus())) {
                continue;
            }
            try {
                PersonnelEmployeeDO employee = row.getEmployee();
                employee.setDeptId(row.getResolvedDeptId() != null ? row.getResolvedDeptId()
                        : row.getMatched() != null ? row.getMatched().getDeptId() : defaultDeptId);
                if (employee.getDeptId() == null) {
                    throw new IllegalArgumentException("部门未匹配且未指定默认部门");
                }
                validateDepartment(employee.getDeptId(), departmentValidations);
                ValidationUtils.validate(validator, BeanUtils.toBean(employee, PersonnelEmployeeCreateReqVO.class));
                if (row.getProfile() != null) {
                    PersonnelCnProfileSaveReqVO vo = BeanUtils.toBean(row.getProfile(), PersonnelCnProfileSaveReqVO.class);
                    // shortcut: placeholder only satisfies @NotNull, use the real ID if preview adds employee-level validation.
                    vo.setEmployeeId(1L);
                    ValidationUtils.validate(validator, vo);
                    profileService.validateProfile(row.getProfile(), attributeValidations);
                }
            } catch (ServiceException | IllegalArgumentException ex) {
                invalid(row, ex.getMessage());
            } catch (RuntimeException ex) {
                invalid(row, "字段、日期或部门无效");
            }
        }
        Map<String, ImportRow> seen = new HashMap<>();
        Map<NameNationality, ImportRow> seenTriples = new HashMap<>();
        for (ImportRow row : rows) {
            if (row.getEmployee() == null) {
                continue;
            }
            boolean hasNaturalKey = false;
            for (String field : KEY_FIELDS) {
                Object key = ReflectUtil.getFieldValue(row.getEmployee(), field);
                if (key != null) {
                    hasNaturalKey = true;
                    ImportRow other = seen.putIfAbsent(field + ":" + key, row);
                    if (other != null) {
                        invalid(other, IMPORT_NATURAL_KEY_DUPLICATE.getMsg());
                        invalid(row, IMPORT_NATURAL_KEY_DUPLICATE.getMsg());
                    }
                }
            }
            if (!hasNaturalKey && !"INVALID".equals(row.getResult().getStatus())) {
                NameNationality triple = nameNationalityKey(row.getEmployee());
                if (triple != null) {
                    ImportRow other = seenTriples.putIfAbsent(triple, row);
                    if (other != null) {
                        invalid(other, "导入文件存在重复人员（姓名与国籍重复）");
                        invalid(row, "导入文件存在重复人员（姓名与国籍重复）");
                    }
                }
            }
        }
        return rows;
    }

    private void match(ImportRow row, MatchData data, DeptDataPermissionRespDTO scope) {
        if ("INVALID".equals(row.getResult().getStatus())) {
            return;
        }
        row.setMatched(null);
        var result = row.getResult();
        result.setEmployeeId(null);
        result.setEmployeeUpdateTime(null);
        result.setCnProfileUpdateTime(null);
        result.getCandidates().clear();
        List<PersonnelEmployeeDO> matches = naturalMatches(row.getEmployee(), data);
        for (String field : KEY_FIELDS) {
            Object key = ReflectUtil.getFieldValue(row.getEmployee(), field);
            if (key == null) {
                continue;
            }
            for (PersonnelEmployeeDO employee : matches) {
                if (key.equals(ReflectUtil.getFieldValue(employee, field))) {
                    if (!canAccessDepartment(employee, scope)) {
                        invalid(row, OUT_OF_SCOPE_REASON);
                        return;
                    }
                    row.setMatched(employee);
                    result.setEmployeeId(employee.getId());
                    result.setEmployeeUpdateTime(time(employee.getUpdateTime()));
                    PersonnelEmployeeCnProfileDO profile = data.profiles.get(employee.getId());
                    result.setCnProfileUpdateTime(profile == null ? null : time(profile.getUpdateTime()));
                    result.setStatus(identityDiffers(row.getEmployee(), employee) ? "IDENTITY_LOCKED_SKIP" : "UPDATE");
                    result.setReason("IDENTITY_LOCKED_SKIP".equals(result.getStatus())
                            ? IMPORT_IDENTITY_LOCKED.getMsg()
                            : "精确匹配已有人员（工号/证件号相同）");
                    return;
                }
            }
        }
        PersonnelEmployeeDO incoming = row.getEmployee();
        Map<Long, PersonnelEmployeeDO> candidateMap = new LinkedHashMap<>();
        boolean matchedTriple = false;
        boolean matchedCompany = false;
        NameNationality triple = nameNationalityKey(incoming);
        if (triple != null) {
            for (PersonnelEmployeeDO employee : data.tripleCandidates.getOrDefault(triple, List.of())) {
                if (canAccessDepartment(employee, scope)) {
                    candidateMap.putIfAbsent(employee.getId(), employee);
                    matchedTriple = true;
                }
            }
            if (!triple.chineseName().isEmpty()) {
                ChineseNationality cnKey = new ChineseNationality(triple.chineseName(), triple.nationality());
                for (PersonnelEmployeeDO employee : data.chineseOnlyCandidates.getOrDefault(cnKey, List.of())) {
                    String existingEn = normalizeIdentityText(employee.getEnglishName());
                    if ((triple.englishName().isEmpty() || existingEn.isEmpty()) && canAccessDepartment(employee, scope)) {
                        candidateMap.putIfAbsent(employee.getId(), employee);
                        matchedTriple = true;
                    }
                }
            }
        }
        String name = StrUtil.blankToDefault(incoming.getChineseName(), incoming.getEnglishName());
        List<PersonnelEmployeeDO> candidates = data.candidates.getOrDefault(new NameCompany(lower(name), lower(incoming.getCompany())), List.of());
        for (PersonnelEmployeeDO employee : candidates) {
            if (canAccessDepartment(employee, scope)) {
                candidateMap.putIfAbsent(employee.getId(), employee);
                matchedCompany = true;
            }
        }
        for (PersonnelEmployeeDO employee : candidateMap.values()) {
            var candidate = new PersonnelImportPreviewRespVO.Candidate();
            candidate.setEmployeeId(employee.getId());
            String candidateName = StrUtil.blankToDefault(employee.getChineseName(), employee.getEnglishName());
            candidate.setSummary(StrUtil.sub(candidateName, 0, 1) + "***");
            candidate.setDetail(candidateDetail(employee));
            candidate.setEmployeeUpdateTime(time(employee.getUpdateTime()));
            PersonnelEmployeeCnProfileDO profile = data.profiles.get(employee.getId());
            candidate.setCnProfileUpdateTime(profile == null ? null : time(profile.getUpdateTime()));
            result.getCandidates().add(candidate);
        }
        result.setStatus(result.getCandidates().isEmpty() ? "CREATE" : "CONFLICT_NEED_REVIEW");
        if (result.getCandidates().isEmpty()) {
            result.setReason(null);
        } else if (matchedTriple) {
            result.setReason("检测到重复人员（姓名与国籍一致），请选择处理方式");
        } else if (matchedCompany) {
            result.setReason("检测到疑似重复人员（姓名与所属公司一致），请选择处理方式");
        } else {
            result.setReason(IMPORT_CONFLICT_UNRESOLVED.getMsg());
        }
    }

    private void validateChinaIdChecksum(String id) {
        if (id == null || id.length() != 18) {
            return;
        }
        // Hutool also rejects invalid birth dates; legacy imports must retain the 出生年月 fallback.
        int[] weights = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};
        int sum = 0;
        if (id.matches("[0-9]{17}[0-9X]")) {
            for (int i = 0; i < weights.length; i++) {
                sum += (id.charAt(i) - '0') * weights[i];
            }
            if (id.charAt(17) == "10X98765432".charAt(sum % 11)) {
                return;
            }
        }
        throw new IllegalArgumentException("身份证校验码无效，单元格可能被设置为数字格式，请设为文本并核对原始身份证号码");
    }

    private void validateDepartment(Long deptId, Map<Long, RuntimeException> validations) {
        if (!validations.containsKey(deptId)) {
            RuntimeException failure = null;
            try {
                deptApi.validateDeptList(List.of(deptId));
            } catch (RuntimeException ex) {
                failure = ex;
            }
            validations.put(deptId, failure);
        }
        if (validations.get(deptId) != null) {
            throw validations.get(deptId);
        }
    }

    private boolean canAccessDepartment(PersonnelEmployeeDO employee, DeptDataPermissionRespDTO scope) {
        try {
            accessGuard.assertDepartmentScope(employee.getDeptId(), scope);
            return true;
        } catch (ServiceException ex) {
            if (!EMPLOYEE_WRITE_ACCESS_DENIED.getCode().equals(ex.getCode())) {
                throw ex;
            }
            return false;
        }
    }

    private void write(ImportRow row, MatchData data, Map<String, Object> plants) {
        PersonnelEmployeeDO employee = row.getEmployee();
        PersonnelEmployeeDO target = row.getMatched();
        if (target != null) {
            if (!row.isHasAreaColumn()) {
                employee.setArea(target.getArea());
            }
            if (!row.isHasPlantColumn()) {
                employee.setPlant(target.getPlant());
            }
        }
        employee.setPlant(PersonnelCodeNormalizeUtils.derivePlant(employee.getArea(), employee.getPlant(), plants));
        if (target == null) {
            employee.setDutyStatus(PersonnelCodeNormalizeUtils.normalizeDutyStatus(employee.getDutyStatus()));
            employee.setEmploymentStatus("ACTIVE");
            if (employee.getSex() == null) {
                employee.setSex(0);
            }
            employeeMapper.insert(employee);
        } else {
            employee.setId(target.getId());
            for (String field : IDENTITY_FIELDS) {
                Object before = ReflectUtil.getFieldValue(target, field);
                if (before != null && !("sex".equals(field) && Integer.valueOf(0).equals(before))) {
                    ReflectUtil.setFieldValue(employee, field, null);
                }
            }
            employeeMapper.update(employee, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PersonnelEmployeeDO>()
                    .eq(PersonnelEmployeeDO::getId, employee.getId())
                    .set(employee.getArea() == null, PersonnelEmployeeDO::getArea, null)
                    .set(employee.getPlant() == null, PersonnelEmployeeDO::getPlant, null));
            Integer sex = Integer.valueOf(0).equals(employee.getSex()) ? null : employee.getSex();
            if (target.getUserId() != null && (!Objects.equals(target.getDeptId(), employee.getDeptId())
                    || sex != null && !Objects.equals(target.getSex(), sex))) {
                adminUserApi.syncUserDeptAndSex(new AdminUserSyncOrgReqDTO().setUserId(target.getUserId())
                        .setDeptId(employee.getDeptId()).setSex(sex));
            }
        }
        if (row.getProfile() != null) {
            PersonnelEmployeeCnProfileDO profile = row.getProfile();
            profile.setEmployeeId(employee.getId());
            PersonnelEmployeeCnProfileDO old = data.profiles.get(employee.getId());
            if (old == null) {
                profileMapper.insert(profile);
            } else {
                profile.setId(old.getId());
                profileMapper.updateClearingNullableFields(profile);
            }
        } else if (target != null && employee.getLivingCamp() != null && "Chinese".equals(employee.getNationality())) {
            PersonnelEmployeeCnProfileDO profile = data.profiles.get(target.getId());
            if (profile != null && Boolean.TRUE.equals(profile.getIsInProjectCountry())) {
                PersonnelEmployeeCnProfileDO update = new PersonnelEmployeeCnProfileDO();
                update.setId(profile.getId());
                update.setReportedCampName(employee.getLivingCamp());
                profileMapper.updateById(update);
            }
        }
    }

    private MatchData prefetch(List<ImportRow> rows, List<Long> bindingIds, boolean includeFuzzyMatch,
                               Map<Long, PersonnelEmployeeDO> lockedEmployees,
                               Map<Long, PersonnelEmployeeCnProfileDO> lockedProfiles,
                               Set<Long> lockedIds) {
        MatchData data = new MatchData();
        data.employees.putAll(lockedEmployees);
        Set<NameCompany> names = new LinkedHashSet<>();
        Set<NameNationality> triples = new LinkedHashSet<>();
        Set<ChineseNationality> cnKeys = new LinkedHashSet<>();
        for (List<ImportRow> chunk : CollUtil.split(rows, 200)) {
            List<PersonnelEmployeeDO> incoming = chunk.stream()
                    .filter(row -> !"INVALID".equals(row.getResult().getStatus()) && row.getEmployee() != null)
                    .map(ImportRow::getEmployee).toList();
            List<PersonnelEmployeeDO> matched = employeeMapper.selectListByNaturalKeys(keys(incoming, "employeeNo"),
                    keys(incoming, "chinaIdNo"), keys(incoming, "passportNo"), keys(incoming, "localIdNo"));
            matched.forEach(employee -> {
                if (!lockedIds.contains(employee.getId())) {
                    data.employees.put(employee.getId(), employee);
                }
            });
            if (!includeFuzzyMatch) {
                continue;
            }
            Set<String> matchedKeys = new HashSet<>();
            KEY_FIELDS.forEach(field -> keys(matched, field).forEach(key -> matchedKeys.add(field + ":" + key)));
            for (PersonnelEmployeeDO employee : incoming) {
                // Natural-key matches never use name/company or triple review candidates.
                if (KEY_FIELDS.stream().anyMatch(field -> matchedKeys.contains(field + ":" + ReflectUtil.getFieldValue(employee, field)))) {
                    continue;
                }
                String name = lower(StrUtil.blankToDefault(employee.getChineseName(), employee.getEnglishName()));
                String company = lower(employee.getCompany());
                if (name != null && company != null) {
                    names.add(new NameCompany(name, company));
                }
                NameNationality triple = nameNationalityKey(employee);
                if (triple != null) {
                    triples.add(triple);
                    if (!triple.chineseName().isEmpty()) {
                        cnKeys.add(new ChineseNationality(triple.chineseName(), triple.nationality()));
                    }
                }
            }
        }
        Set<Long> fetchIds = new LinkedHashSet<>(bindingIds);
        if (includeFuzzyMatch && (!names.isEmpty() || !triples.isEmpty())) {
            for (PersonnelEmployeeDO indexRow : employeeMapper.selectDuplicateCheckIndex()) {
                if (data.employees.containsKey(indexRow.getId()) || lockedIds.contains(indexRow.getId())) {
                    continue;
                }
                boolean hit = false;
                NameNationality rowTriple = nameNationalityKey(indexRow);
                if (rowTriple != null) {
                    if (triples.contains(rowTriple)) {
                        hit = true;
                    } else if (!rowTriple.chineseName().isEmpty()
                            && cnKeys.contains(new ChineseNationality(rowTriple.chineseName(), rowTriple.nationality()))) {
                        hit = true;
                    }
                }
                if (!hit) {
                    String company = lower(indexRow.getCompany());
                    if (company != null) {
                        String cn = lower(indexRow.getChineseName());
                        String en = lower(indexRow.getEnglishName());
                        hit = (cn != null && names.contains(new NameCompany(cn, company)))
                                || (en != null && names.contains(new NameCompany(en, company)));
                    }
                }
                if (hit) {
                    fetchIds.add(indexRow.getId());
                }
            }
        }
        fetchIds.removeAll(data.employees.keySet());
        fetchIds.removeAll(lockedIds);
        for (List<Long> ids : CollUtil.split(new ArrayList<>(fetchIds), 500)) {
            employeeMapper.selectList(PersonnelEmployeeDO::getId, ids)
                    .forEach(employee -> data.employees.put(employee.getId(), employee));
        }
        for (PersonnelEmployeeDO employee : data.employees.values()) {
            for (String field : KEY_FIELDS) {
                Object key = ReflectUtil.getFieldValue(employee, field);
                if (key != null) {
                    data.naturalKeys.put(field + ":" + key, employee);
                }
            }
            NameNationality triple = nameNationalityKey(employee);
            if (triple != null) {
                data.tripleCandidates.computeIfAbsent(triple, k -> new ArrayList<>()).add(employee);
                if (!triple.chineseName().isEmpty()) {
                    data.chineseOnlyCandidates
                            .computeIfAbsent(new ChineseNationality(triple.chineseName(), triple.nationality()), k -> new ArrayList<>())
                            .add(employee);
                }
            }
            String company = lower(employee.getCompany());
            String chineseName = lower(employee.getChineseName());
            String englishName = lower(employee.getEnglishName());
            if (company != null) {
                if (chineseName != null) {
                    data.candidates.computeIfAbsent(new NameCompany(chineseName, company), k -> new ArrayList<>()).add(employee);
                }
                if (englishName != null && !Objects.equals(englishName, chineseName)) {
                    data.candidates.computeIfAbsent(new NameCompany(englishName, company), k -> new ArrayList<>()).add(employee);
                }
            }
        }
        if (includeFuzzyMatch) {
            data.profiles.putAll(lockedProfiles);
            List<Long> remainingProfileIds = data.employees.keySet().stream()
                    .filter(id -> !lockedIds.contains(id)).toList();
            for (List<Long> ids : CollUtil.split(remainingProfileIds, 500)) {
                profileMapper.selectList(PersonnelEmployeeCnProfileDO::getEmployeeId, ids)
                        .forEach(profile -> data.profiles.put(profile.getEmployeeId(), profile));
            }
        }
        return data;
    }

    private List<String> keys(List<PersonnelEmployeeDO> employees, String field) {
        return employees.stream().map(employee -> (String) ReflectUtil.getFieldValue(employee, field))
                .filter(Objects::nonNull).distinct().toList();
    }

    private List<PersonnelEmployeeDO> naturalMatches(PersonnelEmployeeDO employee, MatchData data) {
        return KEY_FIELDS.stream().map(field -> {
            Object key = ReflectUtil.getFieldValue(employee, field);
            return key == null ? null : data.naturalKeys.get(field + ":" + key);
        }).filter(Objects::nonNull).distinct().toList();
    }

    private boolean identityDiffers(PersonnelEmployeeDO incoming, PersonnelEmployeeDO old) {
        return IDENTITY_FIELDS.stream().anyMatch(field -> {
            Object before = ReflectUtil.getFieldValue(old, field);
            Object after = ReflectUtil.getFieldValue(incoming, field);
            if (before == null || after == null) {
                return false;
            }
            if ("sex".equals(field) && (Integer.valueOf(0).equals(before) || Integer.valueOf(0).equals(after))) {
                return false;
            }
            if ("chineseName".equals(field) || "englishName".equals(field)) {
                return !normalizeIdentityText(before.toString()).equals(normalizeIdentityText(after.toString()));
            }
            return !before.equals(after);
        });
    }

    private String candidateDetail(PersonnelEmployeeDO employee) {
        List<String> parts = new ArrayList<>();
        if (StrUtil.isNotBlank(employee.getEmployeeNo())) {
            parts.add(employee.getEmployeeNo());
        }
        if (StrUtil.isNotBlank(employee.getPosition())) {
            parts.add(employee.getPosition());
        }
        if (StrUtil.isNotBlank(employee.getCompany())) {
            parts.add(employee.getCompany());
        }
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    private String time(LocalDateTime value) {
        // Epoch-millis JSON would lose the database's sub-millisecond optimistic-lock precision.
        return value == null ? null : value.toString();
    }

    private String lower(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeIdentityText(String value) {
        return StrUtil.isBlank(value) ? "" : IDENTITY_SPACE_PATTERN.matcher(value.trim()).replaceAll(" ").toLowerCase(Locale.ROOT);
    }

    private NameNationality nameNationalityKey(PersonnelEmployeeDO employee) {
        if (employee == null) {
            return null;
        }
        String nationality = normalizeIdentityText(PersonnelCodeNormalizeUtils.normalizeNationality(employee.getNationality()));
        if (nationality.isEmpty()) {
            return null;
        }
        String chineseName = normalizeIdentityText(employee.getChineseName());
        String englishName = normalizeIdentityText(employee.getEnglishName());
        if (chineseName.isEmpty() && englishName.isEmpty()) {
            return null;
        }
        return new NameNationality(chineseName, englishName, nationality);
    }

    private String digest(MultipartFile file) throws IOException {
        try (InputStream stream = file.getInputStream()) {
            return DigestUtil.sha256Hex(stream);
        }
    }

    private void invalid(ImportRow row, String reason) {
        row.setMatched(null);
        row.getResult().setStatus("INVALID");
        row.getResult().setReason(reason);
        row.getResult().setEmployeeId(null);
        row.getResult().setEmployeeUpdateTime(null);
        row.getResult().setCnProfileUpdateTime(null);
        row.getResult().getCandidates().clear();
    }

    private void conflict(PersonnelImportCommitRespVO response, ImportRow row, String reason) {
        var conflict = new PersonnelImportCommitRespVO.Conflict();
        conflict.setRowIndex(row.getResult().getRowIndex());
        conflict.setReason(reason);
        response.getConflicts().add(conflict);
    }

    private record NameCompany(String name, String company) {
    }

    private record NameNationality(String chineseName, String englishName, String nationality) {
    }

    private record ChineseNationality(String chineseName, String nationality) {
    }

    private static class MatchData {
        private final Map<Long, PersonnelEmployeeDO> employees = new LinkedHashMap<>();
        private final Map<String, PersonnelEmployeeDO> naturalKeys = new HashMap<>();
        private final Map<NameCompany, List<PersonnelEmployeeDO>> candidates = new HashMap<>();
        private final Map<NameNationality, List<PersonnelEmployeeDO>> tripleCandidates = new HashMap<>();
        private final Map<ChineseNationality, List<PersonnelEmployeeDO>> chineseOnlyCandidates = new HashMap<>();
        private final Map<Long, PersonnelEmployeeCnProfileDO> profiles = new HashMap<>();
    }

    @Data
    private static class ImportRow {
        private PersonnelImportPreviewRespVO.Row result = new PersonnelImportPreviewRespVO.Row();
        private PersonnelEmployeeDO employee;
        private PersonnelEmployeeCnProfileDO profile;
        private PersonnelEmployeeDO matched;
        private String deptName;
        private Long resolvedDeptId;
        private boolean hasAreaColumn;
        private boolean hasPlantColumn;
        private boolean skip;
    }
}
