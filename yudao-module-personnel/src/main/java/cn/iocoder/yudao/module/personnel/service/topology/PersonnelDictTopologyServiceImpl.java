package cn.iocoder.yudao.module.personnel.service.topology;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;

@Service
public class PersonnelDictTopologyServiceImpl implements PersonnelDictTopologyService {

    public static final String AREAS_KEY = "personnel.topology.area-locations-json";
    public static final String VACATION_KEY = "personnel.vacation.rules-json";
    public static final String POSITIONS_KEY = "personnel.topology.position-sections-json";
    private static final Map<String, String> PLANTS = Map.of("Goumeri", "PLANT_1", "Sokor", "PLANT_1",
            "Jaouro", "PLANT_1", "Dibeilla", "PLANT_2", "Koulele", "PLANT_2");

    @Resource
    private ConfigApi configApi;
    @Resource
    private DeptApi deptApi;

    @Override
    public List<AreaTopology> getAreas() {
        List<AreaTopology> areas = parseList(AREAS_KEY, AreaTopology.class);
        Set<String> names = new HashSet<>();
        for (AreaTopology area : areas) {
            require(area != null && area.areaCode() != null && PersonnelScopeResolver.AREAS.contains(area.areaCode())
                    && names.add(area.areaCode()) && Objects.equals(PLANTS.get(area.areaCode()), area.plantCode())
                    && area.workLocations() != null && !area.workLocations().isEmpty()
                    && area.workLocations().stream().allMatch(StrUtil::isNotBlank)
                    && new HashSet<>(area.workLocations()).size() == area.workLocations().size(), AREAS_KEY);
        }
        require(names.size() == 6, AREAS_KEY);
        return areas;
    }

    @Override
    public List<PositionTopology> getPositions() {
        List<PositionTopology> positions = parseList(POSITIONS_KEY, PositionTopology.class);
        List<DeptRespDTO> children = deptApi.getChildDeptList(PersonnelScopeResolver.PRODUCTION_DEPT_ID);
        Set<Long> sections = children == null ? Set.of() : children.stream()
                .filter(dept -> PersonnelScopeResolver.PRODUCTION_DEPT_ID.equals(dept.getParentId()))
                .map(DeptRespDTO::getId).collect(Collectors.toSet());
        Set<String> names = new HashSet<>();
        for (PositionTopology position : positions) {
            require(position != null && PersonnelScopeResolver.PRODUCTION_DEPT_ID.equals(position.deptId())
                    && StrUtil.isNotBlank(position.positionName()) && names.add(position.positionName())
                    && position.allowedSectionDeptIds() != null && !position.allowedSectionDeptIds().isEmpty()
                    && sections.containsAll(position.allowedSectionDeptIds())
                    && position.allowedSectionDeptIds().contains(position.defaultSectionDeptId())
                    && new HashSet<>(position.allowedSectionDeptIds()).size() == position.allowedSectionDeptIds().size(), POSITIONS_KEY);
            if ("Supervisor".equals(position.positionName())) {
                Set<Long> allowed = children.stream().filter(dept -> sections.contains(dept.getId()))
                        .filter(dept -> "运行路".equals(dept.getName()) || "维护路".equals(dept.getName()))
                        .map(DeptRespDTO::getId).collect(Collectors.toSet());
                require(allowed.size() == 2 && allowed.equals(new HashSet<>(position.allowedSectionDeptIds()))
                        && children.stream().anyMatch(dept -> position.defaultSectionDeptId().equals(dept.getId())
                        && "维护路".equals(dept.getName())), POSITIONS_KEY);
            } else {
                require(position.allowedSectionDeptIds().size() == 1, POSITIONS_KEY);
            }
        }
        require(positions.size() == 94 && names.contains("Supervisor"), POSITIONS_KEY);
        return positions;
    }

    @Override
    public VacationRules getVacationRules() {
        String json = configApi.getConfigValueByKey(VACATION_KEY);
        if (StrUtil.isBlank(json)) {
            return new VacationRules(2, 35, 7);
        }
        try {
            var values = JsonUtils.parseMap(json);
            require(values != null && Set.of("chineseMonths", "nonChineseDays", "warningLeadDays").stream()
                    .allMatch(key -> values.get(key) != null), VACATION_KEY);
            VacationRules rules = JsonUtils.parseObject(json, VacationRules.class);
            require(rules != null && rules.chineseMonths() > 0 && rules.nonChineseDays() > 0
                    && rules.warningLeadDays() >= 0, VACATION_KEY);
            return rules;
        } catch (RuntimeException ex) {
            throw invalidConfig(VACATION_KEY);
        }
    }

    @Override
    public String derivePlant(String area) {
        return getAreas().stream().filter(item -> item.areaCode().equals(area)).findFirst()
                .orElseThrow(() -> exception(EMPLOYEE_AREA_LOCATION_MISMATCH)).plantCode();
    }

    @Override
    public void validateAreaLocation(String area, String workLocation) {
        if (getAreas().stream().noneMatch(item -> item.areaCode().equals(area) && item.workLocations().contains(workLocation))) {
            throw exception(EMPLOYEE_AREA_LOCATION_MISMATCH);
        }
    }

    @Override
    public Long resolvePositionSection(Long deptId, String position, Long inputSectionDeptId) {
        List<DeptRespDTO> children = deptApi.getChildDeptList(PersonnelScopeResolver.PRODUCTION_DEPT_ID);
        Set<Long> sections = children == null ? Set.of() : children.stream()
                .filter(dept -> PersonnelScopeResolver.PRODUCTION_DEPT_ID.equals(dept.getParentId()))
                .map(DeptRespDTO::getId).collect(Collectors.toSet());
        boolean production = PersonnelScopeResolver.PRODUCTION_DEPT_ID.equals(deptId) || sections.contains(deptId);
        if (!production) {
            if (inputSectionDeptId != null && !inputSectionDeptId.equals(deptId)) {
                throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
            }
            return deptId;
        }
        List<PositionTopology> positions = getPositions();
        PositionTopology mapping = positions.stream().filter(item -> item.positionName().equals(position)).findFirst().orElse(null);
        if (mapping == null) {
            List<PositionTopology> matches = positions.stream()
                    .filter(item -> item.positionName().equalsIgnoreCase(position)).toList();
            if (matches.size() != 1) {
                throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
            }
            mapping = matches.getFirst();
        }
        Long selected = inputSectionDeptId != null ? inputSectionDeptId
                : sections.contains(deptId) ? deptId : mapping.defaultSectionDeptId();
        if (!mapping.allowedSectionDeptIds().contains(selected)) {
            throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
        }
        return selected;
    }

    private <T> List<T> parseList(String key, Class<T> type) {
        try {
            List<T> result = JsonUtils.parseArray(configApi.getConfigValueByKey(key), type);
            require(result != null && !result.isEmpty(), key);
            return result;
        } catch (RuntimeException ex) {
            throw invalidConfig(key);
        }
    }

    private static void require(boolean condition, String key) {
        if (!condition) {
            throw invalidConfig(key);
        }
    }

    private static IllegalStateException invalidConfig(String key) {
        return new IllegalStateException("Invalid personnel configuration: " + key);
    }
}
