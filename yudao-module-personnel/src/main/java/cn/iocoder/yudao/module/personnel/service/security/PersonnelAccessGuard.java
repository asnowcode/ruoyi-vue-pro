package cn.iocoder.yudao.module.personnel.service.security;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;

@Component
public class PersonnelAccessGuard {

    @Resource
    private PermissionCommonApi permissionApi;
    @Resource
    private PersonnelScopeResolver scopeResolver;

    public void assertCanWriteEmployee(Long deptId, String plant, String area, String personnelType) {
        if (!scopeResolver.resolve().canWrite(deptId, plant, area, personnelType)) {
            throw exception(EMPLOYEE_WRITE_OUT_OF_SCOPE);
        }
    }

    public void assertCanExport() {
        PersonnelScope scope = scopeResolver.resolve();
        if (scope.supervisorDeny()) {
            throw exception(EMPLOYEE_SUPERVISOR_EXPORT_DENIED);
        }
        if (!scope.canExport()) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
    }

    public void assertCanInitiateTransfer(Long deptId, String sourcePlant, String sourceArea, String personnelType) {
        assertTransferScope(deptId, sourcePlant, sourceArea, personnelType);
    }

    public void assertCanHandleTransfer(Long deptId, String targetPlant, String targetArea, String personnelType) {
        assertTransferScope(deptId, targetPlant, targetArea, personnelType);
    }

    public void assertCanForceCancel() {
        PersonnelScope scope = scopeResolver.resolve();
        if (!scope.admin() || scope.supervisorDeny()) {
            throw exception(TRANSFER_ACCESS_DENIED);
        }
    }

    private void assertTransferScope(Long deptId, String plant, String area, String personnelType) {
        if (!scopeResolver.resolve().canWrite(deptId, plant, area, personnelType)) {
            throw exception(TRANSFER_ACCESS_DENIED);
        }
    }

    public void assertCanImport() {
        assertPermission("personnel:employee:import");
    }

    private void assertWriteEnabled() {
        PersonnelScope scope = scopeResolver.resolve();
        if (scope.supervisorDeny() || scope.writeScope().isEmpty()) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
    }

    public void assertCanDemobilizeEmployee() {
        PersonnelScope scope = scopeResolver.resolve();
        if (!scope.canDemobilize() || scope.supervisorDeny()) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
    }

    public void assertCanDeleteEmployee() {
        PersonnelScope scope = scopeResolver.resolve();
        if (!scope.canDelete() || scope.supervisorDeny()) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
    }

    public void assertCanDeleteEmployee(Long deptId, String plant, String area, String personnelType) {
        assertCanDeleteEmployee();
        if (!scopeResolver.resolve().canDelete(deptId, plant, area, personnelType)) {
            throw exception(EMPLOYEE_WRITE_OUT_OF_SCOPE);
        }
    }

    public void assertPermission(String permission) {
        if (permission.contains(":export")) {
            assertCanExport();
        } else {
            assertWriteEnabled();
        }
        if (!permissionApi.hasAnyPermissions(loginUserId(), permission)) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
    }

    private Long loginUserId() {
        LoginUser user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || user.getId() == null
                || !Objects.equals(user.getUserType(), UserTypeEnum.ADMIN.getValue())) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
        return user.getId();
    }

}
