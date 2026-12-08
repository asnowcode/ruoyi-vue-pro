package cn.iocoder.yudao.module.personnel.service.security;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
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
    private PersonnelEmployeeMapper employeeMapper;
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

    public void assertCanImport(boolean commit) {
        assertPermission("personnel:employee:import");
    }

    private void assertWriteEnabled() {
        PersonnelScope scope = scopeResolver.resolve();
        if (scope.supervisorDeny() || scope.writeScope().isEmpty()) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
    }

    public void assertCanCreateEmployee(Long deptId, Long siteManagerUserId) {
        assertPermission("personnel:employee:create");
        assertDepartmentScope(deptId);
        if (siteManagerUserId != null && !Objects.equals(siteManagerUserId, loginUserId())) {
            assertCanAssignSiteManager(null, siteManagerUserId);
        }
    }

    public PersonnelEmployeeDO assertCanHrEditEmployee(Long id) {
        return assertCanManageEmployee(id, "personnel:employee:hr-edit");
    }

    public PersonnelEmployeeDO assertCanManageEmployee(Long id, String permission) {
        assertPermission(permission);
        PersonnelEmployeeDO employee = loadForWrite(id);
        assertDepartmentScope(employee.getDeptId());
        return employee;
    }

    public PersonnelEmployeeDO assertCanSiteEditEmployee(Long id) {
        assertPermission("personnel:employee:site-update");
        PersonnelEmployeeDO employee = loadForWrite(id);
        if (!Objects.equals(employee.getSiteManagerUserId(), loginUserId())) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
        assertEffectiveScope();
        return employee;
    }

    public PersonnelEmployeeDO assertCanEditVisaPermit(Long employeeId) {
        PersonnelEmployeeDO employee = loadForWrite(employeeId);
        if (Objects.equals(employee.getSiteManagerUserId(), loginUserId())) {
            assertEffectiveScope();
        } else {
            assertDepartmentScope(employee.getDeptId());
        }
        return employee;
    }

    public void assertCanAssignSiteManager(Long oldManagerId, Long newManagerId) {
        if (!Objects.equals(oldManagerId, newManagerId)
                && !permissionApi.hasAnyPermissions(loginUserId(), "personnel:employee:assign-manager")) {
            throw exception(EMPLOYEE_ASSIGN_MANAGER_DENIED);
        }
    }

    public void assertDepartmentScope(Long deptId) {
        assertDepartmentScope(deptId, scope());
    }

    public void assertDepartmentScope(Long deptId, DeptDataPermissionRespDTO scope) {
        assertWriteEnabled();
        if (scope == null || !Boolean.TRUE.equals(scope.getAll())
                && (deptId == null || scope.getDeptIds() == null || !scope.getDeptIds().contains(deptId))) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
    }

    private void assertEffectiveScope() {
        assertWriteEnabled();
        DeptDataPermissionRespDTO scope = scope();
        if (!Boolean.TRUE.equals(scope.getAll()) && !Boolean.TRUE.equals(scope.getSelf())
                && (scope.getDeptIds() == null || scope.getDeptIds().isEmpty())) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
    }

    private DeptDataPermissionRespDTO scope() {
        DeptDataPermissionRespDTO scope = permissionApi.getDeptDataPermission(loginUserId());
        if (scope == null) {
            throw exception(EMPLOYEE_WRITE_ACCESS_DENIED);
        }
        return scope;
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

    private PersonnelEmployeeDO loadForWrite(Long id) {
        // Keep tenant filtering while loading and locking outside the broader read scope.
        PersonnelEmployeeDO employee = DataPermissionUtils.executeIgnore(() ->
                employeeMapper.selectOneForUpdate(PersonnelEmployeeDO::getId, id));
        if (employee == null) {
            throw exception(EMPLOYEE_NOT_EXISTS);
        }
        return employee;
    }

}
