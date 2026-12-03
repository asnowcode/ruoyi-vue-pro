package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

/** 现场经理七字段全量表单；未提供的字段会清空，空白文本按 null 保存。 */
@Schema(description = "管理后台 - 现场经理七字段全量更新，未提供的字段会清空，空白文本按 null 保存")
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
