package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.module.personnel.service.excel.adapter.CnpcCnReportExcelAdapter;
import cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PersonnelExcelAdapterTest {

    @Test
    void rosterRecognizesWhitespaceAndAsciiCaseInHeadersAndValues() {
        var adapter = new RosterGeneralExcelAdapter();
        assertTrue(adapter.isHeader(Map.of(0, " nationality ", 1, " ENGLISH\t  NAME ")));
        var employee = adapter.adapt(Map.of(" nationality ", "CN", " ENGLISH\t  NAME ", "Alice",
                " passport no. ", "P1", " overseas   security training ", "Passed"));
        assertEquals("Chinese", employee.getNationality());
        assertEquals("Alice", employee.getEnglishName());
        assertEquals("P1", employee.getPassportNo());
        assertEquals("Passed", employee.getOverseasSecurityTraining());
    }

    @Test
    void valueLookupKeepsAliasOrderAndSkipsBlankValues() {
        assertEquals("First", RosterGeneralExcelAdapter.value(
                Map.of(" living camp ", "First", "LivingCamp", "Second"), "Living Camp", "LivingCamp"));
        assertEquals("Second", RosterGeneralExcelAdapter.value(
                Map.of(" living camp ", " ", "LivingCamp", "Second"), "Living Camp", "LivingCamp"));
    }

    @Test
    void headerNormalizationDoesNotAddAliasesOrChangeChinesePunctuation() {
        assertFalse(new RosterGeneralExcelAdapter().isHeader(Map.of(0, "Nationality", 1, "EnglishName")));
        assertNull(new RosterGeneralExcelAdapter().adapt(Map.of("Passport Number", "P1")).getPassportNo());
        var adapter = new CnpcCnReportExcelAdapter();
        assertTrue(adapter.isHeader(Map.of(0, " " + CnpcCnReportExcelAdapter.ATTRIBUTE + "\t", 1, " *身份证号码 ")));
        assertFalse(adapter.isHeader(Map.of(0, CnpcCnReportExcelAdapter.ATTRIBUTE.replace('）', ')'), 1, "*身份证号码")));
        assertNull(adapter.adaptProfile(Map.of("部门名称", "Production", "*人员是否在项目所在国家", "否")).getDepartmentName());
    }
}
