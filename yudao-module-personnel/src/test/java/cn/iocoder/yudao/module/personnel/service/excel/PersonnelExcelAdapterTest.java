package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class PersonnelExcelAdapterTest {
    @Test
    void normalizesLeadingStarsAndBothLanguages() {
        assertEquals("nationality", RosterGeneralExcelAdapter.normalizeHeader("  *Nationality  "));
        var adapter = new RosterGeneralExcelAdapter();
        assertTrue(adapter.isHeader(Map.of(0, "*国籍", 1, "*英文姓名")));
        assertTrue(adapter.isHeader(Map.of(0, "*Nationality", 1, "*English Name")));
        var row = adapter.adapt(Map.of("*Employee No.", "E1", "*Passport No. / ID No.", "P1", "*Phone No. (Default +227)", "12345678",
                "*Personnel Type", "OWN_DIRECT", "Age (Auto)", "invalid ignored formula", "本次航班到达日期", "2026-12-08"));
        assertEquals("P1", row.getPassportNo()); assertEquals("12345678", row.getPhoneNo());
        assertEquals("OWN_DIRECT", row.getPersonnelType()); assertEquals(java.time.LocalDate.of(2026, 12, 8), row.getShiftArrivalDate());
    }

    @Test
    void rejectsUnknownSexBloodAndDutyAndInvalidDates() {
        assertThrows(IllegalArgumentException.class, () -> RosterGeneralExcelAdapter.sex("0"));
        assertThrows(IllegalArgumentException.class, () -> RosterGeneralExcelAdapter.bloodType("A+"));
        assertThrows(IllegalArgumentException.class, () -> new RosterGeneralExcelAdapter().adapt(Map.of("*Duty Status", "oops")));
        assertThrows(java.time.DateTimeException.class, () -> RosterGeneralExcelAdapter.date("2026-02-30"));
    }

    @Test
    void normalizesChineseAndBilingualPersonnelTypeLabels() {
        var adapter = new RosterGeneralExcelAdapter();
        assertEquals("OWN_DIRECT", adapter.adapt(Map.of("*人员类别", "自有/直编")).getPersonnelType());
        assertEquals("OWN_DIRECT", adapter.adapt(Map.of("*人员类别", "自有直管")).getPersonnelType());
        assertEquals("OWN_DIRECT", adapter.adapt(Map.of("*Personnel Type", "own_direct")).getPersonnelType());
        assertEquals("DEPT_MANAGED_CONTRACTOR", adapter.adapt(Map.of("*人员类别", "部门直管承包商")).getPersonnelType());
        assertEquals("PURE_CONTRACTOR", adapter.adapt(Map.of("*人员类别", "纯承包商/属地管理")).getPersonnelType());
        assertEquals("PURE_CONTRACTOR", adapter.adapt(Map.of("*人员类别", "纯承包商")).getPersonnelType());
        assertEquals("UNKNOWN_TYPE", adapter.adapt(Map.of("*人员类别", "UNKNOWN_TYPE")).getPersonnelType());
    }
}
