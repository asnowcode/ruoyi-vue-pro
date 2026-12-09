package cn.iocoder.yudao.module.system.api.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Set;

/**
 * 员工开户请求
 */
@Data
public class AdminUserCreateForEmployeeReqDTO {

    @NotBlank(message = "用户账号不能为空")
    @Pattern(regexp = "^[a-zA-Z0-9][a-zA-Z0-9_.-]{3,29}$", message = "用户账号需为 4-30 位，字母或数字开头，支持字母、数字、_、-、.")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 4, max = 16, message = "密码长度为 4-16 位")
    private String password;

    @NotBlank(message = "用户昵称不能为空")
    private String nickname;

    @NotNull(message = "部门编号不能为空")
    private Long deptId;

    private Set<Long> postIds;
    private Integer sex;
    private String email;
    private String cnMobile;
    private Set<Long> roleIds;

}
