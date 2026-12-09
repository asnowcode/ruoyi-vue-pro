package cn.iocoder.yudao.module.personnel.controller.admin.employee.vo;

import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.validation.constraints.*;

@Data
public class PersonnelEmployeePageRespVO {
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
    private String departmentName;
    private String sectionName;
    private Integer age;
    private LocalDate expectedVacationDate;
    private String vacationAlertLevel;
    private boolean hasPendingTransfer;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
