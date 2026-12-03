package cn.iocoder.yudao.module.personnel.controller.admin.visa.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.personnel.enums.PermitCategoryEnum;
import cn.iocoder.yudao.module.personnel.enums.PermitProcessStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 签证许可分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PersonnelVisaPermitPageReqVO extends PageParam {

    @Positive
    private Long employeeId;

    @InEnum(PermitCategoryEnum.class)
    private String permitCategory;

    @InEnum(PermitProcessStatusEnum.class)
    private String processStatus;

    private Boolean isCurrent;

    @Size(max = 64)
    private String permitNo;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate expiryDateFrom;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate expiryDateTo;
}
