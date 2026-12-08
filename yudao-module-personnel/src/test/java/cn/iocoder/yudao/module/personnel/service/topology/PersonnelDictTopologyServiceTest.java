package cn.iocoder.yudao.module.personnel.service.topology;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyServiceImpl.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PersonnelDictTopologyServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private PersonnelDictTopologyServiceImpl service;
    @Mock private ConfigApi configApi;
    @Mock private DeptApi deptApi;

    private String seed(String key) throws Exception {
        Path root = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(root.resolve("sql/postgresql/personnel_menu_dict_init.sql"))) {
            root = root.getParent();
            assertNotNull(root, "repository SQL seed not found");
        }
        String sql = Files.readString(root.resolve("sql/postgresql/personnel_menu_dict_init.sql"));
        var matcher = Pattern.compile(Pattern.quote(key) + "', '((?:''|[^'])*+)'").matcher(sql);
        assertTrue(matcher.find(), key);
        return matcher.group(1).replace("''", "'");
    }

    @Test
    void parsesSeededSixAreasAndNinetyFourPositionsAndVacationRules() throws Exception {
        String areas = seed(AREAS_KEY);
        String positions = seed(POSITIONS_KEY);
        String vacation = seed(VACATION_KEY);
        when(configApi.getConfigValueByKey(AREAS_KEY)).thenReturn(areas);
        when(configApi.getConfigValueByKey(POSITIONS_KEY)).thenReturn(positions);
        when(configApi.getConfigValueByKey(VACATION_KEY)).thenReturn(vacation);
        var sections = List.of(
                section(50107L, "管理层"), section(50108L, "运行路"), section(50109L, "维护路"),
                section(50110L, "电站路"), section(50111L, "工程师路"));
        when(deptApi.getChildDeptList(50102L)).thenReturn(sections);
        when(deptApi.getChildDeptList(50101L)).thenReturn(sections);
        assertEquals(6, service.getAreas().size());
        assertEquals("PLANT_1", service.derivePlant("Goumeri"));
        assertEquals("PLANT_2", service.derivePlant("Koulele"));
        assertNull(service.derivePlant("Niamey"));
        assertThrows(ServiceException.class, () -> service.derivePlant("Unknown"));
        service.validateAreaLocation("Goumeri", "Goumeri-CAMP");
        assertThrows(ServiceException.class, () -> service.validateAreaLocation("Niamey", "Goumeri-CAMP"));
        assertEquals(94, service.getPositions().size());
        var snapshot = service.loadSnapshot();
        assertEquals(50111L, snapshot.resolvePositionSection(50102L, "ESP Engineer", null));
        assertEquals(50111L, snapshot.resolvePositionSection(50102L, "esp engineer", null));
        assertEquals(50111L, snapshot.resolvePositionSection(50102L, "System Engineer", null));
        assertEquals(50109L, snapshot.resolvePositionSection(50102L, "System engineer", null));
        assertThrows(ServiceException.class, () -> snapshot.resolvePositionSection(50102L, "SYSTEM ENGINEER", null));
        assertEquals(50109L, snapshot.resolvePositionSection(50102L, "Supervisor", null));
        assertEquals(50108L, snapshot.resolvePositionSection(50102L, "Supervisor", 50108L));
        assertThrows(ServiceException.class, () -> snapshot.resolvePositionSection(50102L, "Supervisor", 50110L));
        assertEquals(50110L, snapshot.resolvePositionSection(50102L, "Electrical Technician", 50110L));
        assertThrows(ServiceException.class, () -> snapshot.resolvePositionSection(50102L, "Unknown", null));
        assertEquals(50108L, snapshot.resolvePositionSection(50108L, "Supervisor", null));
        assertEquals(50103L, snapshot.resolvePositionSection(50103L, "Free text", null));
        assertEquals(50103L, snapshot.resolvePositionSection(50103L, "Free text", 50103L));
        assertThrows(ServiceException.class, () -> snapshot.resolvePositionSection(50103L, "Free text", 50104L));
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
        when(deptApi.getChildDeptList(50102L)).thenReturn(null);
        when(configApi.getConfigValueByKey(POSITIONS_KEY)).thenReturn(
                "[{\"positionName\":\"Operator\",\"deptId\":50102,\"defaultSectionDeptId\":50108,\"allowedSectionDeptIds\":[50108]}]");
        assertThrows(IllegalStateException.class, service::getPositions);
        assertEquals(50103L, new PersonnelDictTopologyService.TopologySnapshot(List.of(), List.of(), java.util.Set.of(), java.util.Map.of())
                .resolvePositionSection(50103L, "Free text", null));

        when(deptApi.getChildDeptList(50102L)).thenReturn(List.of(section(50108L, "运行路"), new DeptRespDTO().setId(50199L).setParentId(50101L).setName("其他")));
        when(configApi.getConfigValueByKey(POSITIONS_KEY)).thenReturn(
                "[]", "[null]",
                "[{\"positionName\":\"Operator\",\"deptId\":50103,\"defaultSectionDeptId\":50108,\"allowedSectionDeptIds\":[50108]}]",
                "[{\"positionName\":\" \",\"deptId\":50102,\"defaultSectionDeptId\":50108,\"allowedSectionDeptIds\":[50108]}]",
                "[{\"positionName\":\"Op\",\"deptId\":50102,\"defaultSectionDeptId\":50108,\"allowedSectionDeptIds\":[50108]},{\"positionName\":\"Op\",\"deptId\":50102,\"defaultSectionDeptId\":50108,\"allowedSectionDeptIds\":[50108]}]",
                "[{\"positionName\":\"Op\",\"deptId\":50102,\"defaultSectionDeptId\":50108,\"allowedSectionDeptIds\":null}]",
                "[{\"positionName\":\"Op\",\"deptId\":50102,\"defaultSectionDeptId\":50108,\"allowedSectionDeptIds\":[]}]",
                "[{\"positionName\":\"Op\",\"deptId\":50102,\"defaultSectionDeptId\":50199,\"allowedSectionDeptIds\":[50199]}]",
                "[{\"positionName\":\"Op\",\"deptId\":50102,\"defaultSectionDeptId\":50109,\"allowedSectionDeptIds\":[50108]}]",
                "[{\"positionName\":\"Op\",\"deptId\":50102,\"defaultSectionDeptId\":50108,\"allowedSectionDeptIds\":[50108,50108]}]");
        for (int i = 0; i < 10; i++) {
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
    void adminCanSplitSupervisorAndChangePositionCountWithoutCodeChange() {
        when(configApi.getConfigValueByKey(AREAS_KEY)).thenReturn("""
                [{"areaCode":"Goumeri","plantCode":"PLANT_1","workLocations":["Goumeri-CPF"]},
                 {"areaCode":"Sokor","plantCode":"PLANT_1","workLocations":["Sokor-FPF"]},
                 {"areaCode":"Jaouro","plantCode":"PLANT_1","workLocations":["Jaouro-FPF"]},
                 {"areaCode":"Dibeilla","plantCode":"PLANT_2","workLocations":["Dibeilla-CPF"]},
                 {"areaCode":"Koulele","plantCode":"PLANT_2","workLocations":["Koulele-CPF"]},
                 {"areaCode":"Niamey","plantCode":null,"workLocations":["Niamey Office"]}]""");
        var sections = List.of(section(50108L, "运行路"), section(50109L, "维护路"));
        when(deptApi.getChildDeptList(50102L)).thenReturn(sections);
        when(deptApi.getChildDeptList(50101L)).thenReturn(sections);
        when(configApi.getConfigValueByKey(POSITIONS_KEY)).thenReturn("""
                [{"positionName":"Supervisor","deptId":50102,"defaultSectionDeptId":50108,"allowedSectionDeptIds":[50108]},
                 {"positionName":"Maintenance Supervisor","deptId":50102,"defaultSectionDeptId":50109,"allowedSectionDeptIds":[50109]}]""");
        assertEquals(2, service.getPositions().size());
        assertEquals(50108L, service.loadSnapshot().resolvePositionSection(50102L, "Supervisor", null));
    }

    @Test
    void plantIsDerivedFromConfigNotFromHardCodedCode() {
        // An admin moves Dibeilla to PLANT_1 in infra_config 50101; the config is the single source of truth.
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
        // R2-C: five field areas must map to PLANT_1/PLANT_2 and Niamey must map to null
        String template = """
                [{"areaCode":"Goumeri","plantCode":%s,"workLocations":["Goumeri-CPF"]},
                 {"areaCode":"Sokor","plantCode":"PLANT_1","workLocations":["Sokor-FPF"]},
                 {"areaCode":"Jaouro","plantCode":"PLANT_1","workLocations":["Jaouro-FPF"]},
                 {"areaCode":"Dibeilla","plantCode":"PLANT_2","workLocations":["Dibeilla-CPF"]},
                 {"areaCode":"Koulele","plantCode":"PLANT_2","workLocations":["Koulele-CPF"]},
                 {"areaCode":"Niamey","plantCode":%s,"workLocations":["Niamey Office"]}]""";
        var badConfigs = List.of(
                template.formatted("\"PLANT_1\"", "\"PLANT_1\""), // Niamey non-null
                template.formatted("\"PLANT_1\"", "\"\""),        // Niamey blank string
                template.formatted("null", "null"),               // field area null
                template.formatted("\"PLANT_3\"", "null"),        // unknown plant
                template.formatted("\"plant_1\"", "null"),        // wrong case typo
                template.formatted("\"\"", "null"));              // empty string
        for (int i = 0; i < badConfigs.size(); i++) {
            when(configApi.getConfigValueByKey(AREAS_KEY)).thenReturn(badConfigs.get(i));
            assertThrows(IllegalStateException.class, service::getAreas, "plantCode case " + i);
        }
    }

    private DeptRespDTO section(Long id, String name) {
        return new DeptRespDTO().setId(id).setParentId(50102L).setName(name);
    }
}
