package cn.iocoder.yudao.module.personnel.controller.admin.employee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelEmployeePageReqVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.service.employee.PersonnelEmployeeService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PersonnelEmployeeControllerTest extends BaseMockitoUnitTest {

    @InjectMocks private PersonnelEmployeeController controller;
    @Mock private PersonnelEmployeeService service;

    @Test
    void pageResolvesEachDistinctDepartmentOncePerRequest() {
        PersonnelEmployeePageReqVO req = new PersonnelEmployeePageReqVO();
        when(service.getEmployeePage(req)).thenReturn(new PageResult<>(List.of(
                new PersonnelEmployeeDO().setId(1L).setDeptId(12L),
                new PersonnelEmployeeDO().setId(2L).setDeptId(12L),
                new PersonnelEmployeeDO().setId(3L).setDeptId(13L)), 3L));
        when(service.getDeptPath(12L)).thenReturn("Company / Team");
        when(service.getDeptPath(13L)).thenReturn("Company / Other");

        var response = controller.getEmployeePage(req).getData();

        assertEquals(List.of("Company / Team", "Company / Team", "Company / Other"),
                response.getList().stream().map(employee -> employee.getDeptPath()).toList());
        verify(service).getDeptPath(12L);
        verify(service).getDeptPath(13L);

        when(service.getDeptPath(12L)).thenReturn("Renamed / Team");
        assertEquals("Renamed / Team", controller.getEmployeePage(req).getData().getList().getFirst().getDeptPath());
        verify(service, times(2)).getDeptPath(12L);
    }
}
