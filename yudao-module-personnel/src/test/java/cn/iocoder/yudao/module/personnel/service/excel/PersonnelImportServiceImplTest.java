package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.personnel.PersonnelV2TestSupport;
import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelPositionSectionDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.topology.PersonnelPositionSectionMapper;
import cn.iocoder.yudao.module.personnel.dal.redis.PersonnelPositionSectionRedisDAO;
import cn.iocoder.yudao.module.personnel.service.excel.adapter.RosterGeneralExcelAdapter;
import cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyServiceImpl;
import cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyServiceTest;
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

    private List<List<String>> legacy25Headers() {
        List<List<String>> list = new ArrayList<>();
        for (int i = 0; i < RosterGeneralExcelAdapter.CHINESE_HEADERS.size(); i++) {
            if ("持证情况".equals(RosterGeneralExcelAdapter.CHINESE_HEADERS.get(i))) {
                continue;
            }
            list.add(List.of(RosterGeneralExcelAdapter.CHINESE_HEADERS.get(i),
                    RosterGeneralExcelAdapter.ENGLISH_HEADERS.get(i)));
        }
        return list;
    }

    private MockMultipartFile file(List<List<Object>> rows) {
        var out = new ByteArrayOutputStream();
        FesodSheet.write(out).head(legacy25Headers()).sheet().doWrite(rows);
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
        var old = insert("E1"); old.setDeptId(118L); employeeMapper.updateById(old);
        scope(false, Set.of(102L), Set.of("PLANT_1"), false);
        var file = file(List.of(row("E1"))); var preview = importService.previewImport(file);
        assertFalse(preview.isValid());
        assertEquals("IMPORT_OUT_OF_WRITE_SCOPE", preview.getErrors().getFirst().getCode());
        assertFalse(preview.getErrors().getFirst().getMessage().contains("E1"));
        assertServiceException(() -> importService.commitImport(file, preview.getFileSha256()), IMPORT_CONFLICT_UNRESOLVED);
    }

    @Test
    void targetScopeRejectsAnotherPlantAndPureContractor() throws Exception {
        scope(false, Set.of(102L), Set.of("PLANT_1"), false);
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
        var old = insert("E1"); var changed = row("E1"); changed.set(15, "Office"); // a valid location in the mock topology
        var file = file(List.of(changed)); var preview = importService.previewImport(file); assertTrue(preview.isValid());
        pending(old);
        assertServiceException(() -> importService.commitImport(file, preview.getFileSha256()), IMPORT_CONFLICT_UNRESOLVED);
        assertEquals("CPF", employeeMapper.selectById(old.getId()).getWorkLocation());
        var staticFile = file(List.of(row("E1"))); var staticPreview = importService.previewImport(staticFile);
        assertTrue(staticPreview.isValid());
        assertEquals(1, importService.commitImport(staticFile, staticPreview.getFileSha256()).getUpdatedCount());
        scope(false, Set.of(102L), Set.of("PLANT_2"), false);
        assertServiceException(() -> importService.commitImport(staticFile, staticPreview.getFileSha256()), IMPORT_CONFLICT_UNRESOLVED);
    }

    @Test
    void productionDepartmentAndSectionResolveTogetherAndCanAutofill() throws Exception {
        var raw = row("E1"); raw.set(0, "生产部"); raw.set(1, "运行路");
        var file = file(List.of(raw)); var preview = importService.previewImport(file); assertTrue(preview.isValid());
        importService.commitImport(file, preview.getFileSha256());
        assertEquals(106L, employeeMapper.selectList().getFirst().getDeptId());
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
    void real20261209WorkbookPreviewsWithZeroErrorsAndCreatesAllRows() throws Exception {
        wireRealSeedTopology();

        byte[] bytes;
        try (var stream = getClass().getResourceAsStream("/excel/roster_production_20261209.xlsx")) {
            assertNotNull(stream, "20261209 24-column workbook resource missing");
            bytes = stream.readAllBytes();
        }
        var workbook = new MockMultipartFile("file", "roster_production_20261209.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
        var preview = importService.previewImport(workbook);
        assertTrue(preview.isValid(), () -> "errors=" + preview.getErrors().size() + " sample=" + preview.getErrors().stream().limit(5).toList());
        assertEquals(0, preview.getErrors().size());
        assertEquals(333, preview.getCreateCount());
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
        var badHeaders = new ArrayList<>(legacy25Headers());
        badHeaders.set(24, List.of("未知列", "Unknown Column"));
        FesodSheet.write(badHeaderOut).head(badHeaders).sheet().doWrite(List.of(row("E1")));
        assertServiceException(() -> importService.previewImport(new MockMultipartFile("file", "bad-header.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", badHeaderOut.toByteArray())), IMPORT_FILE_INVALID);
        // English-only duplicate header rows + blank row inside sheet are accepted cleanly
        var enOut = new ByteArrayOutputStream();
        var enHeaders = legacy25Headers().stream().map(h -> List.of(h.get(1), h.get(1))).toList();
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
        var badArea = row("EA1"); badArea.set(14, "Goumeri"); badArea.set(15, "BadLoc"); // not in the mock topology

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
    void importsNewTwentyFourColumnTemplateWithoutSectionColumnAndAutoMapsSections() throws Exception {
        byte[] bytes;
        try (var stream = getClass().getResourceAsStream("/excel/roster_production_20261209.xlsx")) {
            assertNotNull(stream);
            bytes = stream.readAllBytes();
        }
        wireRealSeedTopology();
        var fixture = new MockMultipartFile("file", "roster_v2_20261209.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
        var preview = importService.previewImport(fixture);
        assertTrue(preview.isValid(), "Errors: " + preview.getErrors().stream().limit(10).toList());
        assertEquals(333, preview.getCreateCount());
        var commit = importService.commitImport(fixture, preview.getFileSha256());
        assertEquals(333, commit.getCreatedCount());

        // Verify auto-mapped sections from personnel_position_section (no Section column in Excel!)
        var byNo = employeeMapper.selectList().stream()
                .collect(Collectors.toMap(e -> e.getEmployeeNo(), e -> e));
        assertEquals(103L, byNo.get("NP0001").getDeptId()); // Deputy Manager -> 管理层
        assertEquals(124L, byNo.get("NP0008").getDeptId()); // Foreman Assistant-FSF -> 生产支持
        assertEquals(125L, byNo.get("NP0335").getDeptId()); // Production Engineer -> 生产路
        assertEquals(126L, byNo.get("NP0329").getDeptId()); // ESP Engineer -> 厂家技服人员
        assertEquals(112L, byNo.get("NP0312").getDeptId()); // System Engineer -> 维护路
        assertEquals(112L, byNo.get("NP0148").getDeptId()); // Supervisor -> 维护路
    }

    private record SeedWiring(ConfigApi configApi, PersonnelPositionSectionMapper positionMapper,
                              PersonnelPositionSectionRedisDAO redisDAO) { }

    /** Stubs DeptApi / TopologyService with the real seeded 100 tree, 9 sections, and 132 position rows. */
    private SeedWiring wireRealSeedTopology() throws Exception {
        Path root = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(root.resolve("sql/postgresql/personnel_menu_dict_init.sql"))) {
            root = root.getParent();
            assertNotNull(root, "repository SQL seed not found");
        }
        String sql = Files.readString(root.resolve("sql/postgresql/personnel_menu_dict_init.sql"));
        ConfigApi configApi = mock(ConfigApi.class);
        for (String key : List.of(AREAS_KEY, VACATION_KEY)) {
            var matcher = Pattern.compile(Pattern.quote(key) + "', '((?:''|[^'])*+)'").matcher(sql);
            assertTrue(matcher.find(), key);
            when(configApi.getConfigValueByKey(key)).thenReturn(matcher.group(1).replace("''", "'"));
        }
        List<PersonnelPositionSectionDO> seededPositions = PersonnelDictTopologyServiceTest.parseSeedPositions(sql);
        assertEquals(132, seededPositions.size());
        PersonnelPositionSectionMapper positionMapper = mock(PersonnelPositionSectionMapper.class);
        when(positionMapper.selectEnabledList()).thenReturn(seededPositions);
        PersonnelPositionSectionRedisDAO redisDAO = mock(PersonnelPositionSectionRedisDAO.class);
        var redisStore = new java.util.concurrent.atomic.AtomicReference<List<PersonnelPositionSectionDO>>(List.of());
        when(redisDAO.getAll()).thenAnswer(inv -> redisStore.get());
        doAnswer(inv -> {
            redisStore.set(List.copyOf(inv.getArgument(0)));
            return null;
        }).when(redisDAO).putAll(anyList());

        Integer enabled = cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus();
        List<DeptRespDTO> allDepts = List.of(
                new DeptRespDTO().setId(100L).setName("尼日尔公司").setParentId(0L).setStatus(enabled),
                new DeptRespDTO().setId(101L).setName("生产部").setParentId(100L).setStatus(enabled),
                new DeptRespDTO().setId(102L).setName("管道部").setParentId(100L).setStatus(enabled),
                new DeptRespDTO().setId(118L).setName("营地部").setParentId(100L).setStatus(enabled),
                new DeptRespDTO().setId(122L).setName("作业部").setParentId(100L).setStatus(enabled),
                new DeptRespDTO().setId(123L).setName("承包商").setParentId(100L).setStatus(enabled),
                new DeptRespDTO().setId(103L).setName("管理层").setParentId(101L).setStatus(enabled),
                new DeptRespDTO().setId(106L).setName("运行路").setParentId(101L).setStatus(enabled),
                new DeptRespDTO().setId(112L).setName("维护路").setParentId(101L).setStatus(enabled),
                new DeptRespDTO().setId(120L).setName("电站路").setParentId(101L).setStatus(enabled),
                new DeptRespDTO().setId(121L).setName("工程师路").setParentId(101L).setStatus(enabled),
                new DeptRespDTO().setId(124L).setName("生产支持").setParentId(101L).setStatus(enabled),
                new DeptRespDTO().setId(125L).setName("生产路").setParentId(101L).setStatus(enabled),
                new DeptRespDTO().setId(126L).setName("厂家技服人员").setParentId(101L).setStatus(enabled),
                new DeptRespDTO().setId(127L).setName("培训路").setParentId(101L).setStatus(enabled));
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
        ReflectionTestUtils.setField(realTopology, "positionSectionMapper", positionMapper);
        ReflectionTestUtils.setField(realTopology, "positionSectionRedisDAO", redisDAO);
        when(topologyService.loadSnapshot()).thenAnswer(inv -> realTopology.loadSnapshot());
        return new SeedWiring(configApi, positionMapper, redisDAO);
    }

    private DeptRespDTO dept(long id, String name, long parentId) {
        return new DeptRespDTO().setId(id).setName(name).setParentId(parentId);
    }

    @Test
    void importMatchesDepartmentsOnlyInsideThePersonnelSubtree() throws Exception {
        // Even if another root exists with same-named departments outside root 100, import resolves only inside 100.
        when(deptApi.getDeptListByNames(any())).thenReturn(List.of(
                dept(901L, "生产部", 900L), dept(101L, "生产部", 100L),
                dept(102L, "管道部", 100L), dept(106L, "运行路", 101L)));
        when(deptApi.getChildDeptList(100L)).thenReturn(List.of(
                dept(101L, "生产部", 100L), dept(102L, "管道部", 100L), dept(106L, "运行路", 101L)));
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
        assertEquals(106L, created.getDeptId());

        var update = row("E1"); update.set(0, "生产部"); update.set(1, null); update.set(19, "Supervisor"); update.set(12, "87654321");
        var updateFile = file(List.of(update));
        var preview = importService.previewImport(updateFile);
        assertTrue(preview.isValid(), preview.getErrors().toString());
        assertEquals(1, preview.getUpdateCount());
        importService.commitImport(updateFile, preview.getFileSha256());
        var after = employeeMapper.selectById(created.getId());
        assertEquals(106L, after.getDeptId());
        assertEquals("+22787654321", after.getPhoneNo());
    }

    @Test
    void topologyConfigAndDeptTreeAreReadOncePerImportRequest() throws Exception {
        SeedWiring wiring = wireRealSeedTopology();
        var rows = new ArrayList<List<Object>>();
        for (int i = 1; i <= 3; i++) {
            var r = row("E" + i); r.set(15, "Goumeri-CPF"); rows.add(r);
        }
        var workbook = file(rows);
        var preview = importService.previewImport(workbook);
        assertTrue(preview.isValid(), preview.getErrors().toString());
        assertEquals(3, preview.getCreateCount());
        verify(wiring.configApi(), times(1)).getConfigValueByKey(AREAS_KEY);
        verify(wiring.positionMapper(), times(1)).selectEnabledList();
        verify(wiring.redisDAO(), times(1)).putAll(anyList());
        verify(deptApi, times(1)).getChildDeptList(100L);
        verify(deptApi, never()).getChildDeptList(101L);
        verify(deptApi, never()).getDept(anyLong());
        verify(deptApi, never()).validateDeptList(any());

        clearInvocations(wiring.configApi(), wiring.positionMapper(), wiring.redisDAO(), deptApi);
        var commit = importService.commitImport(workbook, preview.getFileSha256());
        assertEquals(3, commit.getCreatedCount());
        verify(wiring.configApi(), times(1)).getConfigValueByKey(AREAS_KEY);
        // Commit hits the persistent Redis Hash Map with ZERO DB queries to personnel_position_section!
        verify(wiring.redisDAO(), times(1)).getAll();
        verify(wiring.positionMapper(), never()).selectEnabledList();
        verify(deptApi, times(1)).getChildDeptList(100L);
        verify(deptApi, never()).getChildDeptList(101L);
        verify(deptApi, never()).getDept(anyLong());
        verify(deptApi, never()).validateDeptList(any());
    }

    @Test
    void importRejectsDisabledDepartmentInSnapshot() throws Exception {
        wireRealSeedTopology();
        var disabled = List.of(
                dept(101L, "生产部", 100L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus()),
                dept(102L, "管道部", 100L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.DISABLE.getStatus()),
                dept(103L, "管理层", 101L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus()),
                dept(106L, "运行路", 101L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus()),
                dept(112L, "维护路", 101L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus()),
                dept(120L, "电站路", 101L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus()),
                dept(121L, "工程师路", 101L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus()),
                dept(124L, "生产支持", 101L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus()),
                dept(125L, "生产路", 101L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus()),
                dept(126L, "厂家技服人员", 101L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus()),
                dept(127L, "培训路", 101L).setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.ENABLE.getStatus()));
        when(deptApi.getChildDeptList(100L)).thenReturn(disabled);
        var r = row("E1"); r.set(15, "Goumeri-CPF");
        var preview = importService.previewImport(file(List.of(r)));
        assertFalse(preview.isValid());
        assertEquals("IMPORT_ROW_INVALID", preview.getErrors().getFirst().getCode());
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

    @Test
    void certificatesColumnSupportsMultiSelectExplicitClearBlankPreserveAndRejectsUnknownOptionalHeader() throws Exception {
        // 25-column workbook without Section（路）, with 持证情况
        List<List<String>> certHeaders = new ArrayList<>();
        for (int i = 0; i < RosterGeneralExcelAdapter.CHINESE_HEADERS.size(); i++) {
            if ("Section（路）".equals(RosterGeneralExcelAdapter.CHINESE_HEADERS.get(i))) {
                continue;
            }
            certHeaders.add(List.of(RosterGeneralExcelAdapter.CHINESE_HEADERS.get(i),
                    RosterGeneralExcelAdapter.ENGLISH_HEADERS.get(i)));
        }
        List<Object> createRow = new ArrayList<>(Arrays.asList("管道部", "ECERT1", "张三", "Zhang San", "Male",
                "1974-12-08", "ignored", "O", "Chinese", "PECERT1", null, "12345678", "e@example.com",
                "Goumeri", "CPF", "CPTDC", "OWN_DIRECT", null, "Engineer", null, "电工证, AGT",
                "ON_DUTY_DAY", null, null, null));
        var createOut = new ByteArrayOutputStream();
        FesodSheet.write(createOut).head(certHeaders).sheet().doWrite(List.of(createRow));
        var createFile = new MockMultipartFile("file", "cert.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", createOut.toByteArray());
        var createPreview = importService.previewImport(createFile);
        assertTrue(createPreview.isValid(), createPreview.getErrors().toString());
        importService.commitImport(createFile, createPreview.getFileSha256());
        var saved = employeeMapper.selectList().getFirst();
        assertEquals("电工证, 气体检测员证 (AGT)", saved.getCertificates());

        // Blank cell on update preserves stored certificates
        var blankCertRow = new ArrayList<>(createRow);
        blankCertRow.set(20, null);
        var blankOut = new ByteArrayOutputStream();
        FesodSheet.write(blankOut).head(certHeaders).sheet().doWrite(List.of(blankCertRow));
        var blankFile = new MockMultipartFile("file", "cert-blank.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", blankOut.toByteArray());
        var blankPreview = importService.previewImport(blankFile);
        assertTrue(blankPreview.isValid(), blankPreview.getErrors().toString());
        importService.commitImport(blankFile, blankPreview.getFileSha256());
        assertEquals("电工证, 气体检测员证 (AGT)", employeeMapper.selectById(saved.getId()).getCertificates());

        // Explicit "无" clears stored certificates to NULL
        var clearCertRow = new ArrayList<>(createRow);
        clearCertRow.set(20, "无");
        var clearOut = new ByteArrayOutputStream();
        FesodSheet.write(clearOut).head(certHeaders).sheet().doWrite(List.of(clearCertRow));
        var clearFile = new MockMultipartFile("file", "cert-clear.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", clearOut.toByteArray());
        var clearPreview = importService.previewImport(clearFile);
        assertTrue(clearPreview.isValid(), clearPreview.getErrors().toString());
        importService.commitImport(clearFile, clearPreview.getFileSha256());
        assertNull(employeeMapper.selectById(saved.getId()).getCertificates());

        // Unknown optional header replacing 持证情况 is rejected instead of silently ignored
        var unknownHeaders = new ArrayList<>(certHeaders);
        unknownHeaders.set(20, List.of("证书", "Unknown Cert Header"));
        var unknownOut = new ByteArrayOutputStream();
        FesodSheet.write(unknownOut).head(unknownHeaders).sheet().doWrite(List.of(createRow));
        var unknownFile = new MockMultipartFile("file", "cert-unknown.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", unknownOut.toByteArray());
        assertServiceException(() -> importService.previewImport(unknownFile), IMPORT_FILE_INVALID);
    }

}
