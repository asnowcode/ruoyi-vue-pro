package cn.iocoder.yudao.module.personnel.controller.admin.visa.vo;

import cn.iocoder.yudao.framework.desensitize.core.slider.annotation.SliderDesensitize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 签证许可 Response VO")
@Data
public class PersonnelVisaPermitRespVO {

    private Long id;
    private Long employeeId;
    private String permitCategory;
    private String permitSubType;
    private String permitNo;

    @SliderDesensitize(prefixKeep = 2, suffixKeep = 2)
    private String passportNoSnapshot;

    private String issuingCountry;
    private String issuingAuthority;
    private String processStatus;
    private Boolean isCurrent;
    private LocalDate applicationDate;
    private LocalDate issueDate;
    private LocalDate effectiveDate;
    private LocalDate expiryDate;
    private String entryType;
    private Integer maxStayDays;
    private Integer lastAlertThreshold;
    private String attachmentUrl;
    private String remarks;
    private LocalDateTime createTime;
}
