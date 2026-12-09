package cn.iocoder.yudao.module.personnel.controller.admin.transfer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.personnel.controller.admin.transfer.vo.*;
import cn.iocoder.yudao.module.personnel.service.transfer.PersonnelTransferService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/personnel/transfer")
@Validated
public class PersonnelTransferController {
    @Resource private PersonnelTransferService transferService;

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('personnel:transfer:create')")
    public CommonResult<String> createTransfer(@Valid @RequestBody PersonnelTransferCreateReqVO req) {
        return success(transferService.createBatchTransfer(req));
    }

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('personnel:transfer:query')")
    public CommonResult<PageResult<PersonnelTransferRespVO>> getTransferPage(@Valid PersonnelTransferPageReqVO req) {
        return success(transferService.getTransferPage(req));
    }

    @PutMapping("/accept")
    @PreAuthorize("@ss.hasPermission('personnel:transfer:accept')")
    public CommonResult<Boolean> acceptTransfer(@Valid @RequestBody PersonnelTransferActionReqVO req) {
        transferService.acceptTransfer(req);
        return success(true);
    }

    @PutMapping("/reject")
    @PreAuthorize("@ss.hasPermission('personnel:transfer:reject')")
    public CommonResult<Boolean> rejectTransfer(@Valid @RequestBody PersonnelTransferRejectReqVO req) {
        transferService.rejectTransfer(req);
        return success(true);
    }

    @PutMapping("/cancel")
    @PreAuthorize("@ss.hasPermission('personnel:transfer:cancel')")
    public CommonResult<Boolean> cancelTransfer(@RequestParam @Positive Long id) {
        transferService.cancelTransfer(id);
        return success(true);
    }

    @PutMapping("/force-cancel")
    @PreAuthorize("@ss.hasPermission('personnel:transfer:force-cancel')")
    public CommonResult<Boolean> forceCancelTransfer(@Valid @RequestBody PersonnelTransferRejectReqVO req) {
        transferService.forceCancelTransfer(req);
        return success(true);
    }
}
