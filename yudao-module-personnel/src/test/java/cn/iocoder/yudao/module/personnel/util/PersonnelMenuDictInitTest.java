package cn.iocoder.yudao.module.personnel.util;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PersonnelMenuDictInitTest {

    @Test
    void seedsRealAreasAndOrderedMenusWithExportPermissions() throws Exception {
        String sql = Files.readString(Path.of("..", "sql", "postgresql", "personnel_menu_dict_init.sql"));
        for (String area : List.of("Goumeri", "Sokor", "Faringa", "Koulele", "Dibeilla")) {
            assertTrue(sql.contains("'" + area + "', '" + area + "', 'personnel_area'"), area);
            String plant = List.of("Koulele", "Dibeilla").contains(area) ? "PLANT_2" : "PLANT_1";
            assertTrue(sql.contains("\"" + area + "\":\"" + plant + "\""), area);
        }
        for (String row : List.of(
                "(50105, '人员列表', '', 2, 1, 50101, 'departments', 'lucide:layout-list', 'personnel/department/index', 'PersonnelDepartment')",
                "(50110, '人员花名册', '', 2, 2, 50101",
                "(50130, '中方人员档案', '', 2, 3, 50101",
                "(50140, '签证许可台账', '', 2, 4, 50101",
                "(50124, '导出脱敏花名册', 'personnel:employee:export', 3, 14, 50110",
                "(50125, '导出全量明文花名册', 'personnel:employee:export-sensitive', 3, 15, 50110",
                "(50126, '导出部门汇总表', 'personnel:employee:export-dept-summary', 3, 16, 50110")) {
            assertTrue(sql.contains(row), row);
        }
        assertTrue(sql.indexOf("DELETE FROM system_menu WHERE id BETWEEN 50101 AND 50199;")
                < sql.indexOf("INSERT INTO system_menu"));
        assertTrue(sql.indexOf("DELETE FROM system_dict_data WHERE id BETWEEN 50101 AND 50199;")
                < sql.indexOf("INSERT INTO system_dict_data"));
        assertTrue(sql.indexOf("DELETE FROM infra_config WHERE id = 50101;")
                < sql.indexOf("INSERT INTO infra_config"));
    }
}
