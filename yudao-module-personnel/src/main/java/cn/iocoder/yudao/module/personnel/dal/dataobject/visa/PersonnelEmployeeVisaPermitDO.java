package cn.iocoder.yudao.module.personnel.dal.dataobject.visa;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/** 禁止 infra_codegen 覆盖：保留租户字段与雪花主键。 */
@TableName("personnel_employee_visa_permit")
@Data
@EqualsAndHashCode(callSuper = true)
public class PersonnelEmployeeVisaPermitDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long employeeId;

    private String permitCategory;

    private String permitSubType;

    private String permitNo;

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

}
