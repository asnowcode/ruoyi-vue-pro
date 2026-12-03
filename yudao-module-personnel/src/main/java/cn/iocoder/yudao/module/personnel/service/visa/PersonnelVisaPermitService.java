package cn.iocoder.yudao.module.personnel.service.visa;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.personnel.controller.admin.visa.vo.PersonnelVisaPermitPageReqVO;
import cn.iocoder.yudao.module.personnel.controller.admin.visa.vo.PersonnelVisaPermitSaveReqVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.visa.PersonnelEmployeeVisaPermitDO;
import jakarta.validation.Valid;

import java.util.List;

public interface PersonnelVisaPermitService {

    Long createVisaPermit(@Valid PersonnelVisaPermitSaveReqVO reqVO);

    void updateVisaPermit(@Valid PersonnelVisaPermitSaveReqVO reqVO);

    void promoteVisaPermit(Long id);

    void deleteVisaPermit(Long id);

    List<PersonnelEmployeeVisaPermitDO> getVisaPermitListByEmployee(Long employeeId);

    PageResult<PersonnelEmployeeVisaPermitDO> getVisaPermitPage(PersonnelVisaPermitPageReqVO reqVO);

    ExpiryAlertResult scanAndNotifyExpiringPermits();

    record ExpiryAlertResult(int refreshed, int sentOk, int failed, int alerts, boolean missingHr) {
        @Override
        public String toString() {
            return "%s refreshed=%d, sentOk=%d, failed=%d, alerts=%d, missingHr=%s".formatted(
                    failed > 0 || missingHr ? "WARN" : "OK", refreshed, sentOk, failed, alerts, missingHr);
        }
    }
}
