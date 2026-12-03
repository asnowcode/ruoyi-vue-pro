package cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/** 禁止 infra_codegen 覆盖：保留租户字段与雪花主键。 */
@TableName("personnel_employee_cn_profile")
@Data
@EqualsAndHashCode(callSuper = true)
public class PersonnelEmployeeCnProfileDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long employeeId;

    private String personnelAttribute;

    private String enterpriseName;

    private String hrAffiliatedUnit;

    private String departmentName;

    private String cnPosition;

    private Boolean isInProjectCountry;

    private String reportedCampName;

    private String hostCountryRegion;

    private String hostCountryCity;

    private LocalDate departureAbroadDate;

    private String rotationCycle;

    private String domesticPhone;

    private String domesticProvince;

    private String domesticAddress;

    private String remarks;

}
