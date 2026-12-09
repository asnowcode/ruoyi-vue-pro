package cn.iocoder.yudao.module.personnel.util;

import cn.iocoder.yudao.module.personnel.enums.PersonnelDutyStatusEnum;
import cn.iocoder.yudao.module.personnel.enums.PersonnelTransferStatusEnum;
import cn.iocoder.yudao.module.personnel.enums.PersonnelTypeEnum;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PersonnelMenuDictInitTest {

    @Test
    void seedsV2MenusRolesAndCanonicalEnums() throws Exception {
        String sql = Files.readString(Path.of("..", "sql", "postgresql", "personnel_menu_dict_init.sql"));
        for (String permission : List.of("personnel:employee:query", "personnel:employee:import", "personnel:employee:export",
                "personnel:transfer:create", "personnel:transfer:accept", "personnel:transfer:force-cancel")) {
            assertTrue(sql.contains("'" + permission + "'"), permission);
        }
        for (String area : List.of("Goumeri", "Sokor", "Jaouro", "Dibeilla", "Koulele", "Niamey")) {
            assertTrue(sql.contains("personnel_area_chief_" + area.toLowerCase(java.util.Locale.ROOT)), area);
        }
        for (String status : PersonnelDutyStatusEnum.ARRAYS) {
            assertTrue(sql.contains("'" + status + "', 'personnel_duty_status'"), status);
        }
        for (String type : PersonnelTypeEnum.ARRAYS) {
            assertTrue(sql.contains("'" + type + "', 'personnel_type'"), type);
        }
        for (String status : PersonnelTransferStatusEnum.ARRAYS) {
            assertTrue(sql.contains("'" + status + "', 'personnel_transfer_status'"), status);
        }
        assertTrue(sql.indexOf("DELETE FROM system_menu") < sql.indexOf("INSERT INTO system_menu"));
        assertTrue(sql.indexOf("DELETE FROM infra_config") < sql.indexOf("INSERT INTO infra_config"));
        assertTrue(sql.contains("personnelDailyArchiveJob"));
        assertTrue(PersonnelDutyStatusEnum.ON_DUTY_DAY.isOnDuty());
        assertTrue(PersonnelDutyStatusEnum.ON_DUTY_NIGHT.isOnDuty());
        assertFalse(PersonnelDutyStatusEnum.ON_LEAVE.isOnDuty());
        assertFalse(PersonnelDutyStatusEnum.ON_HOLD.isOnDuty());
        var matcher = java.util.regex.Pattern.compile("\\((500\\d{2}),").matcher(sql);
        assertFalse(matcher.find(), "Personnel seed must never touch task-workbench 50001..50099 IDs");
        assertTrue(sql.contains("BETWEEN 50101 AND 50199"));
        assertTrue(sql.contains("BETWEEN 50101 AND 50111"));
    }
}
