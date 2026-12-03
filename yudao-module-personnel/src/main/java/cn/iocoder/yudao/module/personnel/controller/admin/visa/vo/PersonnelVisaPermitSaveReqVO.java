package cn.iocoder.yudao.module.personnel.controller.admin.visa.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.personnel.enums.EntryTypeEnum;
import cn.iocoder.yudao.module.personnel.enums.PermitCategoryEnum;
import cn.iocoder.yudao.module.personnel.enums.PermitProcessStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 签证许可保存 Request VO")
@Data
public class PersonnelVisaPermitSaveReqVO {

    @Positive
    private Long id;

    @NotNull
    @Positive
    private Long employeeId;

    @NotNull
    @InEnum(PermitCategoryEnum.class)
    private String permitCategory;

    @Size(max = 64)
    private String permitSubType;

    @Size(max = 64)
    @Pattern(regexp = "(?s).*\\S.*")
    private String permitNo;

    @NotBlank
    @Size(max = 64)
    private String issuingCountry = "Niger";

    @Size(max = 128)
    private String issuingAuthority;

    @NotNull
    @InEnum(PermitProcessStatusEnum.class)
    private String processStatus = "APPLYING";

    @NotNull
    private Boolean isCurrent = false;

    private LocalDate applicationDate;
    private LocalDate issueDate;
    private LocalDate effectiveDate;
    private LocalDate expiryDate;

    @InEnum(EntryTypeEnum.class)
    private String entryType;

    @Positive
    private Integer maxStayDays;

    @Size(max = 512)
    private String attachmentUrl;

    private String remarks;
}
