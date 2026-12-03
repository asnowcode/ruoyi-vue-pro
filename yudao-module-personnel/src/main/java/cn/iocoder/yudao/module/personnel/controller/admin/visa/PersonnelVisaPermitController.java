package cn.iocoder.yudao.module.personnel.controller.admin.visa;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.personnel.controller.admin.visa.vo.*;
import cn.iocoder.yudao.module.personnel.service.visa.PersonnelVisaPermitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 签证许可")
@RestController
@RequestMapping("/personnel/visa-permit")
@Validated
public class PersonnelVisaPermitController {

    @Resource private PersonnelVisaPermitService visaPermitService;

    @GetMapping("/list-by-employee")
    @Operation(summary = "获得员工签证许可列表")
    @PreAuthorize("@ss.hasPermission('personnel:visa:query')")
    public CommonResult<List<PersonnelVisaPermitRespVO>> getVisaPermitListByEmployee(@RequestParam("employeeId") @Positive Long employeeId) {
        return success(BeanUtils.toBean(visaPermitService.getVisaPermitListByEmployee(employeeId), PersonnelVisaPermitRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得签证许可分页")
    @PreAuthorize("@ss.hasPermission('personnel:visa:query')")
    public CommonResult<PageResult<PersonnelVisaPermitRespVO>> getVisaPermitPage(@Valid PersonnelVisaPermitPageReqVO reqVO) {
        return success(BeanUtils.toBean(visaPermitService.getVisaPermitPage(reqVO), PersonnelVisaPermitRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "创建签证许可")
    @PreAuthorize("@ss.hasPermission('personnel:visa:create')")
    public CommonResult<Long> createVisaPermit(@Valid @RequestBody PersonnelVisaPermitSaveReqVO reqVO) {
        return success(visaPermitService.createVisaPermit(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新签证许可")
    @PreAuthorize("@ss.hasPermission('personnel:visa:update')")
    public CommonResult<Boolean> updateVisaPermit(@Valid @RequestBody PersonnelVisaPermitSaveReqVO reqVO) {
        visaPermitService.updateVisaPermit(reqVO);
        return success(true);
    }

    @PutMapping("/promote")
    @Operation(summary = "切换当前签证许可")
    @PreAuthorize("@ss.hasPermission('personnel:visa:promote')")
    public CommonResult<Boolean> promoteVisaPermit(@RequestParam("id") @Positive Long id) {
        visaPermitService.promoteVisaPermit(id);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除签证许可")
    @PreAuthorize("@ss.hasPermission('personnel:visa:delete')")
    public CommonResult<Boolean> deleteVisaPermit(@RequestParam("id") @Positive Long id) {
        visaPermitService.deleteVisaPermit(id);
        return success(true);
    }

    @PostMapping("/trigger-expiry-alert")
    @Operation(summary = "触发当前租户签证到期预警")
    @PreAuthorize("@ss.hasPermission('personnel:visa:trigger-alert')")
    public CommonResult<PersonnelVisaPermitService.ExpiryAlertResult> triggerExpiryAlert() {
        return success(visaPermitService.scanAndNotifyExpiringPermits());
    }
}
