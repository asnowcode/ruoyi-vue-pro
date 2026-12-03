package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

@Schema(description = "管理后台 - 员工 Response VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PersonnelEmployeeDetailRespVO extends PersonnelEmployeePageRespVO {

}
