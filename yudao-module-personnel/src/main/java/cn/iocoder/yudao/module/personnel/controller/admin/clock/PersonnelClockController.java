package cn.iocoder.yudao.module.personnel.controller.admin.clock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.personnel.controller.admin.clock.vo.PersonnelClockRespVO;
import cn.iocoder.yudao.module.personnel.util.PersonnelClock;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/personnel/clock")
public class PersonnelClockController {
    @Resource private PersonnelClock clock;

    @GetMapping("/now")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<PersonnelClockRespVO> now() {
        long epochMillis = clock.epochMillis();
        var now = java.time.Instant.ofEpochMilli(epochMillis).atZone(PersonnelClock.ZONE);
        return success(new PersonnelClockRespVO(epochMillis, now.toLocalDate().toString(), now.toLocalDateTime().toString(), PersonnelClock.ZONE.getId()));
    }
}
