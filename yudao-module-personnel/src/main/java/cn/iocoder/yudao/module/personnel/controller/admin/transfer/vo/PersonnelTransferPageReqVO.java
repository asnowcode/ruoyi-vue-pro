package cn.iocoder.yudao.module.personnel.controller.admin.transfer.vo;

import lombok.Data;
import jakarta.validation.constraints.*;

@Data
@lombok.EqualsAndHashCode(callSuper = true)
public class PersonnelTransferPageReqVO extends cn.iocoder.yudao.framework.common.pojo.PageParam {
    @NotNull @Pattern(regexp = "INCOMING|OUTGOING|TIMELINE")
    private String tab = "INCOMING";
    @Pattern(regexp = "PENDING|ACCEPTED|REJECTED|CANCELLED")
    private String status;
    @Size(max = 64)
    private String area;

    @Override
    @Max(100)
    public Integer getPageSize() {
        return super.getPageSize();
    }
}
