package cn.iocoder.yudao.module.personnel.dal.dataobject.archive;

import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.validation.constraints.*;

@Data
@com.baomidou.mybatisplus.annotation.TableName("personnel_daily_archive")
public class PersonnelDailyArchiveDO {
    @com.baomidou.mybatisplus.annotation.TableId(type = com.baomidou.mybatisplus.annotation.IdType.ASSIGN_ID)
    private Long id;
    private LocalDate archiveDate;
    private Long employeeId;
    private String employeeNo;
    private String chineseName;
    private String englishName;
    private Long deptId;
    private String departmentName;
    private String sectionName;
    private String plant;
    private String area;
    private String workLocation;
    private String company;
    private String personnelType;
    private String position;
    private String nationality;
    private Integer sex;
    private Integer ageOnDate;
    private String dutyStatus;
    private String employmentStatus;
    private LocalDate shiftArrivalDate;
    private LocalDate vacationDate;
    private LocalDateTime capturedAt;
    private Boolean isLate;
    private Long tenantId;
}
