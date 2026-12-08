package cn.iocoder.yudao.module.personnel.service.security;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.when;

class PersonnelAccessGuardTest extends BaseMockitoUnitTest {
    @InjectMocks private PersonnelAccessGuard guard;
    @Mock private PersonnelScopeResolver scopeResolver;

    @Test
    void writesAndTransfersRequireDepartmentPlantAndPersonnelType() {
        var read = new PersonnelScope.Scope(Set.of(50108L), Set.of(), Set.of(), true);
        var write = new PersonnelScope.Scope(Set.of(50108L), Set.of("PLANT_1"), Set.of(), true);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(read), List.of(write), true, false, false));
        assertDoesNotThrow(() -> guard.assertCanWriteEmployee(50108L, "PLANT_1", "Goumeri", "OWN_DIRECT"));
        assertDoesNotThrow(() -> guard.assertCanInitiateTransfer(50108L, "PLANT_1", "Sokor", "DEPT_MANAGED_CONTRACTOR"));
        assertDoesNotThrow(() -> guard.assertCanHandleTransfer(50108L, "PLANT_1", "Jaouro", "OWN_DIRECT"));
        assertServiceException(() -> guard.assertCanWriteEmployee(50108L, "PLANT_2", "Koulele", "OWN_DIRECT"), EMPLOYEE_WRITE_OUT_OF_SCOPE);
        assertServiceException(() -> guard.assertCanWriteEmployee(50103L, "PLANT_1", "Goumeri", "OWN_DIRECT"), EMPLOYEE_WRITE_OUT_OF_SCOPE);
        assertServiceException(() -> guard.assertCanWriteEmployee(50108L, "PLANT_1", "Goumeri", "PURE_CONTRACTOR"), EMPLOYEE_WRITE_OUT_OF_SCOPE);
        assertServiceException(() -> guard.assertCanHandleTransfer(50108L, null, "Niamey", "OWN_DIRECT"), TRANSFER_ACCESS_DENIED);
        assertDoesNotThrow(guard::assertCanExport);
        assertServiceException(guard::assertCanForceCancel, TRANSFER_ACCESS_DENIED);
    }

    @Test
    void writeScopeCannotExceedReadScopeAndUnassignedUsersAreDenied() {
        var all = new PersonnelScope.Scope(Set.of(), Set.of(), Set.of(), false);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(), List.of(all), false, false, false));
        assertServiceException(() -> guard.assertCanWriteEmployee(50108L, "PLANT_1", "Goumeri", "OWN_DIRECT"), EMPLOYEE_WRITE_OUT_OF_SCOPE);
        when(scopeResolver.resolve()).thenReturn(PersonnelScope.NONE);
        assertServiceException(() -> guard.assertCanInitiateTransfer(50108L, "PLANT_1", "Goumeri", "OWN_DIRECT"), TRANSFER_ACCESS_DENIED);
        assertServiceException(guard::assertCanExport, EMPLOYEE_WRITE_ACCESS_DENIED);
    }

    @Test
    void supervisorDeniesEvenAnAdministrator() {
        var all = new PersonnelScope.Scope(Set.of(), Set.of(), Set.of(), false);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(all), List.of(all), true, true, true));
        assertServiceException(() -> guard.assertCanWriteEmployee(50103L, null, "Niamey", "PURE_CONTRACTOR"), EMPLOYEE_WRITE_OUT_OF_SCOPE);
        assertServiceException(() -> guard.assertCanInitiateTransfer(50103L, null, "Niamey", "OWN_DIRECT"), TRANSFER_ACCESS_DENIED);
        assertServiceException(() -> guard.assertCanHandleTransfer(50103L, null, "Niamey", "OWN_DIRECT"), TRANSFER_ACCESS_DENIED);
        assertServiceException(guard::assertCanExport, EMPLOYEE_SUPERVISOR_EXPORT_DENIED);
        assertServiceException(guard::assertCanForceCancel, TRANSFER_ACCESS_DENIED);
        when(scopeResolver.resolve()).thenReturn(new PersonnelScope(List.of(all), List.of(all), true, false, true));
        assertDoesNotThrow(() -> guard.assertCanWriteEmployee(50103L, null, "Niamey", "PURE_CONTRACTOR"));
        assertDoesNotThrow(guard::assertCanForceCancel);
    }
}
