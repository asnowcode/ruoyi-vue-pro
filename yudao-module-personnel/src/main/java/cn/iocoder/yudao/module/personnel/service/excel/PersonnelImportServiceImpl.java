package cn.iocoder.yudao.module.personnel.service.excel;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.transfer.PersonnelTransferMapper;
import cn.iocoder.yudao.module.personnel.enums.EmploymentStatusEnum;
import cn.iocoder.yudao.module.personnel.service.employee.PersonnelEmployeeService;
import cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyService;
import cn.iocoder.yudao.module.personnel.util.PersonnelCodeNormalizeUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import lombok.Data;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.read.listener.ReadListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.personnel.enums.LogRecordConstants.*;
import static cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter.*;

@Service
public class PersonnelImportServiceImpl implements PersonnelImportService {
    @Resource private PersonnelEmployeeMapper employeeMapper;
    @Resource private PersonnelTransferMapper transferMapper;
    @Resource private PersonnelAccessGuard accessGuard;
    @Resource private PersonnelEmployeeService employeeService;
    @Resource private PersonnelDictTopologyService topologyService;

    @Override
    public PersonnelImportPreviewRespVO previewImport(MultipartFile file) throws IOException {
        accessGuard.assertCanImport();
        byte[] bytes = readFile(file);
        return DataPermissionUtils.executeIgnore(() -> {
            var result = new PersonnelImportPreviewRespVO();
            result.setFileSha256(digest(bytes));
            validate(parse(bytes, result), result, false);
            return result;
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_EMPLOYEE_TYPE, subType = PERSONNEL_IMPORT_COMMIT_SUB_TYPE, bizNo = "0",
            success = "导入文件 {{#fileSha256}}，新增 {{#createdCount}}，更新 {{#updatedCount}}")
    public PersonnelImportCommitRespVO commitImport(MultipartFile file, String expectedFileSha256) throws IOException {
        accessGuard.assertCanImport();
        byte[] bytes = readFile(file);
        String sha = digest(bytes);
        if (!sha.equals(expectedFileSha256)) {
            throw exception(IMPORT_SHA256_MISMATCH);
        }
        return DataPermissionUtils.executeIgnore(() -> {
            var preview = new PersonnelImportPreviewRespVO();
            var rows = parse(bytes, preview);
            validate(rows, preview, true);
            if (!preview.isValid()) {
                throw exception(IMPORT_CONFLICT_UNRESOLVED);
            }
            var creates = rows.stream().filter(row -> row.getEmployee().getId() == null).map(Row::getEmployee).toList();
            try {
                employeeMapper.insertBatch(creates);
            } catch (DuplicateKeyException ex) {
                // 与并发创建/导入撞 uk_pe_employee_no 唯一索引时给出业务错误
                throw exception(EMPLOYEE_NO_DUPLICATE);
            }
            for (var row : rows) {
                if (!row.isExisting()) {
                    continue;
                }
                var employee = row.getEmployee();
                employeeMapper.update(employee, new LambdaUpdateWrapper<PersonnelEmployeeDO>()
                        .eq(PersonnelEmployeeDO::getId, employee.getId())
                        .set(employee.getPlant() == null, PersonnelEmployeeDO::getPlant, null)
                        .set(row.isClearCertificates(), PersonnelEmployeeDO::getCertificates, null));
            }
            var response = new PersonnelImportCommitRespVO();
            response.setCreatedCount(preview.getCreateCount());
            response.setUpdatedCount(preview.getUpdateCount());
            LogRecordContext.putVariable("fileSha256", sha);
            LogRecordContext.putVariable("createdCount", response.getCreatedCount());
            LogRecordContext.putVariable("updatedCount", response.getUpdatedCount());
            return response;
        });
    }

    private byte[] readFile(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw exception(IMPORT_FILE_INVALID);
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw exception(IMPORT_FILE_TOO_LARGE);
        }
        return file.getBytes();
    }

    private List<Row> parse(byte[] bytes, PersonnelImportPreviewRespVO result) {
        var rows = new ArrayList<Row>();
        var adapter = new RosterGeneralExcelAdapter();
        try {
            FesodSheet.read(new java.io.ByteArrayInputStream(bytes), new ReadListener<Map<Integer, String>>() {
                private final Map<Integer, List<String>> headers = new LinkedHashMap<>();
                private int headerRows;
                private boolean headerValidated;

                @Override
                public void invoke(Map<Integer, String> cells, AnalysisContext context) {
                    if (cells.values().stream().allMatch(StrUtil::isBlank)) {
                        return;
                    }
                    if (headerRows < 2 && adapter.isHeader(cells)) {
                        for (var cell : cells.entrySet()) {
                            headers.computeIfAbsent(cell.getKey(), key -> new ArrayList<>()).add(cell.getValue());
                        }
                        headerRows++;
                        return;
                    }
                    if (headerRows != 2 || headers.size() < IMPORT_CHINESE_HEADERS.size() - 1 || headers.size() > CHINESE_HEADERS.size()) {
                        throw exception(IMPORT_FILE_INVALID);
                    }
                    if (!headerValidated) {
                        Set<String> allHeaders = headers.values().stream().flatMap(Collection::stream)
                                .map(RosterGeneralExcelAdapter::normalizeHeader).collect(Collectors.toSet());
                        Set<String> allowedHeaders = new HashSet<>();
                        CHINESE_HEADERS.forEach(h -> allowedHeaders.add(normalizeHeader(h)));
                        ENGLISH_HEADERS.forEach(h -> allowedHeaders.add(normalizeHeader(h)));
                        for (List<String> colNames : headers.values()) {
                            boolean matched = colNames.stream()
                                    .map(RosterGeneralExcelAdapter::normalizeHeader)
                                    .anyMatch(allowedHeaders::contains);
                            if (!matched) {
                                throw exception(IMPORT_FILE_INVALID);
                            }
                        }
                        for (int i = 0; i < IMPORT_CHINESE_HEADERS.size(); i++) {
                            String cn = IMPORT_CHINESE_HEADERS.get(i);
                            if ("持证情况".equals(cn)) {
                                continue; // 可选列，兼容不含持证情况的旧模板
                            }
                            if (!allHeaders.contains(normalizeHeader(cn))
                                    && !allHeaders.contains(normalizeHeader(IMPORT_ENGLISH_HEADERS.get(i)))) {
                                throw exception(IMPORT_FILE_INVALID);
                            }
                        }
                        headerValidated = true;
                    }
                    if (rows.size() + result.getErrors().size() == 5000) {
                        throw exception(IMPORT_ROW_LIMIT_EXCEEDED);
                    }
                    int index = context.readRowHolder().getRowIndex() + 1;
                    var raw = new LinkedHashMap<String, String>();
                    headers.forEach((column, names) -> names.forEach(name -> raw.put(name, cells.get(column))));
                    try {
                        var row = new Row();
                        row.setIndex(index);
                        row.setEmployee(adapter.adapt(raw));
                        row.setDepartment(value(raw, "Department", "所属部门"));
                        row.setSection(value(raw, "Section", "Section（路）"));
                        rows.add(row);
                    } catch (IllegalArgumentException | java.time.DateTimeException | ServiceException ex) {
                        issue(result, index, ex);
                    }
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) { }
            }).autoCloseStream(true).headRowNumber(0).sheet().doRead();
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof ServiceException serviceException) {
                    throw serviceException;
                }
            }
            throw exception(IMPORT_FILE_INVALID);
        }
        if (rows.isEmpty() && result.getErrors().isEmpty()) {
            throw exception(IMPORT_FILE_INVALID);
        }
        return rows;
    }

    private void validate(List<Row> rows, PersonnelImportPreviewRespVO result, boolean lock) {
        // Topology and the 100 dept subtree load once per request inside loadSnapshot(), before any
        // FOR UPDATE row locks, so bulk import runs zero per-row DeptApi/ConfigApi queries while holding locks.
        // Departments resolve only inside the 尼日尔公司 100 subtree so any department outside it
        // can never collide with the canonical organization tree.
        var topology = topologyService.loadSnapshot();
        var departments = topology.departments().values();
        rows.forEach(row -> {
            row.getEmployee().setEmployeeNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(row.getEmployee().getEmployeeNo()));
            row.getEmployee().setPassportNo(PersonnelCodeNormalizeUtils.normalizeNaturalKey(row.getEmployee().getPassportNo()));
        });
        var employeeNos = rows.stream().map(row -> row.getEmployee().getEmployeeNo()).filter(Objects::nonNull).distinct().toList();
        List<PersonnelEmployeeDO> stored = lock && !employeeNos.isEmpty()
                ? employeeMapper.selectListForUpdate(new LambdaQueryWrapper<PersonnelEmployeeDO>()
                        .in(PersonnelEmployeeDO::getEmployeeNo, employeeNos).orderByAsc(PersonnelEmployeeDO::getId))
                : employeeMapper.selectListByEmployeeNos(employeeNos);
        var existing = stored.stream().collect(Collectors.toMap(PersonnelEmployeeDO::getEmployeeNo, employee -> employee));
        var pending = transferMapper.selectActivePendingEmployeeIds(stored.stream().map(PersonnelEmployeeDO::getId).toList());
        var passports = rows.stream().map(row -> row.getEmployee().getPassportNo()).filter(Objects::nonNull).distinct().toList();
        var passportOwners = passports.isEmpty() ? List.<PersonnelEmployeeDO>of()
                : employeeMapper.selectList(new LambdaQueryWrapper<PersonnelEmployeeDO>()
                        .select(PersonnelEmployeeDO::getId, PersonnelEmployeeDO::getPassportNo)
                        .in(PersonnelEmployeeDO::getPassportNo, passports));
        var seen = new HashSet<String>();
        var passportCounts = rows.stream().map(row -> row.getEmployee().getPassportNo()).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(passport -> passport, Collectors.counting()));
        for (var row : rows) {
            var employee = row.getEmployee();
            try {
                if (employee.getEmployeeNo() != null && !seen.add(employee.getEmployeeNo())) {
                    throw exception(IMPORT_NATURAL_KEY_DUPLICATE);
                }
                var old = existing.get(employee.getEmployeeNo());
                var parents = departments.stream().filter(dept -> Objects.equals(dept.getName(), row.getDepartment())
                        && Objects.equals(dept.getParentId(), PersonnelScopeResolver.ORG_ROOT_DEPT_ID)).toList();
                if (parents.size() != 1) {
                    throw new IllegalArgumentException("所属部门未匹配");
                }
                var department = parents.getFirst();
                employee.setDeptId(department.getId());
                if ("生产部".equals(department.getName())) {
                    if (row.getSection() != null) {
                        var sections = departments.stream().filter(dept -> Objects.equals(dept.getName(), row.getSection())
                                && Objects.equals(dept.getParentId(), department.getId())).toList();
                        if (sections.size() != 1) {
                            throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
                        }
                        employee.setDeptId(topology.resolvePositionSection(department.getId(), employee.getPosition(), sections.getFirst().getId()));
                    } else if (old != null && topology.isProductionSection(old.getDeptId())) {
                        // 空单元格更新保留库内原值（设计 4.1），并校验存量 Section 仍被该岗位允许
                        employee.setDeptId(topology.resolvePositionSection(old.getDeptId(), employee.getPosition(), null));
                    } else {
                        // 新建行的空 Section 沿用岗位默认 Section
                        employee.setDeptId(topology.resolvePositionSection(department.getId(), employee.getPosition(), null));
                    }
                }
                String rawCertificates = employee.getCertificates();
                employeeService.normalizeAndValidate(employee, topology);
                row.setClearCertificates(StrUtil.isNotBlank(rawCertificates) && employee.getCertificates() == null);
                accessGuard.assertCanWriteEmployee(employee.getDeptId(), employee.getPlant(), employee.getArea(), employee.getPersonnelType());
                if (old != null) {
                    // Check the stored scope before reporting any stored state.
                    accessGuard.assertCanWriteEmployee(old.getDeptId(), old.getPlant(), old.getArea(), old.getPersonnelType());
                    if (EmploymentStatusEnum.DEMOBILIZED.getStatus().equals(old.getEmploymentStatus())) {
                        throw exception(IMPORT_EMPLOYEE_DEMOBILIZED);
                    }
                    if (!Objects.equals(old.getArea(), employee.getArea())) {
                        throw exception(IMPORT_AREA_CHANGE_FORBIDDEN);
                    }
                    if (pending.contains(old.getId()) && !Objects.equals(old.getWorkLocation(), employee.getWorkLocation())) {
                        throw exception(EMPLOYEE_HAS_PENDING_TRANSFER);
                    }
                    var merged = new PersonnelEmployeeDO();
                    BeanUtil.copyProperties(old, merged);
                    BeanUtil.copyProperties(employee, merged, CopyOptions.create().ignoreNullValue());
                    merged.setPlant(employee.getPlant());
                    if (row.isClearCertificates()) {
                        merged.setCertificates(null);
                    }
                    // Clear inherited audit fields so DefaultDBFieldHandler.updateFill advances them.
                    merged.setUpdater(null);
                    merged.setUpdateTime(null);
                    row.setEmployee(merged);
                    row.setExisting(true);
                    result.setUpdateCount(result.getUpdateCount() + 1);
                } else {
                    employee.setEmploymentStatus(EmploymentStatusEnum.ACTIVE.getStatus());
                    result.setCreateCount(result.getCreateCount() + 1);
                }
                if (employee.getPassportNo() != null && (passportCounts.get(employee.getPassportNo()) > 1
                        || passportOwners.stream().anyMatch(owner -> Objects.equals(owner.getPassportNo(), employee.getPassportNo())
                        && (old == null || !Objects.equals(owner.getId(), old.getId()))))) {
                    result.getWarnings().add(new PersonnelImportPreviewRespVO.Issue(row.getIndex(), "PASSPORT_DUPLICATE", "护照号 / ID信息重复"));
                }
            } catch (IllegalArgumentException | java.time.DateTimeException | ServiceException ex) {
                issue(result, row.getIndex(), ex);
            }
        }
        result.setValid(result.getErrors().isEmpty());
    }

    private void issue(PersonnelImportPreviewRespVO result, int index, RuntimeException ex) {
        String code = "IMPORT_ROW_INVALID";
        String message = ex.getMessage();
        if (ex instanceof ServiceException serviceException) {
            code = switch (serviceException.getCode()) {
                case 1055100020, 1055100002 -> "IMPORT_OUT_OF_WRITE_SCOPE";
                case 1055115011 -> "IMPORT_EMPLOYEE_DEMOBILIZED";
                case 1055115013 -> "IMPORT_AREA_CHANGE_FORBIDDEN";
                case 1055100022 -> "EMPLOYEE_HAS_PENDING_TRANSFER";
                case 1055100024 -> "PHONE_FORMAT_INVALID";
                case 1055100025 -> "EMPLOYEE_POSITION_SECTION_MISMATCH";
                case 1055100027 -> "EMPLOYEE_CHINESE_NAME_REQUIRED";
                case 1055100026 -> "EMPLOYEE_AREA_LOCATION_MISMATCH";
                case 1055115002 -> "IMPORT_NATURAL_KEY_DUPLICATE";
                default -> "IMPORT_ROW_INVALID";
            };
            if ("IMPORT_OUT_OF_WRITE_SCOPE".equals(code)) {
                message = IMPORT_OUT_OF_WRITE_SCOPE.getMsg();
            }
        }
        result.getErrors().add(new PersonnelImportPreviewRespVO.Issue(index, code, message));
    }

    private static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Data
    private static class Row {
        private int index;
        private String department;
        private String section;
        private PersonnelEmployeeDO employee;
        private boolean existing;
        private boolean clearCertificates;
    }
}
