package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;
import jakarta.validation.constraints.*;

@Data
@EqualsAndHashCode(callSuper = true)
public class PersonnelEmployeeUpdateReqVO extends PersonnelEmployeeCreateReqVO {
    @NotNull @Positive
    private Long id;
}
