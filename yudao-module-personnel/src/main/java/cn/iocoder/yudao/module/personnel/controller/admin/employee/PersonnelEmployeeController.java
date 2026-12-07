package cn.iocoder.yudao.module.personnel.controller.admin.employee;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.personnel.service.excel.PersonnelImportService;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.service.employee.PersonnelEmployeeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

import java.util.HashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 人员花名册")
@RestController
@RequestMapping("/personnel/employee")
@Validated
public class PersonnelEmployeeController {

    @Resource
    private PersonnelEmployeeService employeeService;

    @Resource
    private PersonnelImportService importService;

    @PostMapping("/import/preview")
    @Operation(summary = "预检员工 Excel 导入")
    @PreAuthorize("@ss.hasPermission('personnel:employee:import') and @ss.hasPermission('personnel:employee:query-sensitive')")
    public CommonResult<PersonnelImportPreviewRespVO> previewImport(@RequestParam MultipartFile file,
            @RequestParam String templateType, @RequestParam(required = false) Long defaultDeptId) throws IOException {
        return success(importService.previewImport(file, templateType, defaultDeptId));
    }

    @PostMapping("/import/commit")
    @Operation(summary = "原子提交员工 Excel 导入")
    @PreAuthorize("@ss.hasPermission('personnel:employee:import') and @ss.hasPermission('personnel:employee:query-sensitive')")
    public CommonResult<PersonnelImportCommitRespVO> commitImport(@RequestParam MultipartFile file,
            @RequestParam String templateType, @RequestParam(required = false) Long defaultDeptId,
            @RequestParam String commitPayloadJson) throws IOException {
        return success(importService.commitImport(file, templateType, defaultDeptId,
                JsonUtils.parseObject(commitPayloadJson, PersonnelImportCommitReqVO.class)));
    }

