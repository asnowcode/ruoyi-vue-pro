package cn.iocoder.yudao.module.personnel.controller.admin.topology;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.personnel.controller.admin.topology.vo.*;
import cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/personnel/topology")
public class PersonnelTopologyController {
    @Resource private PersonnelDictTopologyService topologyService;

    @GetMapping("/areas")
    @PreAuthorize("@ss.hasPermission('personnel:employee:query')")
    public CommonResult<List<PersonnelAreaTopologyRespVO>> getAreas() {
        return success(topologyService.getAreas().stream().map(area -> new PersonnelAreaTopologyRespVO(
                area.areaCode(), area.plantCode(), area.workLocations())).toList());
    }

    @GetMapping("/positions")
    @PreAuthorize("@ss.hasPermission('personnel:employee:query')")
    public CommonResult<List<PersonnelPositionTopologyRespVO>> getPositions() {
        return success(topologyService.getPositions().stream().map(position -> new PersonnelPositionTopologyRespVO(
                position.deptId(), position.positionName(), position.defaultSectionDeptId(),
                position.allowedSectionDeptIds(), position.sectionCode(), position.sectionName())).toList());
    }

    @GetMapping("/certificates")
    @PreAuthorize("@ss.hasPermission('personnel:employee:query')")
    public CommonResult<List<PersonnelCertificateTopologyRespVO>> getCertificates() {
        return success(topologyService.getCertificates().stream().map(cert -> new PersonnelCertificateTopologyRespVO(
                cert.code(), cert.name(), cert.englishName(), cert.sort())).toList());
    }
}
