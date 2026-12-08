package cn.iocoder.yudao.module.personnel.service.transfer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.personnel.controller.admin.transfer.vo.*;
import jakarta.validation.Valid;

public interface PersonnelTransferService {
    String createBatchTransfer(@Valid PersonnelTransferCreateReqVO req);
    void acceptTransfer(@Valid PersonnelTransferActionReqVO req);
    void rejectTransfer(@Valid PersonnelTransferRejectReqVO req);
    void cancelTransfer(Long id);
    void forceCancelTransfer(@Valid PersonnelTransferRejectReqVO req);
    PageResult<PersonnelTransferRespVO> getTransferPage(@Valid PersonnelTransferPageReqVO req);
}
