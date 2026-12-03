package cn.iocoder.yudao.module.personnel.dal.dataobject.employee;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/** 禁止 infra_codegen 覆盖：保留租户字段与雪花主键。 */
@TableName("personnel_employee")
@Data
@EqualsAndHashCode(callSuper = true)
public class PersonnelEmployeeDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long userId;

    private Long deptId;

    private Long postId;

    private Long siteManagerUserId;

    private String chineseName;

    private String englishName;

    private Integer sex;

    private LocalDate birthDate;

    private String bloodType;

    private String chinaIdNo;

    private String localIdNo;

    private String employeeNo;

    private String nationality;

    private String passportNo;

    private LocalDate passportEndDate;

    private String phoneNo;

    private String email;

    private String plant;

    private String area;

    private String company;

    private String contractor;

    private String contractNo;

    private String position;

    private String siteManager;

    private String employmentStatus;

    private String dutyStatus;

    private LocalDate shiftArrivalDate;

    private LocalDate vacationDate;

    private String workLocation;

    private String livingCamp;

    private String medicalCheckup;

    private String overseasSecurityTraining;

    private String nigerWorkApprovalStatus;

    private String uniformSize;

    private String remarks;

}
