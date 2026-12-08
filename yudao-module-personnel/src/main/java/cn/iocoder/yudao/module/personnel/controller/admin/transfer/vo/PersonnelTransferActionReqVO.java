package cn.iocoder.yudao.module.personnel.controller.admin.transfer.vo;

import lombok.Data;
import jakarta.validation.constraints.*;

@Data
public class PersonnelTransferActionReqVO {
    @NotEmpty
    private java.util.List<@NotNull @Positive Long> ids;
}
