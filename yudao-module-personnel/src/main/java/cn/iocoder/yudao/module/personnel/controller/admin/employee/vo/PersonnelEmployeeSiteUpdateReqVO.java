package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

@Schema(description = "管理后台 - 现场经理七字段更新，未提供排班状态时保留原值，其他未提供字段清空")
@Data
public class PersonnelEmployeeSiteUpdateReqVO {

    @Schema(description = "id")
    @NotNull
    @Positive
    private Long id;

    @Schema(description = "dutyStatus")
    @Size(max = 32)
    private String dutyStatus;

    @Schema(description = "workLocation")
    @Size(max = 128)
    private String workLocation;

    @Schema(description = "livingCamp")
    @Size(max = 128)
    private String livingCamp;

    @Schema(description = "shiftArrivalDate")
    private LocalDate shiftArrivalDate;

    @Schema(description = "vacationDate")
    private LocalDate vacationDate;

    @Schema(description = "phoneNo")
    @Size(max = 32)
    private String phoneNo;

    @Schema(description = "remarks")
    private String remarks;

}
