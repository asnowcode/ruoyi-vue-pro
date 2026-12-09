package cn.iocoder.yudao.module.personnel.service.topology;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelCertificateTypeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelPositionSectionDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.topology.PersonnelCertificateTypeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.topology.PersonnelPositionSectionMapper;
import cn.iocoder.yudao.module.personnel.dal.redis.PersonnelCertificateTypeRedisDAO;
import cn.iocoder.yudao.module.personnel.dal.redis.PersonnelPositionSectionRedisDAO;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;

@Service
@Slf4j
public class PersonnelDictTopologyServiceImpl implements PersonnelDictTopologyService {

    public static final String AREAS_KEY = "personnel.topology.area-locations-json";
    public static final String VACATION_KEY = "personnel.vacation.rules-json";
    public static final String POSITIONS_SOURCE = "personnel_position_section";
    public static final String CERTIFICATES_SOURCE = "personnel_certificate_type";

    @Resource
    private ConfigApi configApi;
    @Resource
    private DeptApi deptApi;
    @Resource
    private PersonnelPositionSectionMapper positionSectionMapper;
    @Autowired(required = false)
    private PersonnelPositionSectionRedisDAO positionSectionRedisDAO;
    @Autowired(required = false)
    private PersonnelCertificateTypeMapper certificateTypeMapper;
    @Autowired(required = false)
    private PersonnelCertificateTypeRedisDAO certificateTypeRedisDAO;

    @EventListener(ApplicationReadyEvent.class)
    public void warmUpTopologyCaches() {
        try {
            TenantUtils.execute(1L, () -> {
                refreshPositionSectionCache();
                refreshCertificateTypeCache();
            });
        } catch (RuntimeException ex) {
            log.warn("Skipped Redis warm-up for personnel topology caches: {}", ex.getMessage());
        }
    }

    @Override
    public List<AreaTopology> getAreas() {
        // infra_config 50101 is the single source of the area->plant mapping (design G2):
        // Niamey must map to null (design line 437) and the five field areas must map to PLANT_1/PLANT_2 (DB CHECK).
        // shortcut: stored personnel_employee.plant and pending transfer target_plant do not follow a later 50101 edit, add a backfill or derive dynamically if live plant reassignment is required
        List<AreaTopology> areas = parseList(AREAS_KEY, AreaTopology.class);
        Set<String> names = new HashSet<>();
        for (AreaTopology area : areas) {
            require(area != null && area.areaCode() != null && PersonnelScopeResolver.AREAS.contains(area.areaCode())
                    && names.add(area.areaCode())
                    && ("Niamey".equals(area.areaCode()) ? area.plantCode() == null
                            : "PLANT_1".equals(area.plantCode()) || "PLANT_2".equals(area.plantCode()))
                    && area.workLocations() != null && !area.workLocations().isEmpty()
                    && area.workLocations().stream().allMatch(StrUtil::isNotBlank)
                    && new HashSet<>(area.workLocations()).size() == area.workLocations().size(), AREAS_KEY);
        }
        require(names.size() == 6, AREAS_KEY);
        return areas;
    }

    @Override
    public List<PositionTopology> getPositions() {
        return getPositions(loadSectionIds());
    }

    @Override
    public void refreshPositionSectionCache() {
        if (positionSectionRedisDAO == null || positionSectionMapper == null) {
            return;
        }
        List<PersonnelPositionSectionDO> rows = positionSectionMapper.selectEnabledList();
        if (CollUtil.isEmpty(rows)) {
            positionSectionRedisDAO.delete();
        } else {
            positionSectionRedisDAO.putAll(rows);
            log.info("Synced {} personnel position-section mappings into Redis Hash", rows.size());
        }
    }

    private List<PositionTopology> getPositions(Set<Long> sections) {
        List<PersonnelPositionSectionDO> rows = loadPositionSectionRows();
        require(CollUtil.isNotEmpty(rows), POSITIONS_SOURCE);
        Set<String> names = new HashSet<>();
        List<PositionTopology> positions = new ArrayList<>(rows.size());
        for (PersonnelPositionSectionDO row : rows) {
            require(row != null
                    && PersonnelScopeResolver.PRODUCTION_DEPT_ID.equals(row.getDeptId())
                    && StrUtil.isNotBlank(row.getPositionName())
                    && names.add(row.getPositionName())
                    && row.getSectionDeptId() != null
                    && sections.contains(row.getSectionDeptId()), POSITIONS_SOURCE);
            positions.add(new PositionTopology(
                    row.getDeptId(),
                    row.getPositionName(),
                    row.getSectionDeptId(),
                    List.of(row.getSectionDeptId()),
                    row.getSectionCode(),
                    row.getSectionName()));
        }
        require(!positions.isEmpty(), POSITIONS_SOURCE);
        return positions;
    }

