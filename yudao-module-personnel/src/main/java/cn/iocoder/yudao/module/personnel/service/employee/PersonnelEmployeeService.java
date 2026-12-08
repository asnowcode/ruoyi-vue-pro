package cn.iocoder.yudao.module.personnel.service.employee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;

public interface PersonnelEmployeeService {
    Long createEmployee(@Valid PersonnelEmployeeCreateReqVO req);
    void updateEmployee(@Valid PersonnelEmployeeUpdateReqVO req);
    void demobilizeEmployee(Long id);
    void reactivateEmployee(Long id);
    void deleteEmployee(Long id);
    PersonnelEmployeeDetailRespVO getEmployee(Long id);
    PageResult<PersonnelEmployeePageRespVO> getEmployeePage(@Valid PersonnelEmployeePageReqVO req);
    PersonnelSummaryRespVO getSummary(Long deptId, String plant, String area);
    void exportRoster(@Valid PersonnelEmployeePageReqVO req, HttpServletResponse response) throws IOException;
    void normalizeAndValidate(PersonnelEmployeeDO employee);

    /** Same as {@link #normalizeAndValidate(PersonnelEmployeeDO)} with a preloaded topology snapshot. */
    void normalizeAndValidate(PersonnelEmployeeDO employee, PersonnelDictTopologyService.TopologySnapshot topology);
}
