package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.module.personnel.PersonnelV2TestSupport;
import cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter;
import org.apache.fesod.sheet.FesodSheet;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.stream.IntStream;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PersonnelImportServiceImplTest extends PersonnelV2TestSupport {
    private List<Object> row(String number) {
        return new ArrayList<>(Arrays.asList("管道部", null, number, "张三", "Zhang San", "Male", "1974-12-08", "ignored formula",
                "O", "Chinese", "P" + number, null, "12345678", "employee@example.com", "Goumeri", "CPF", "CPDGE", "OWN_DIRECT",
                null, "Engineer", null, "ON_DUTY_DAY", null, null, null));
    }

    private MockMultipartFile file(List<List<Object>> rows) {
        var out = new ByteArrayOutputStream();
        var headers = IntStream.range(0, 25).mapToObj(i -> List.of(RosterGeneralExcelAdapter.CHINESE_HEADERS.get(i),
                RosterGeneralExcelAdapter.ENGLISH_HEADERS.get(i))).toList();
        FesodSheet.write(out).head(headers).sheet().doWrite(rows);
        return new MockMultipartFile("file", "roster.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
    }

    @Test
    void previewIsStatelessAndCommitCreatesThenUpdatesWithBlankOptionalCellsPreserved() throws Exception {
        var raw = row(" e-1 "); raw.set(10, " p-1 "); raw.set(18, "CONTRACT"); raw.set(24, "Note");
        var file = file(List.of(raw));
        var preview = importService.previewImport(file);
        assertTrue(preview.isValid(), preview.getErrors().toString());
        assertEquals(1, preview.getCreateCount()); assertEquals(64, preview.getFileSha256().length());
        assertTrue(employeeMapper.selectList().isEmpty());
        var result = importService.commitImport(file, preview.getFileSha256());
        assertEquals(1, result.getCreatedCount()); assertEquals(0, result.getUpdatedCount());
        var saved = employeeMapper.selectList().getFirst();
        assertEquals("E1", saved.getEmployeeNo()); assertEquals("P1", saved.getPassportNo());
        assertEquals("CPTDC", saved.getCompany()); assertEquals("+22712345678", saved.getPhoneNo());
        var update = row("E1"); update.set(12, "87654321"); update.set(8, null);
        var updateFile = file(List.of(update)); var updatePreview = importService.previewImport(updateFile);
        assertTrue(updatePreview.isValid(), updatePreview.getErrors().toString());
        assertEquals(1, updatePreview.getUpdateCount());
        assertEquals(1, importService.commitImport(updateFile, updatePreview.getFileSha256()).getUpdatedCount());
        saved = employeeMapper.selectById(saved.getId());
        assertEquals("CONTRACT", saved.getContractNo()); assertEquals("Note", saved.getRemarks()); assertEquals("O", saved.getBloodType());
        assertEquals("+22787654321", saved.getPhoneNo());
    }

    @Test
    void shaMismatchRejectsBeforeAnyWrite() throws Exception {
        var file = file(List.of(row("E1")));
        assertServiceException(() -> importService.commitImport(file, "0".repeat(64)), IMPORT_SHA256_MISMATCH);
        assertTrue(employeeMapper.selectList().isEmpty());
    }

    @Test
    void previewReportsAllBadRowsWithoutWritingAndCommitIsAtomic() throws Exception {
        var invalidPhone = row("E1"); invalidPhone.set(12, "bad phone");
        var invalidEmail = row("E2"); invalidEmail.set(13, "bad email");
        var invalidSex = row("E3"); invalidSex.set(5, "0");
        var file = file(List.of(row("E4"), invalidPhone, invalidEmail, invalidSex));
        var preview = importService.previewImport(file);
        assertFalse(preview.isValid()); assertEquals(3, preview.getErrors().size());
        assertEquals(Set.of(4, 5, 6), preview.getErrors().stream().map(issue -> issue.getRowIndex()).collect(java.util.stream.Collectors.toSet()));
        assertTrue(preview.getErrors().stream().anyMatch(issue -> "PHONE_FORMAT_INVALID".equals(issue.getCode())));
        assertServiceException(() -> importService.commitImport(file, preview.getFileSha256()), IMPORT_CONFLICT_UNRESOLVED);
        assertTrue(employeeMapper.selectList().isEmpty());
    }

    @Test
    void duplicateEmployeeNumbersBlockAndDuplicatePassportsWarn() throws Exception {
        var first = row("E1"); var second = row("E2"); second.set(10, first.get(10));
        var file = file(List.of(first, second)); var preview = importService.previewImport(file);
        assertTrue(preview.isValid()); assertEquals(2, preview.getWarnings().size());
        importService.commitImport(file, preview.getFileSha256());
        second.set(2, " e-1 ");
        var invalid = importService.previewImport(file(List.of(first, second)));
        assertFalse(invalid.isValid());
        assertEquals("IMPORT_NATURAL_KEY_DUPLICATE", invalid.getErrors().getFirst().getCode());
    }

    @Test
    void storedScopeCannotBeBypassedByChangingIncomingDepartmentOrArea() throws Exception {
        var old = insert("E1"); old.setDeptId(50104L); employeeMapper.updateById(old);
        scope(false, Set.of(50103L), Set.of("PLANT_1"), false);
        var file = file(List.of(row("E1"))); var preview = importService.previewImport(file);
        assertFalse(preview.isValid());
        assertEquals("IMPORT_OUT_OF_WRITE_SCOPE", preview.getErrors().getFirst().getCode());
        assertFalse(preview.getErrors().getFirst().getMessage().contains("E1"));
        assertServiceException(() -> importService.commitImport(file, preview.getFileSha256()), IMPORT_CONFLICT_UNRESOLVED);
    }

    @Test
    void targetScopeRejectsAnotherPlantAndPureContractor() throws Exception {
        scope(false, Set.of(50103L), Set.of("PLANT_1"), false);
        var outside = row("E1"); outside.set(14, "Koulele");
        var contractor = row("E2"); contractor.set(17, "PURE_CONTRACTOR");
        var preview = importService.previewImport(file(List.of(outside, contractor)));
        assertFalse(preview.isValid()); assertEquals(2, preview.getErrors().size());
        assertTrue(preview.getErrors().stream().allMatch(issue -> "IMPORT_OUT_OF_WRITE_SCOPE".equals(issue.getCode())));
    }

    @Test
    void demobilizedAndAreaChangesBlockImport() throws Exception {
        var old = insert("E1"); service.demobilizeEmployee(old.getId());
        var file = file(List.of(row("E1")));
        assertEquals("IMPORT_EMPLOYEE_DEMOBILIZED", importService.previewImport(file).getErrors().getFirst().getCode());
        service.reactivateEmployee(old.getId()); var moved = row("E1"); moved.set(14, "Sokor");
        assertEquals("IMPORT_AREA_CHANGE_FORBIDDEN", importService.previewImport(file(List.of(moved))).getErrors().getFirst().getCode());
    }

    @Test
    void commitRechecksPendingAndStoredScopeAfterPreview() throws Exception {
        var old = insert("E1"); var changed = row("E1"); changed.set(15, "Workshop");
        var file = file(List.of(changed)); var preview = importService.previewImport(file); assertTrue(preview.isValid());
        pending(old);
        assertServiceException(() -> importService.commitImport(file, preview.getFileSha256()), IMPORT_CONFLICT_UNRESOLVED);
        assertEquals("CPF", employeeMapper.selectById(old.getId()).getWorkLocation());
        var staticFile = file(List.of(row("E1"))); var staticPreview = importService.previewImport(staticFile);
        assertTrue(staticPreview.isValid());
        assertEquals(1, importService.commitImport(staticFile, staticPreview.getFileSha256()).getUpdatedCount());
        scope(false, Set.of(50103L), Set.of("PLANT_2"), false);
        assertServiceException(() -> importService.commitImport(staticFile, staticPreview.getFileSha256()), IMPORT_CONFLICT_UNRESOLVED);
    }

    @Test
    void productionDepartmentAndSectionResolveTogetherAndCanAutofill() throws Exception {
        var raw = row("E1"); raw.set(0, "生产部"); raw.set(1, "运行路");
        var file = file(List.of(raw)); var preview = importService.previewImport(file); assertTrue(preview.isValid());
        importService.commitImport(file, preview.getFileSha256());
        assertEquals(50108L, employeeMapper.selectList().getFirst().getDeptId());
        raw.set(2, "E2"); raw.set(1, null);
        var auto = importService.previewImport(file(List.of(raw))); assertTrue(auto.isValid(), auto.getErrors().toString());
        raw.set(1, "invalid");
        assertEquals("EMPLOYEE_POSITION_SECTION_MISMATCH", importService.previewImport(file(List.of(raw))).getErrors().getFirst().getCode());
    }

    @Test
    void emptyOversizeMalformedAndMissingHeadersAreRejected() {
        assertServiceException(() -> importService.previewImport(new MockMultipartFile("file", new byte[0])), IMPORT_FILE_INVALID);
        assertServiceException(() -> importService.previewImport(new MockMultipartFile("file", new byte[5 * 1024 * 1024 + 1])), IMPORT_FILE_TOO_LARGE);
        assertServiceException(() -> importService.previewImport(new MockMultipartFile("file", "invalid".getBytes())), IMPORT_FILE_INVALID);
        var out = new ByteArrayOutputStream(); FesodSheet.write(out).head(List.of(List.of("name"))).sheet().doWrite(List.of(List.of("E1")));
        assertServiceException(() -> importService.previewImport(new MockMultipartFile("file", out.toByteArray())), IMPORT_FILE_INVALID);
    }
    @Test
    void importRowLimitCountsInvalidRowsAsWellAsValidRows() {
        var rows = new ArrayList<List<Object>>();
        for (int i = 0; i < 5001; i++) {
            var invalid = row("E" + i); invalid.set(5, "invalid"); rows.add(invalid);
        }
        var file = file(rows);
        assertServiceException(() -> importService.previewImport(file), IMPORT_ROW_LIMIT_EXCEEDED);
        assertTrue(employeeMapper.selectList().isEmpty());
    }

    @Test
    void badCalendarDatesRemainRowIssuesAndOtherRowsAreValidated() throws Exception {
        var bad = row("E1"); bad.set(6, "2026-02-30");
        var badPhone = row("E2"); badPhone.set(12, "invalid");
        var preview = importService.previewImport(file(List.of(bad, badPhone)));
        assertFalse(preview.isValid()); assertEquals(2, preview.getErrors().size());
        assertEquals(3, preview.getErrors().getFirst().getRowIndex());
    }

}
