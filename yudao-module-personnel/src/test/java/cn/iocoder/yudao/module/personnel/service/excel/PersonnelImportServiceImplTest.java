package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.personnel.PersonnelV2TestSupport;
import cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter;
import cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyServiceImpl;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import org.apache.fesod.sheet.FesodSheet;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyServiceImpl.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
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

    @Test
    void real340RowWorkbookPreviewsWithZeroErrorsAndCreatesAllRows() throws Exception {
        wireRealSeedTopology();

        byte[] bytes;
        try (var stream = getClass().getResourceAsStream("/excel/roster_production_340.xlsx")) {
            assertNotNull(stream, "340-row workbook resource missing");
            bytes = stream.readAllBytes();
        }
        var workbook = new MockMultipartFile("file", "roster_production_340.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
        var preview = importService.previewImport(workbook);
        assertTrue(preview.isValid(), () -> "errors=" + preview.getErrors().size() + " sample=" + preview.getErrors().stream().limit(5).toList());
        assertEquals(0, preview.getErrors().size());
        assertEquals(340, preview.getCreateCount());
        assertEquals(0, preview.getUpdateCount());
    }

    @Test
    void importUpdateAdvancesUpdaterAndUpdateTime() throws Exception {
        var emp = insert("E200");
        LocalDateTime oldTime = LocalDateTime.of(2025, 1, 1, 0, 0);
        jdbc.update("UPDATE personnel_employee SET updater = '999', update_time = ? WHERE id = ?", oldTime, emp.getId());

        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(77L).setUserType(UserTypeEnum.ADMIN.getValue()), new MockHttpServletRequest());
        when(permissionApi.hasAnyPermissions(eq(77L), any(String.class))).thenReturn(true);

        var update = row("E200");
        update.set(12, "87654321");
        var updateFile = file(List.of(update));
        var preview = importService.previewImport(updateFile);
        assertTrue(preview.isValid(), preview.getErrors().toString());
        importService.commitImport(updateFile, preview.getFileSha256());

        var after = employeeMapper.selectById(emp.getId());
        assertEquals("+22787654321", after.getPhoneNo());
        assertEquals("77", after.getUpdater());
        assertTrue(after.getUpdateTime().isAfter(oldTime));
    }

    @Test
    void edgeHeadersBlankRowsCorruptZipAndCommitWithOnlyParseErrors() throws Exception {
        assertServiceException(() -> importService.previewImport(null), IMPORT_FILE_INVALID);
        // Header-only workbook (0 data rows) is rejected
        var headerOnly = file(List.of());
        assertServiceException(() -> importService.previewImport(headerOnly), IMPORT_FILE_INVALID);
        // Corrupted xlsx zip triggers non-ServiceException RuntimeException -> IMPORT_FILE_INVALID
        var corruptZip = new MockMultipartFile("file", "bad.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                new byte[]{'P', 'K', 3, 4, 0, 1, 2, 3, 4, 5});
        assertServiceException(() -> importService.previewImport(corruptZip), IMPORT_FILE_INVALID);
        // Two header rows with fewer than 25 columns -> IMPORT_FILE_INVALID
        var narrowOut = new ByteArrayOutputStream();
        FesodSheet.write(narrowOut).head(List.of(List.of("*国籍", "*Nationality"), List.of("*英文姓名", "*English Name")))
                .sheet().doWrite(List.of(List.of("Chinese", "Zhang San")));
        assertServiceException(() -> importService.previewImport(new MockMultipartFile("file", "narrow.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", narrowOut.toByteArray())), IMPORT_FILE_INVALID);
        // 25 columns with one unknown header -> IMPORT_FILE_INVALID
        var badHeaderOut = new ByteArrayOutputStream();
        var badHeaders = new ArrayList<>(IntStream.range(0, 25).mapToObj(i -> List.of(
                RosterGeneralExcelAdapter.CHINESE_HEADERS.get(i), RosterGeneralExcelAdapter.ENGLISH_HEADERS.get(i))).toList());
        badHeaders.set(24, List.of("未知列", "Unknown Column"));
        FesodSheet.write(badHeaderOut).head(badHeaders).sheet().doWrite(List.of(row("E1")));
        assertServiceException(() -> importService.previewImport(new MockMultipartFile("file", "bad-header.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", badHeaderOut.toByteArray())), IMPORT_FILE_INVALID);
        // English-only duplicate header rows + blank row inside sheet are accepted cleanly
        var enOut = new ByteArrayOutputStream();
        var enHeaders = IntStream.range(0, 25).mapToObj(i -> List.of(
                RosterGeneralExcelAdapter.ENGLISH_HEADERS.get(i), RosterGeneralExcelAdapter.ENGLISH_HEADERS.get(i))).toList();
        var blankRow = new ArrayList<Object>(Collections.nCopies(25, ""));
        FesodSheet.write(enOut).head(enHeaders).sheet().doWrite(List.of(blankRow, row("E1")));
        var enPreview = importService.previewImport(new MockMultipartFile("file", "en.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", enOut.toByteArray()));
        assertTrue(enPreview.isValid(), enPreview.getErrors().toString());
        assertEquals(1, enPreview.getCreateCount());
        // Commit where every row fails during parse (empty rows list -> empty employeeNos & passports)
        var parseOnlyBad = row("E9"); parseOnlyBad.set(5, "0");
        var parseBadFile = file(List.of(parseOnlyBad));
        var parseBadPreview = importService.previewImport(parseBadFile);
        assertFalse(parseBadPreview.isValid());
        assertServiceException(() -> importService.commitImport(parseBadFile, parseBadPreview.getFileSha256()), IMPORT_CONFLICT_UNRESOLVED);
    }

    @Test
    void rowValidationCoversMissingKeysUnknownDeptNonChildSectionChineseNameAreaMismatchAndDbPassportDup() throws Exception {
        // Seed an existing employee in Niamey (plant = null) and another with passport P_EXIST
        var niameyReq = request("EN1"); niameyReq.setArea("Niamey"); niameyReq.setWorkLocation("Niamey Office");
        var niameySaved = employeeMapper.selectById(service.createEmployee(niameyReq));
        var otherExisting = insert("EOTHER");

        var blankEmpNo = row(" "); blankEmpNo.set(10, " "); // null employeeNo + null passportNo
        var unknownDept = row("EU1"); unknownDept.set(0, "不存在部门");
        var wrongParentSection = row("ES1"); wrongParentSection.set(0, "生产部"); wrongParentSection.set(1, "管道部");
        var missingChinese = row("EC1"); missingChinese.set(3, " "); // Chinese without chineseName
        var badArea = row("EA1"); badArea.set(14, "Goumeri"); badArea.set(15, "BadLoc");
        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(EMPLOYEE_AREA_LOCATION_MISMATCH))
                .when(topologyService).validateAreaLocation("Goumeri", "BadLoc");

        var errPreview = importService.previewImport(file(List.of(blankEmpNo, unknownDept, wrongParentSection, missingChinese, badArea)));
        assertFalse(errPreview.isValid());
        var codes = errPreview.getErrors().stream().map(i -> i.getCode()).collect(java.util.stream.Collectors.toSet());
        assertTrue(codes.containsAll(Set.of("IMPORT_ROW_INVALID", "EMPLOYEE_POSITION_SECTION_MISMATCH",
                "EMPLOYEE_CHINESE_NAME_REQUIRED", "EMPLOYEE_AREA_LOCATION_MISMATCH")), codes.toString());

        // Update existing Niamey employee (null plant branch on update + own passport no warning)
        // plus new Chinese employee without China ID whose passport collides with existing DB row (warning)
        var updateNiamey = row("EN1"); updateNiamey.set(14, "Niamey"); updateNiamey.set(15, "Niamey Office");
        updateNiamey.set(10, niameySaved.getPassportNo()); updateNiamey.set(24, "Real data overwrite");
        var chinesePassportOnly = row("ECN2"); chinesePassportOnly.set(10, otherExisting.getPassportNo());
        var okFile = file(List.of(updateNiamey, chinesePassportOnly));
        var okPreview = importService.previewImport(okFile);
        assertTrue(okPreview.isValid(), okPreview.getErrors().toString());
        assertEquals(1, okPreview.getCreateCount());
        assertEquals(1, okPreview.getUpdateCount());
        assertEquals(1, okPreview.getWarnings().size());
        assertEquals("PASSPORT_DUPLICATE", okPreview.getWarnings().getFirst().getCode());
        assertEquals(4, okPreview.getWarnings().getFirst().getRowIndex());
        var committed = importService.commitImport(okFile, okPreview.getFileSha256());
        assertEquals(1, committed.getCreatedCount());
        assertEquals(1, committed.getUpdatedCount());
        var reloadedNiamey = employeeMapper.selectById(niameySaved.getId());
        assertNull(reloadedNiamey.getPlant());
        assertEquals("Real data overwrite", reloadedNiamey.getRemarks());
    }

    @Test
    void importsCleanedThreeHundredFortyRowFixture() throws Exception {
        byte[] bytes;
        try (var stream = getClass().getResourceAsStream("/excel/roster_production_340.xlsx")) {
            assertNotNull(stream);
            bytes = stream.readAllBytes();
        }
        stubAllSeedDepartments();
        var fixture = new MockMultipartFile("file", "roster_v2_340.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
        var preview = importService.previewImport(fixture);
        assertTrue(preview.isValid(), "Errors: " + preview.getErrors().stream().limit(10).toList());
        assertEquals(340, preview.getCreateCount());
        var commit = importService.commitImport(fixture, preview.getFileSha256());
        assertEquals(340, commit.getCreatedCount());
    }

    private void stubAllSeedDepartments() {        when(deptApi.getDeptListByNames(any())).thenReturn(List.of(
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50102L).setName("生产部").setParentId(50101L),
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50103L).setName("管道部").setParentId(50101L),
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50104L).setName("营地部").setParentId(50101L),
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50105L).setName("作业部").setParentId(50101L),
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50106L).setName("承包商").setParentId(50101L),
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50107L).setName("管理层").setParentId(50102L),
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50108L).setName("运行路").setParentId(50102L),
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50109L).setName("维护路").setParentId(50102L),
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50110L).setName("电站路").setParentId(50102L),
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(50111L).setName("工程师路").setParentId(50102L)));
        when(deptApi.getDept(anyLong())).thenAnswer(call -> {
            long id = call.getArgument(0);
            if (id >= 50107L && id <= 50111L) {
                return new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(id).setName("Section-" + id).setParentId(50102L);
            }
            if (id == 50106L) {
                return new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(id).setName("承包商").setParentId(50101L);
            }
            return new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(id).setName("管道部").setParentId(50101L);
        });
    }

    /** Stubs the mocked DeptApi / TopologyService with the real seeded 50101 tree and infra_config values. */
    private ConfigApi wireRealSeedTopology() throws Exception {
        Path root = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(root.resolve("sql/postgresql/personnel_menu_dict_init.sql"))) {
            root = root.getParent();
            assertNotNull(root, "repository SQL seed not found");
        }
        String sql = Files.readString(root.resolve("sql/postgresql/personnel_menu_dict_init.sql"));
        ConfigApi configApi = mock(ConfigApi.class);
        for (String key : List.of(AREAS_KEY, VACATION_KEY, POSITIONS_KEY)) {
            var matcher = Pattern.compile(Pattern.quote(key) + "', '((?:''|[^'])*+)'").matcher(sql);
            assertTrue(matcher.find(), key);
            when(configApi.getConfigValueByKey(key)).thenReturn(matcher.group(1).replace("''", "'"));
        }
        List<DeptRespDTO> allDepts = List.of(
                new DeptRespDTO().setId(50101L).setName("尼日尔公司").setParentId(0L),
                new DeptRespDTO().setId(50102L).setName("生产部").setParentId(50101L),
                new DeptRespDTO().setId(50103L).setName("管道部").setParentId(50101L),
                new DeptRespDTO().setId(50104L).setName("营地部").setParentId(50101L),
                new DeptRespDTO().setId(50105L).setName("作业部").setParentId(50101L),
                new DeptRespDTO().setId(50106L).setName("承包商").setParentId(50101L),
                new DeptRespDTO().setId(50107L).setName("管理层").setParentId(50102L),
                new DeptRespDTO().setId(50108L).setName("运行路").setParentId(50102L),
                new DeptRespDTO().setId(50109L).setName("维护路").setParentId(50102L),
                new DeptRespDTO().setId(50110L).setName("电站路").setParentId(50102L),
                new DeptRespDTO().setId(50111L).setName("工程师路").setParentId(50102L));
        Map<Long, DeptRespDTO> byId = allDepts.stream().collect(Collectors.toMap(DeptRespDTO::getId, d -> d));
        when(deptApi.getDept(anyLong())).thenAnswer(inv -> byId.get(inv.getArgument(0)));
        when(deptApi.getChildDeptList(anyLong())).thenAnswer(inv -> {
            // DeptApi.getChildDeptList walks the tree level by level and returns all descendants
            Long rootId = inv.getArgument(0);
            List<DeptRespDTO> descendants = new ArrayList<>();
            java.util.Set<Long> parents = new java.util.HashSet<>();
            parents.add(rootId);
            while (true) {
                java.util.Set<Long> currentParents = parents;
                List<DeptRespDTO> level = allDepts.stream().filter(d -> currentParents.contains(d.getParentId())).toList();
                if (level.isEmpty()) {
                    break;
                }
                descendants.addAll(level);
                parents = level.stream().map(DeptRespDTO::getId).collect(Collectors.toSet());
            }
            return descendants;
        });
        when(deptApi.getDeptListByNames(any())).thenAnswer(inv -> {
            Collection<String> names = inv.getArgument(0);
            return allDepts.stream().filter(d -> names.contains(d.getName())).toList();
        });

        var realTopology = new PersonnelDictTopologyServiceImpl();
        ReflectionTestUtils.setField(realTopology, "configApi", configApi);
        ReflectionTestUtils.setField(realTopology, "deptApi", deptApi);
        when(topologyService.getAreas()).thenAnswer(inv -> realTopology.getAreas());
        when(topologyService.getPositions()).thenAnswer(inv -> realTopology.getPositions());
        when(topologyService.getVacationRules()).thenAnswer(inv -> realTopology.getVacationRules());
        when(topologyService.derivePlant(anyString())).thenAnswer(inv -> realTopology.derivePlant(inv.getArgument(0)));
        doAnswer(inv -> {
            realTopology.validateAreaLocation(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(topologyService).validateAreaLocation(anyString(), anyString());
        when(topologyService.resolvePositionSection(anyLong(), anyString(), nullable(Long.class)))
                .thenAnswer(inv -> realTopology.resolvePositionSection(inv.getArgument(0), inv.getArgument(1), inv.getArgument(2)));
        return configApi;
    }

    private DeptRespDTO dept(long id, String name, long parentId) {
        return new DeptRespDTO().setId(id).setName(name).setParentId(parentId);
    }

    @Test
    void importMatchesDepartmentsOnlyInsideThePersonnelSubtree() throws Exception {
        // The tenant also holds legacy departments outside 50101 that share names with the seeded tree
        // (a second 生产部 under root 100, like the standard yudao seed rows on the real DB).
        when(deptApi.getDeptListByNames(any())).thenReturn(List.of(
                dept(101L, "生产部", 100L), dept(50102L, "生产部", 50101L),
                dept(50103L, "管道部", 50101L), dept(50108L, "运行路", 50102L)));
        when(deptApi.getChildDeptList(50101L)).thenReturn(List.of(
                dept(50102L, "生产部", 50101L), dept(50103L, "管道部", 50101L), dept(50108L, "运行路", 50102L)));
        var production = row("E1"); production.set(0, "生产部"); production.set(1, "运行路");
        var preview = importService.previewImport(file(List.of(production, row("E2"))));
        assertTrue(preview.isValid(), preview.getErrors().toString());
        assertEquals(2, preview.getCreateCount());
        assertEquals(0, preview.getErrors().size());
    }

    @Test
    void blankSectionOnUpdateImportKeepsTheStoredSection() throws Exception {
        var supervisor = row("E1"); supervisor.set(0, "生产部"); supervisor.set(1, "运行路"); supervisor.set(19, "Supervisor");
        var createFile = file(List.of(supervisor));
        importService.commitImport(createFile, importService.previewImport(createFile).getFileSha256());
        var created = employeeMapper.selectList().getFirst();
        assertEquals(50108L, created.getDeptId());

        var update = row("E1"); update.set(0, "生产部"); update.set(1, null); update.set(19, "Supervisor"); update.set(12, "87654321");
        var updateFile = file(List.of(update));
        var preview = importService.previewImport(updateFile);
        assertTrue(preview.isValid(), preview.getErrors().toString());
        assertEquals(1, preview.getUpdateCount());
        importService.commitImport(updateFile, preview.getFileSha256());
        var after = employeeMapper.selectById(created.getId());
        assertEquals(50108L, after.getDeptId());
        assertEquals("+22787654321", after.getPhoneNo());
    }

    @Test
    void topologyConfigAndDeptTreeAreReadOncePerImportRequest() throws Exception {
        ConfigApi configApi = wireRealSeedTopology();
        var rows = new ArrayList<List<Object>>();
        for (int i = 1; i <= 3; i++) {
            var r = row("E" + i); r.set(15, "Goumeri-CPF"); rows.add(r);
        }
        var preview = importService.previewImport(file(rows));
        assertTrue(preview.isValid(), preview.getErrors().toString());
        assertEquals(3, preview.getCreateCount());
        verify(configApi, times(1)).getConfigValueByKey(AREAS_KEY);
        verify(configApi, times(1)).getConfigValueByKey(POSITIONS_KEY);
        verify(deptApi, times(1)).getChildDeptList(50101L);
    }

    @Test
    void duplicateKeyRaceOnImportCommitMapsToEmployeeNoDuplicate() throws Exception {
        var mapper = mock(PersonnelEmployeeMapper.class);
        when(mapper.selectListByEmployeeNos(any())).thenReturn(List.of());
        when(mapper.selectListForUpdate(any())).thenReturn(List.of());
        when(mapper.selectList(any(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper.class))).thenReturn(List.of());
        when(mapper.insertBatch(anyList())).thenThrow(new org.springframework.dao.DuplicateKeyException("uk_pe_employee_no"));
        ReflectionTestUtils.setField(importService, "employeeMapper", mapper);
        try {
            var file = file(List.of(row("E1")));
            String sha = importService.previewImport(file).getFileSha256();
            assertServiceException(() -> importService.commitImport(file, sha), EMPLOYEE_NO_DUPLICATE);
        } finally {
            ReflectionTestUtils.setField(importService, "employeeMapper", employeeMapper);
        }
    }

}
