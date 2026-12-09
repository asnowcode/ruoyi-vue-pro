package cn.iocoder.yudao.module.personnel.controller.admin.employee;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.idempotent.core.annotation.Idempotent;
import cn.iocoder.yudao.framework.idempotent.core.keyresolver.impl.UserIdempotentKeyResolver;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.UserRateLimiterKeyResolver;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.service.employee.PersonnelEmployeeService;
import cn.iocoder.yudao.module.personnel.service.excel.PersonnelImportService;
import cn.iocoder.yudao.module.personnel.service.excel.PersonnelEmployeeExportUtils;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/personnel/employee")
@Validated
public class PersonnelEmployeeController {
    @Resource private PersonnelEmployeeService employeeService;
    @Resource private PersonnelImportService importService;
    @Resource private PersonnelScopeResolver scopeResolver;

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('personnel:employee:query')")
    @RateLimiter(time = 60, count = 30, keyResolver = UserRateLimiterKeyResolver.class)
    @LogRecord(type = "PERSONNEL 员工", subType = "查询花名册", bizNo = "0", success = "查询花名册第 {{#req.pageNo}} 页",
            condition = "{{#supervisorAudit ?: false}}")
    public CommonResult<PageResult<PersonnelEmployeePageRespVO>> getEmployeePage(@Valid PersonnelEmployeePageReqVO req) {
        // 翻页审计只针对现场监督（Deny Overrides 刷表风险），其余角色的高频读不写 operate log
        if (scopeResolver.resolve().supervisorDeny()) {
            LogRecordContext.putVariable("supervisorAudit", true);
        }
        return success(employeeService.getEmployeePage(req));
    }

    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('personnel:employee:query')")
    public CommonResult<PersonnelEmployeeDetailRespVO> getEmployee(@RequestParam @Positive Long id) {
        return success(employeeService.getEmployee(id));
    }

    @GetMapping("/summary")
    @PreAuthorize("@ss.hasPermission('personnel:employee:query')")
    public CommonResult<PersonnelSummaryRespVO> getSummary(@RequestParam(required = false) Long deptId,
            @RequestParam(required = false) String plant, @RequestParam(required = false) String area) {
        return success(employeeService.getSummary(deptId, plant, area));
    }

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('personnel:employee:create')")
    public CommonResult<Long> createEmployee(@Valid @RequestBody PersonnelEmployeeCreateReqVO req) {
        return success(employeeService.createEmployee(req));
    }

    @PutMapping("/update")
    @PreAuthorize("@ss.hasPermission('personnel:employee:update')")
    public CommonResult<Boolean> updateEmployee(@Valid @RequestBody PersonnelEmployeeUpdateReqVO req) {
        employeeService.updateEmployee(req);
        return success(true);
    }

    @PutMapping("/demobilize")
    @PreAuthorize("@ss.hasPermission('personnel:employee:demobilize')")
    public CommonResult<Boolean> demobilizeEmployee(@RequestParam @Positive Long id) {
        employeeService.demobilizeEmployee(id);
        return success(true);
    }

    @PutMapping("/reactivate")
    @PreAuthorize("@ss.hasPermission('personnel:employee:reactivate')")
    public CommonResult<Boolean> reactivateEmployee(@RequestParam @Positive Long id) {
        employeeService.reactivateEmployee(id);
        return success(true);
    }

    @DeleteMapping("/delete")
    @PreAuthorize("@ss.hasPermission('personnel:employee:delete')")
    public CommonResult<Boolean> deleteEmployee(@RequestParam @Positive Long id) {
        employeeService.deleteEmployee(id);
        return success(true);
    }

    @PostMapping("/import/preview")
    @PreAuthorize("@ss.hasPermission('personnel:employee:import')")
    public CommonResult<PersonnelImportPreviewRespVO> previewImport(@RequestParam MultipartFile file) throws IOException {
        return success(importService.previewImport(file));
    }

    @PostMapping("/import/commit")
    @Idempotent(keyResolver = UserIdempotentKeyResolver.class)
    @PreAuthorize("@ss.hasPermission('personnel:employee:import')")
    public CommonResult<PersonnelImportCommitRespVO> commitImport(@RequestParam MultipartFile file,
            @RequestParam @Pattern(regexp = "[a-f0-9]{64}") String expectedFileSha256) throws IOException {
        return success(importService.commitImport(file, expectedFileSha256));
    }

    @GetMapping("/import/template")
    @PreAuthorize("@ss.hasPermission('personnel:employee:import')")
    public void downloadImportTemplate(HttpServletResponse response) throws IOException {
        PersonnelEmployeeExportUtils.writeTemplate(response);
    }

    @GetMapping("/export")
    @PreAuthorize("@ss.hasPermission('personnel:employee:export')")
    public void exportRoster(@Valid PersonnelEmployeePageReqVO req, HttpServletResponse response) throws IOException {
        employeeService.exportRoster(req, response);
    }
}
