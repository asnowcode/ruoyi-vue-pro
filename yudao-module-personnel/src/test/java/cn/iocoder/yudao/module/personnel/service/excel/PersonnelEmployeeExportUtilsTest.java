package cn.iocoder.yudao.module.personnel.service.excel;

import org.apache.poi.ss.util.WorkbookUtil;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PersonnelEmployeeExportUtilsTest {

    @Test
    void sheetNamesRemoveIllegalCharactersAndProvideFallbacks() {
        var names = new HashSet<String>();
        assertEquals("Team", PersonnelEmployeeExportUtils.sheetName("'Team[]:*?/\\'", names));
        assertEquals("团队", PersonnelEmployeeExportUtils.sheetName("[]:*?/\\", names));
        assertEquals("团队 (2)", PersonnelEmployeeExportUtils.sheetName("  ", names));
    }

    @Test
    void sheetNamesStripInterleavedWhitespaceAndApostrophesAtBothEnds() {
        for (String raw : List.of("' 'TeamA", "TeamA' '", " ' ' TeamA ' ' ", "' ' '")) {
            String name = PersonnelEmployeeExportUtils.sheetName(raw, new HashSet<>());
            assertEquals(raw.contains("TeamA") ? "TeamA" : "团队", name);
            assertDoesNotThrow(() -> WorkbookUtil.validateSheetName(name));
        }
        String truncated = PersonnelEmployeeExportUtils.sheetName("a".repeat(29) + " 'tail", new HashSet<>());
        assertEquals("a".repeat(29), truncated);
        assertDoesNotThrow(() -> WorkbookUtil.validateSheetName(truncated));
    }

    @Test
    void sheetNamesTruncateAndDeduplicateCaseInsensitivelyIncludingSummaryName() {
        var names = new HashSet<String>();
        assertEquals("合并总表", PersonnelEmployeeExportUtils.sheetName("合并总表", names));
        assertEquals("合并总表 (2)", PersonnelEmployeeExportUtils.sheetName("合并总表", names));
        assertEquals("Team", PersonnelEmployeeExportUtils.sheetName("Team", names));
        assertEquals("team (2)", PersonnelEmployeeExportUtils.sheetName("team", names));
        String longName = "a".repeat(40);
        assertEquals("a".repeat(31), PersonnelEmployeeExportUtils.sheetName(longName, names));
        assertEquals("a".repeat(27) + " (2)", PersonnelEmployeeExportUtils.sheetName(longName + "other", names));
    }

    @Test
    void sheetNamesRemainValidAtUnicodeAndApostropheBoundaries() {
        var names = new HashSet<String>();
        for (String raw : List.of("a".repeat(30) + "😀", "a".repeat(30) + "'tail", "'  '", "team\nname", " 'Team' ")) {
            String name = PersonnelEmployeeExportUtils.sheetName(raw, names);
            assertDoesNotThrow(() -> WorkbookUtil.validateSheetName(name));
            assertFalse(Character.isHighSurrogate(name.charAt(name.length() - 1)));
        }
    }
}
