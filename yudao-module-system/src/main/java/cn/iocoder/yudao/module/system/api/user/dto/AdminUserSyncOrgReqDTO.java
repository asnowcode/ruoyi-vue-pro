package cn.iocoder.yudao.module.system.api.user.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 员工账号部门与性别同步请求
 */
@Data
public class AdminUserSyncOrgReqDTO {

    @NotNull(message = "用户编号不能为空")
    private Long userId;

    private Long deptId;
    private Integer sex;

}
