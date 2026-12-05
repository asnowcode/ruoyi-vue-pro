package cn.iocoder.yudao.module.personnel.service.employee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import jakarta.validation.constraints.NotNull;

public interface PersonnelEmployeeService {

    Long createEmployee(@Valid PersonnelEmployeeCreateReqVO reqVO);

    void updateEmployee(@Valid PersonnelEmployeeUpdateReqVO reqVO);

    void siteUpdateEmployee(@Valid PersonnelEmployeeSiteUpdateReqVO reqVO);

    void correctIdentity(@Valid PersonnelEmployeeIdentityCorrectReqVO reqVO);

    void demobilizeEmployee(@NotNull Long id);

    void reactivateEmployee(@NotNull Long id);

    void deleteEmployee(@NotNull Long id);

    PersonnelEmployeeDO getEmployee(@NotNull Long id);

    PersonnelEmployeeSensitiveRespVO getSensitiveEmployee(@NotNull Long id);

    PageResult<PersonnelEmployeeDO> getEmployeePage(@Valid PersonnelEmployeePageReqVO reqVO);

    PersonnelDeptSummaryRespVO getDeptSummary(@NotNull Long deptId);

    void exportDeptSummary(@NotNull Long deptId, HttpServletResponse response) throws IOException;

    void exportEmployees(@Valid PersonnelEmployeePageReqVO reqVO, HttpServletResponse response) throws IOException;

    void exportSensitiveEmployees(@Valid PersonnelEmployeePageReqVO reqVO, HttpServletResponse response) throws IOException;

    String getDeptPath(Long deptId);

    Long provisionSystemAccount(@Valid PersonnelProvisionAccountReqVO reqVO);

    void bindSystemAccount(@Valid PersonnelBindAccountReqVO reqVO);

    void unbindSystemAccount(@Valid PersonnelUnbindAccountReqVO reqVO);

}
