package cn.iocoder.yudao.module.personnel.controller.admin.cnprofile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo.PersonnelCnProfileRespVO;
import cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo.PersonnelCnProfileSaveReqVO;
import cn.iocoder.yudao.module.personnel.service.cnprofile.PersonnelCnProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 中方人员档案")
@RestController
@RequestMapping("/personnel/cn-profile")
@Validated
public class PersonnelCnProfileController {

    @Resource
    private PersonnelCnProfileService cnProfileService;

    @GetMapping("/get-by-employee")
    @Operation(summary = "获得中方员工脱敏档案")
    @PreAuthorize("@ss.hasPermission('personnel:cn-profile:query')")
    public CommonResult<PersonnelCnProfileRespVO> getCnProfileByEmployee(@RequestParam("employeeId") @Positive Long employeeId) {
        return success(BeanUtils.toBean(cnProfileService.getCnProfileByEmployee(employeeId), PersonnelCnProfileRespVO.class));
    }

    @PutMapping("/save")
    @Operation(summary = "保存中方员工档案")
    @PreAuthorize("@ss.hasPermission('personnel:cn-profile:save')")
    public CommonResult<Boolean> saveCnProfile(@Valid @RequestBody PersonnelCnProfileSaveReqVO reqVO) {
        cnProfileService.saveCnProfile(reqVO);
        return success(true);
    }

    @GetMapping("/export-cn-report")
    @Operation(summary = "导出中方上报表")
    @PreAuthorize("@ss.hasPermission('personnel:employee:export-cn-report')")
    public void exportCnReport(HttpServletResponse response) throws IOException {
        cnProfileService.exportCnReport(response);
    }

}