    private List<PersonnelPositionSectionDO> loadPositionSectionRows() {
        if (positionSectionRedisDAO != null) {
            List<PersonnelPositionSectionDO> cached = positionSectionRedisDAO.getAll();
            if (CollUtil.isNotEmpty(cached)) {
                return cached;
            }
        }
        List<PersonnelPositionSectionDO> fromDb = positionSectionMapper.selectEnabledList();
        if (positionSectionRedisDAO != null && CollUtil.isNotEmpty(fromDb)) {
            positionSectionRedisDAO.putAll(fromDb);
        }
        return fromDb;
    }

    @Override
    public List<CertificateTopology> getCertificates() {
        if (certificateTypeMapper == null && certificateTypeRedisDAO == null) {
            return List.of();
        }
        List<PersonnelCertificateTypeDO> rows = loadCertificateTypeRows();
        require(CollUtil.isNotEmpty(rows), CERTIFICATES_SOURCE);
        Set<String> codes = new HashSet<>();
        Set<String> names = new HashSet<>();
        List<CertificateTopology> result = new ArrayList<>(rows.size());
        for (PersonnelCertificateTypeDO row : rows) {
            require(row != null && StrUtil.isNotBlank(row.getCode()) && codes.add(row.getCode())
                    && StrUtil.isNotBlank(row.getName()) && names.add(row.getName()), CERTIFICATES_SOURCE);
            result.add(new CertificateTopology(row.getCode(), row.getName(), row.getEnglishName(), row.getSort()));
        }
        return result;
    }

    @Override
    public void refreshCertificateTypeCache() {
        if (certificateTypeRedisDAO == null || certificateTypeMapper == null) {
            return;
        }
        List<PersonnelCertificateTypeDO> rows = certificateTypeMapper.selectEnabledList();
        if (CollUtil.isEmpty(rows)) {
            certificateTypeRedisDAO.delete();
        } else {
            certificateTypeRedisDAO.putAll(rows);
            log.info("Synced {} personnel certificate types into Redis Hash", rows.size());
        }
    }

    private List<PersonnelCertificateTypeDO> loadCertificateTypeRows() {
        if (certificateTypeRedisDAO != null) {
            List<PersonnelCertificateTypeDO> cached = certificateTypeRedisDAO.getAll();
            if (CollUtil.isNotEmpty(cached)) {
                return cached;
            }
        }
        if (certificateTypeMapper == null) {
            return List.of();
        }
        List<PersonnelCertificateTypeDO> fromDb = certificateTypeMapper.selectEnabledList();
        if (certificateTypeRedisDAO != null && CollUtil.isNotEmpty(fromDb)) {
            certificateTypeRedisDAO.putAll(fromDb);
        }
        return fromDb;
    }

    @Override
    public TopologySnapshot loadSnapshot() {
        List<DeptRespDTO> children = deptApi.getChildDeptList(PersonnelScopeResolver.ORG_ROOT_DEPT_ID);
        Map<Long, DeptRespDTO> departments = children == null ? Map.of() : children.stream()
                .filter(dept -> dept != null && dept.getId() != null)
                .collect(Collectors.toMap(DeptRespDTO::getId, dept -> dept, (first, second) -> first));
        Set<Long> sections = departments.values().stream()
                .filter(dept -> PersonnelScopeResolver.PRODUCTION_DEPT_ID.equals(dept.getParentId()))
                .map(DeptRespDTO::getId).collect(Collectors.toSet());
        return new TopologySnapshot(getAreas(), getPositions(sections), sections, departments, getCertificates());
    }

    private Set<Long> loadSectionIds() {
        List<DeptRespDTO> children = deptApi.getChildDeptList(PersonnelScopeResolver.PRODUCTION_DEPT_ID);
        return children == null ? Set.of() : children.stream()
                .filter(dept -> PersonnelScopeResolver.PRODUCTION_DEPT_ID.equals(dept.getParentId()))
                .map(DeptRespDTO::getId).collect(Collectors.toSet());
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
