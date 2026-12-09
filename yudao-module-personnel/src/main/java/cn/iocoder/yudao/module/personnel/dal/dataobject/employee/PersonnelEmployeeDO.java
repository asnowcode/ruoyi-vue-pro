package cn.iocoder.yudao.module.personnel.dal.dataobject.employee;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;

@TableName("personnel_employee")
@Data
@EqualsAndHashCode(callSuper = true)
public class PersonnelEmployeeDO extends TenantBaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long userId;
    private Long deptId;
    private Long postId;
    private String employeeNo;
    private String chineseName;
    private String englishName;
    private Integer sex;
    private LocalDate birthDate;
    private String bloodType;
    private String nationality;
    private String passportNo;
    private LocalDate passportEndDate;
    private String phoneNo;
    private String email;
    private String plant;
    private String area;
    private String workLocation;
    private String company;
    private String personnelType;
    private String contractNo;
    private String position;
    private String siteManager;
    private String certificates;
    private String employmentStatus;
    private String dutyStatus;
    private LocalDate shiftArrivalDate;
    private LocalDate vacationDate;
    private String remarks;
}
