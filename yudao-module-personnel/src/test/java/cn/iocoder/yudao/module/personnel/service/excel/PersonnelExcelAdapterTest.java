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

    @Test
    void parsesAllThreeHundredFortyRowsFromRosterFixture() throws Exception {
        var adapter = new RosterGeneralExcelAdapter();
        var headers = new java.util.LinkedHashMap<Integer, java.util.List<String>>();
        var employees = new java.util.ArrayList<cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO>();
        try (var stream = getClass().getResourceAsStream("/excel/roster_production_340.xlsx")) {
            assertNotNull(stream, "roster_v2_340.xlsx fixture must exist");
            org.apache.fesod.sheet.FesodSheet.read(stream, new org.apache.fesod.sheet.read.listener.ReadListener<Map<Integer, String>>() {
                private int headerRows;

                @Override
                public void invoke(Map<Integer, String> cells, org.apache.fesod.sheet.context.AnalysisContext context) {
                    if (cells.values().stream().allMatch(cn.hutool.core.util.StrUtil::isBlank)) {
                        return;
                    }
                    if (headerRows < 2 && adapter.isHeader(cells)) {
                        cells.forEach((col, name) -> headers.computeIfAbsent(col, k -> new java.util.ArrayList<>()).add(name));
                        headerRows++;
                        return;
                    }
                    var raw = new java.util.LinkedHashMap<String, String>();
                    headers.forEach((col, names) -> names.forEach(name -> raw.put(name, cells.get(col))));
                    employees.add(adapter.adapt(raw));
                }

                @Override
                public void doAfterAllAnalysed(org.apache.fesod.sheet.context.AnalysisContext context) { }
            }).autoCloseStream(true).headRowNumber(0).sheet().doRead();
        }
        assertEquals(25, headers.size());
        assertEquals(340, employees.size());
        assertEquals(java.util.Set.of("Goumeri", "Sokor", "Jaouro", "Dibeilla", "Koulele", "Niamey"),
                employees.stream().map(e -> e.getArea()).collect(java.util.stream.Collectors.toSet()));
        assertEquals(java.util.Set.of("ON_DUTY_DAY", "ON_DUTY_NIGHT", "ON_LEAVE", "ON_HOLD"),
                employees.stream().map(e -> e.getDutyStatus()).collect(java.util.stream.Collectors.toSet()));
        assertTrue(employees.stream().anyMatch(e -> "Chinese".equals(e.getNationality()) && e.getPassportNo() != null));
    }
}