    @PostMapping("/create")
    @Operation(summary = "创建员工")
    @PreAuthorize("@ss.hasPermission('personnel:employee:create')")
    public CommonResult<Long> createEmployee(@Valid @RequestBody PersonnelEmployeeCreateReqVO reqVO) {
        return success(employeeService.createEmployee(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "人事编辑员工")
    @PreAuthorize("@ss.hasPermission('personnel:employee:hr-edit')")
    public CommonResult<Boolean> updateEmployee(@Valid @RequestBody PersonnelEmployeeUpdateReqVO reqVO) {
        employeeService.updateEmployee(reqVO);
        return success(true);
    }

    @PutMapping("/site-update")
    @Operation(summary = "现场经理更新员工")
    @PreAuthorize("@ss.hasPermission('personnel:employee:site-update')")
    public CommonResult<Boolean> siteUpdateEmployee(@Valid @RequestBody PersonnelEmployeeSiteUpdateReqVO reqVO) {
        employeeService.siteUpdateEmployee(reqVO);
        return success(true);
    }

    @PutMapping("/correct-identity")
    @Operation(summary = "纠正员工身份信息")
    @PreAuthorize("@ss.hasPermission('personnel:employee:correct-identity')")
    public CommonResult<Boolean> correctIdentity(@Valid @RequestBody PersonnelEmployeeIdentityCorrectReqVO reqVO) {
        employeeService.correctIdentity(reqVO);
        return success(true);
    }

    @PutMapping("/demobilize")
    @Operation(summary = "员工撤场")
    @PreAuthorize("@ss.hasPermission('personnel:employee:demobilize')")
    public CommonResult<Boolean> demobilizeEmployee(@RequestParam("id") @Positive Long id) {
        employeeService.demobilizeEmployee(id);
        return success(true);
    }

    @PutMapping("/reactivate")
    @Operation(summary = "员工返场")
    @PreAuthorize("@ss.hasPermission('personnel:employee:reactivate')")
    public CommonResult<Boolean> reactivateEmployee(@RequestParam("id") @Positive Long id) {
        employeeService.reactivateEmployee(id);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "软删除员工及子表")
    @PreAuthorize("@ss.hasPermission('personnel:employee:delete')")
    public CommonResult<Boolean> deleteEmployee(@RequestParam("id") @Positive Long id) {
        employeeService.deleteEmployee(id);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得员工分页")
    @PreAuthorize("@ss.hasPermission('personnel:employee:query')")
    public CommonResult<PageResult<PersonnelEmployeePageRespVO>> getEmployeePage(@Valid PersonnelEmployeePageReqVO reqVO) {
        PageResult<PersonnelEmployeeDO> page = employeeService.getEmployeePage(reqVO);
        PageResult<PersonnelEmployeePageRespVO> response = BeanUtils.toBean(page, PersonnelEmployeePageRespVO.class);
        Map<Long, String> deptPaths = new HashMap<>();
        response.getList().forEach(employee -> employee.setDeptPath(
                deptPaths.computeIfAbsent(employee.getDeptId(), employeeService::getDeptPath)));
        return success(response);
    }

    @GetMapping("/export-dept-summary")
    @Operation(summary = "导出部门人员汇总及团队明细")
    @PreAuthorize("@ss.hasPermission('personnel:employee:export-dept-summary')")
    public void exportDeptSummary(@RequestParam("deptId") @Positive Long deptId,
                                  HttpServletResponse response) throws IOException {
        employeeService.exportDeptSummary(deptId, response);
    }

    @GetMapping("/export")
    @Operation(summary = "导出脱敏人员花名册")
    @PreAuthorize("@ss.hasPermission('personnel:employee:export')")
    public void exportEmployees(@Valid PersonnelEmployeePageReqVO reqVO,
                                HttpServletResponse response) throws IOException {
        employeeService.exportEmployees(reqVO, response);
    }

    @GetMapping("/export-sensitive")
    @Operation(summary = "导出全量明文人员花名册")
    @PreAuthorize("@ss.hasPermission('personnel:employee:export-sensitive') and @ss.hasPermission('personnel:employee:query-sensitive')")
    public void exportSensitiveEmployees(@Valid PersonnelEmployeePageReqVO reqVO,
                                         HttpServletResponse response) throws IOException {
        employeeService.exportSensitiveEmployees(reqVO, response);
    }

    @GetMapping("/dept-summary")
    @Operation(summary = "获得部门人员汇总")
    @PreAuthorize("@ss.hasPermission('personnel:employee:query')")
    public CommonResult<PersonnelDeptSummaryRespVO> getDeptSummary(@RequestParam("deptId") @Positive Long deptId) {
        return success(employeeService.getDeptSummary(deptId));
    }

    @GetMapping("/get")
    @Operation(summary = "获得员工脱敏详情")
    @PreAuthorize("@ss.hasPermission('personnel:employee:query')")
    public CommonResult<PersonnelEmployeeDetailRespVO> getEmployee(@RequestParam("id") @Positive Long id) {
        PersonnelEmployeeDetailRespVO response = BeanUtils.toBean(employeeService.getEmployee(id), PersonnelEmployeeDetailRespVO.class);
        response.setDeptPath(employeeService.getDeptPath(response.getDeptId()));
        return success(response);
    }

    @GetMapping("/get-sensitive")
    @Operation(summary = "查看员工敏感信息")
    @PreAuthorize("@ss.hasPermission('personnel:employee:query-sensitive')")
    public CommonResult<PersonnelEmployeeSensitiveRespVO> getSensitiveEmployee(@RequestParam("id") @Positive Long id) {
        return success(employeeService.getSensitiveEmployee(id));
    }

    @PostMapping("/provision-account")
    @Operation(summary = "为员工开通系统账号")
    @PreAuthorize("@ss.hasPermission('personnel:employee:manage-account')")
    public CommonResult<Long> provisionSystemAccount(@Valid @RequestBody PersonnelProvisionAccountReqVO reqVO) {
        return success(employeeService.provisionSystemAccount(reqVO));
    }

    @PostMapping("/bind-account")
    @Operation(summary = "绑定已有系统账号")
    @PreAuthorize("@ss.hasPermission('personnel:employee:manage-account')")
    public CommonResult<Boolean> bindSystemAccount(@Valid @RequestBody PersonnelBindAccountReqVO reqVO) {
        employeeService.bindSystemAccount(reqVO);
        return success(true);
    }

    @PostMapping("/unbind-account")
    @Operation(summary = "解除系统账号绑定")
    @PreAuthorize("@ss.hasPermission('personnel:employee:manage-account')")
    public CommonResult<Boolean> unbindSystemAccount(@Valid @RequestBody PersonnelUnbindAccountReqVO reqVO) {
        employeeService.unbindSystemAccount(reqVO);
        return success(true);
    }

}
