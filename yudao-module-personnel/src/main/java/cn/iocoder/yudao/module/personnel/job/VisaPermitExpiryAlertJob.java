package cn.iocoder.yudao.module.personnel.job;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.personnel.service.visa.PersonnelVisaPermitService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

@Component("visaPermitExpiryAlertJob")
public class VisaPermitExpiryAlertJob implements JobHandler {

    @Resource private PersonnelVisaPermitService visaPermitService;

    @Override
    @TenantJob
    public String execute(String param) {
        return visaPermitService.scanAndNotifyExpiringPermits().toString();
    }
}
