package cn.iocoder.yudao.module.personnel.service.topology;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelCertificateTypeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelPositionSectionDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.topology.PersonnelCertificateTypeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.topology.PersonnelPositionSectionMapper;
import cn.iocoder.yudao.module.personnel.dal.redis.PersonnelCertificateTypeRedisDAO;
import cn.iocoder.yudao.module.personnel.dal.redis.PersonnelPositionSectionRedisDAO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyServiceImpl.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class PersonnelDictTopologyServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private PersonnelDictTopologyServiceImpl service;
    @Mock private ConfigApi configApi;
    @Mock private DeptApi deptApi;
    @Mock private PersonnelPositionSectionMapper positionSectionMapper;
    @Mock private PersonnelPositionSectionRedisDAO positionSectionRedisDAO;
    @Mock private PersonnelCertificateTypeMapper certificateTypeMapper;
    @Mock private PersonnelCertificateTypeRedisDAO certificateTypeRedisDAO;

    private String readSeedSql() throws Exception {
        Path root = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(root.resolve("sql/postgresql/personnel_menu_dict_init.sql"))) {
            root = root.getParent();
            assertNotNull(root, "repository SQL seed not found");
        }
        return Files.readString(root.resolve("sql/postgresql/personnel_menu_dict_init.sql"));
    }

    private String seedConfig(String sql, String key) {
        var matcher = Pattern.compile(Pattern.quote(key) + "', '((?:''|[^'])*+)'").matcher(sql);
        assertTrue(matcher.find(), key);
        return matcher.group(1).replace("''", "'");
    }

    public static List<PersonnelPositionSectionDO> parseSeedPositions(String sql) {
        int start = sql.indexOf("INSERT INTO personnel_position_section");
        assertTrue(start >= 0, "personnel_position_section seed block not found");
        String block = sql.substring(start);
        var matcher = Pattern.compile(
                "\\((\\d+),\\s*(\\d+),\\s*'((?:''|[^'])*+)',\\s*'((?:''|[^'])*+)',\\s*'((?:''|[^'])*+)',\\s*(\\d+),\\s*(\\d+),\\s*(\\d+),\\s*'((?:''|[^'])*+)'\\)")
                .matcher(block);
        List<PersonnelPositionSectionDO> rows = new ArrayList<>();
        while (matcher.find()) {
            PersonnelPositionSectionDO row = new PersonnelPositionSectionDO();
            row.setId(Long.parseLong(matcher.group(1)));
            row.setDeptId(Long.parseLong(matcher.group(2)));
            row.setPositionName(matcher.group(3).replace("''", "'"));
            row.setSectionCode(matcher.group(4));
            row.setSectionName(matcher.group(5));
            row.setSectionDeptId(Long.parseLong(matcher.group(6)));
            row.setSort(Integer.parseInt(matcher.group(7)));
            row.setStatus(Integer.parseInt(matcher.group(8)));
            row.setRemark(matcher.group(9).replace("''", "'"));
            rows.add(row);
        }
        return rows;
    }

    public static List<PersonnelCertificateTypeDO> parseSeedCertificates(String sql) {
        int start = sql.indexOf("INSERT INTO personnel_certificate_type");
        assertTrue(start >= 0, "personnel_certificate_type seed block not found");
        String block = sql.substring(start);
        var matcher = Pattern.compile(
                "\\((\\d+),\\s*'((?:''|[^'])*+)',\\s*'((?:''|[^'])*+)',\\s*'((?:''|[^'])*+)',\\s*(\\d+),\\s*(\\d+),\\s*'((?:''|[^'])*+)'\\)")
                .matcher(block);
        List<PersonnelCertificateTypeDO> rows = new ArrayList<>();
        while (matcher.find()) {
            PersonnelCertificateTypeDO row = new PersonnelCertificateTypeDO();
            row.setId(Long.parseLong(matcher.group(1)));
            row.setCode(matcher.group(2));
            row.setName(matcher.group(3).replace("''", "'"));
            row.setEnglishName(matcher.group(4).replace("''", "'"));
            row.setSort(Integer.parseInt(matcher.group(5)));
            row.setStatus(Integer.parseInt(matcher.group(6)));
            row.setRemark(matcher.group(7).replace("''", "'"));
            rows.add(row);
        }
        return rows;
    }

    @Test
    void parsesSeededSixAreasNineSectionsAndOneHundredThirtyTwoPositionsWithRedisCache() throws Exception {
        String sql = readSeedSql();
        when(configApi.getConfigValueByKey(AREAS_KEY)).thenReturn(seedConfig(sql, AREAS_KEY));
        when(configApi.getConfigValueByKey(VACATION_KEY)).thenReturn(seedConfig(sql, VACATION_KEY));

        List<PersonnelPositionSectionDO> seededRows = parseSeedPositions(sql);
        assertEquals(132, seededRows.size());
        List<PersonnelCertificateTypeDO> seededCerts = parseSeedCertificates(sql);
        assertEquals(12, seededCerts.size());
        AtomicReference<List<PersonnelPositionSectionDO>> redisStore = new AtomicReference<>(List.of());
        when(positionSectionRedisDAO.getAll()).thenAnswer(inv -> redisStore.get());
        doAnswer(inv -> {
            redisStore.set(List.copyOf(inv.getArgument(0)));
            return null;
        }).when(positionSectionRedisDAO).putAll(anyList());
        when(positionSectionMapper.selectEnabledList()).thenReturn(seededRows);

        AtomicReference<List<PersonnelCertificateTypeDO>> certRedisStore = new AtomicReference<>(List.of());
        when(certificateTypeRedisDAO.getAll()).thenAnswer(inv -> certRedisStore.get());
        doAnswer(inv -> {
            certRedisStore.set(List.copyOf(inv.getArgument(0)));
            return null;
        }).when(certificateTypeRedisDAO).putAll(anyList());
        when(certificateTypeMapper.selectEnabledList()).thenReturn(seededCerts);

        var sections = List.of(
                section(103L, "管理层"), section(106L, "运行路"), section(112L, "维护路"),
                section(120L, "电站路"), section(121L, "工程师路"), section(124L, "生产支持"),
                section(125L, "生产路"), section(126L, "厂家技服人员"), section(127L, "培训路"));
        when(deptApi.getChildDeptList(101L)).thenReturn(sections);
        when(deptApi.getChildDeptList(100L)).thenReturn(sections);

        assertEquals(6, service.getAreas().size());
        assertEquals("PLANT_1", service.derivePlant("Goumeri"));
        assertEquals("PLANT_2", service.derivePlant("Koulele"));
        assertNull(service.derivePlant("Niamey"));
        assertThrows(ServiceException.class, () -> service.derivePlant("Unknown"));
        service.validateAreaLocation("Goumeri", "Goumeri-CAMP");
        assertThrows(ServiceException.class, () -> service.validateAreaLocation("Niamey", "Goumeri-CAMP"));

        // 1st read: cache miss -> queries DB once and persists Redis Hash Map
        assertEquals(132, service.getPositions().size());
        assertEquals(12, service.getCertificates().size());
        verify(positionSectionMapper, times(1)).selectEnabledList();
        verify(positionSectionRedisDAO, times(1)).putAll(seededRows);
        verify(certificateTypeMapper, times(1)).selectEnabledList();
        verify(certificateTypeRedisDAO, times(1)).putAll(seededCerts);

        // 2nd read: hits Redis Hash Map -> ZERO additional DB queries!
        var snapshot = service.loadSnapshot();
        verify(positionSectionMapper, times(1)).selectEnabledList();
        verify(certificateTypeMapper, times(1)).selectEnabledList();

        // Verify multi-select certificates normalization (including H₂S alias, NONE/无 -> null, invalid rejection)
        assertNull(snapshot.normalizeCertificates(null));
        assertNull(snapshot.normalizeCertificates(""));
        assertNull(snapshot.normalizeCertificates("无"));
        assertEquals("电工证, 气体检测员证 (AGT), 硫化氢防护证 (H2S)",
                snapshot.normalizeCertificates("硫化氢防护证（H₂S）, 电工证, AGT, 无"));
        assertThrows(ServiceException.class, () -> snapshot.normalizeCertificates("电工证, 不存在的证"));

        // Verify exact 1:1 auto-mapping across all sections
        assertEquals(103L, snapshot.resolvePositionSection(101L, "Deputy Manager", null));
        assertEquals(106L, snapshot.resolvePositionSection(101L, "Operation Supervisor", null));
        assertEquals(112L, snapshot.resolvePositionSection(101L, "Supervisor", null));
        assertEquals(112L, snapshot.resolvePositionSection(101L, "System Engineer", null));
        assertEquals(112L, snapshot.resolvePositionSection(101L, "system engineer", null));
        assertEquals(120L, snapshot.resolvePositionSection(101L, "Solar Operator", null));
        assertEquals(121L, snapshot.resolvePositionSection(101L, "Engineering Superintendent", null));
        assertEquals(124L, snapshot.resolvePositionSection(101L, "Foreman Assistant-FSF", null));
        assertEquals(125L, snapshot.resolvePositionSection(101L, "Production Engineer", null));
        assertEquals(125L, snapshot.resolvePositionSection(101L, "Planner", null));
        assertEquals(126L, snapshot.resolvePositionSection(101L, "ESP Engineer", null));
        assertEquals(126L, snapshot.resolvePositionSection(101L, "esp engineer", null));
        // Existing employee changing position automatically remaps to the new position's section!
        assertEquals(121L, snapshot.resolvePositionSection(112L, "Engineering Superintendent", null));
        // Double-space variant in Power Plant resolves unambiguously to 120
        assertEquals(120L, snapshot.resolvePositionSection(101L, "Sokor-FPF PP - Jichai Operator", null));
        // Explicit mismatched section is still rejected
        assertThrows(ServiceException.class, () -> snapshot.resolvePositionSection(101L, "Supervisor", 120L));
        assertThrows(ServiceException.class, () -> snapshot.resolvePositionSection(101L, "Unknown", null));
        // Non-production departments pass through
        assertEquals(102L, snapshot.resolvePositionSection(102L, "Free text", null));
        assertEquals(102L, snapshot.resolvePositionSection(102L, "Free text", 102L));
        assertThrows(ServiceException.class, () -> snapshot.resolvePositionSection(102L, "Free text", 118L));
        assertEquals(new PersonnelDictTopologyService.VacationRules(2, 35, 7), service.getVacationRules());
    }

    @Test
    void invalidAndIncompleteConfigurationFailsClosed() {
        when(configApi.getConfigValueByKey(AREAS_KEY)).thenReturn(
                null, "[]", "invalid", "[null]",
                "[{\"areaCode\":null,\"plantCode\":\"PLANT_1\",\"workLocations\":[\"A\"]}]",
                "[{\"areaCode\":\"Unknown\",\"plantCode\":\"PLANT_1\",\"workLocations\":[\"A\"]}]",
                "[{\"areaCode\":\"Goumeri\",\"plantCode\":\"PLANT_1\",\"workLocations\":[\"A\"]},{\"areaCode\":\"Goumeri\",\"plantCode\":\"PLANT_1\",\"workLocations\":[\"B\"]}]",
                "[{\"areaCode\":\"Goumeri\",\"plantCode\":\"PLANT_1\",\"workLocations\":null}]",
                "[{\"areaCode\":\"Goumeri\",\"plantCode\":\"PLANT_1\",\"workLocations\":[]}]",
                "[{\"areaCode\":\"Goumeri\",\"plantCode\":\"PLANT_1\",\"workLocations\":[\" \"]}]",
                "[{\"areaCode\":\"Goumeri\",\"plantCode\":\"PLANT_1\",\"workLocations\":[\"A\",\"A\"]}]",
                "[{\"areaCode\":\"Goumeri\",\"plantCode\":\"PLANT_1\",\"workLocations\":[\"A\"]}]");
        for (int i = 0; i < 12; i++) {
            assertThrows(IllegalStateException.class, service::getAreas, "area case " + i);
        }
        when(positionSectionRedisDAO.getAll()).thenReturn(List.of());
        when(deptApi.getChildDeptList(101L)).thenReturn(null);
        when(positionSectionMapper.selectEnabledList()).thenReturn(List.of(posRow(101L, "Operator", 106L)));
        assertThrows(IllegalStateException.class, service::getPositions);
        assertEquals(102L, new PersonnelDictTopologyService.TopologySnapshot(List.of(), List.of(), java.util.Set.of(), java.util.Map.of())
                .resolvePositionSection(102L, "Free text", null));

        when(deptApi.getChildDeptList(101L)).thenReturn(List.of(section(106L, "运行路"), new DeptRespDTO().setId(50199L).setParentId(100L).setName("其他")));
        List<List<PersonnelPositionSectionDO>> badRows = List.of(
                List.of(),
                java.util.Collections.singletonList(null),
                List.of(posRow(102L, "Operator", 106L)),
                List.of(posRow(101L, " ", 106L)),
                List.of(posRow(101L, "Op", 106L), posRow(101L, "Op", 106L)),
                List.of(posRow(101L, "Op", null)),
                List.of(posRow(101L, "Op", 50199L)));
        for (int i = 0; i < badRows.size(); i++) {
            when(positionSectionMapper.selectEnabledList()).thenReturn(badRows.get(i));
            assertThrows(IllegalStateException.class, service::getPositions, "position case " + i);
        }

        when(configApi.getConfigValueByKey(VACATION_KEY)).thenReturn(
                null, "invalid",
                "{\"chineseMonths\":2}",
                "{\"chineseMonths\":0,\"nonChineseDays\":35,\"warningLeadDays\":7}",
                "{\"chineseMonths\":2,\"nonChineseDays\":0,\"warningLeadDays\":7}",
                "{\"chineseMonths\":2,\"nonChineseDays\":35,\"warningLeadDays\":-1}");
        assertEquals(new PersonnelDictTopologyService.VacationRules(2, 35, 7), service.getVacationRules());
        for (int i = 0; i < 5; i++) {
            assertThrows(IllegalStateException.class, service::getVacationRules, "vacation case " + i);
        }
    }

    @Test
    void plantIsDerivedFromConfigNotFromHardCodedCode() {
        when(configApi.getConfigValueByKey(AREAS_KEY)).thenReturn("""
                [{"areaCode":"Goumeri","plantCode":"PLANT_1","workLocations":["Goumeri-CPF"]},
                 {"areaCode":"Sokor","plantCode":"PLANT_1","workLocations":["Sokor-FPF"]},
                 {"areaCode":"Jaouro","plantCode":"PLANT_1","workLocations":["Jaouro-FPF"]},
                 {"areaCode":"Dibeilla","plantCode":"PLANT_1","workLocations":["Dibeilla-CPF"]},
                 {"areaCode":"Koulele","plantCode":"PLANT_2","workLocations":["Koulele-CPF"]},
                 {"areaCode":"Niamey","plantCode":null,"workLocations":["Niamey Office"]}]""");
        assertEquals("PLANT_1", service.derivePlant("Dibeilla"));
        assertNull(service.derivePlant("Niamey"));
    }

    @Test
    void invalidPlantCodesAndNonNullNiameyFailClosed() {
        String template = """
                [{"areaCode":"Goumeri","plantCode":%s,"workLocations":["Goumeri-CPF"]},
                 {"areaCode":"Sokor","plantCode":"PLANT_1","workLocations":["Sokor-FPF"]},
                 {"areaCode":"Jaouro","plantCode":"PLANT_1","workLocations":["Jaouro-FPF"]},
                 {"areaCode":"Dibeilla","plantCode":"PLANT_2","workLocations":["Dibeilla-CPF"]},
                 {"areaCode":"Koulele","plantCode":"PLANT_2","workLocations":["Koulele-CPF"]},
                 {"areaCode":"Niamey","plantCode":%s,"workLocations":["Niamey Office"]}]""";
        var badConfigs = List.of(
                template.formatted("\"PLANT_1\"", "\"PLANT_1\""),
                template.formatted("\"PLANT_1\"", "\"\""),
                template.formatted("null", "null"),
                template.formatted("\"PLANT_3\"", "null"),
                template.formatted("\"plant_1\"", "null"),
                template.formatted("\"\"", "null"));
        for (int i = 0; i < badConfigs.size(); i++) {
            when(configApi.getConfigValueByKey(AREAS_KEY)).thenReturn(badConfigs.get(i));
            assertThrows(IllegalStateException.class, service::getAreas, "plantCode case " + i);
        }
    }

    @Test
    void warmUpRefreshesEvenWhenCacheAlreadyPopulatedAndEmptyCertificatesFailClosed() {
        when(positionSectionMapper.selectEnabledList()).thenReturn(List.of(posRow(101L, "Operator", 106L)));
        var cert = new PersonnelCertificateTypeDO();
        cert.setCode("ELECTRICIAN");
        cert.setName("电工证");
        cert.setEnglishName("Electrician Certificate");
        cert.setSort(1);
        cert.setStatus(0);
        when(certificateTypeMapper.selectEnabledList()).thenReturn(List.of(cert));

        service.warmUpTopologyCaches();
        verify(positionSectionRedisDAO, times(1)).putAll(anyList());
        verify(certificateTypeRedisDAO, times(1)).putAll(anyList());

        when(certificateTypeRedisDAO.getAll()).thenReturn(List.of());
        when(certificateTypeMapper.selectEnabledList()).thenReturn(List.of());
        assertThrows(IllegalStateException.class, service::getCertificates);
    }

    private static DeptRespDTO section(long id, String name) {
        return new DeptRespDTO().setId(id).setParentId(101L).setName(name);
    }

    private static PersonnelPositionSectionDO posRow(Long deptId, String pos, Long secId) {
        PersonnelPositionSectionDO row = new PersonnelPositionSectionDO();
        row.setDeptId(deptId);
        row.setPositionName(pos);
        row.setSectionDeptId(secId);
        row.setSectionCode("OPS");
        row.setSectionName("运行路");
        row.setSort(1);
        row.setStatus(0);
        return row;
    }
}
