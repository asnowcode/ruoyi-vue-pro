package cn.iocoder.yudao.module.personnel.service.topology;

import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.EMPLOYEE_AREA_LOCATION_MISMATCH;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.EMPLOYEE_POSITION_SECTION_MISMATCH;

public interface PersonnelDictTopologyService {

    List<AreaTopology> getAreas();

    List<PositionTopology> getPositions();

    VacationRules getVacationRules();

    /**
     * Loads the immutable topology (areas, positions, production sections) once, so a request that
     * validates many rows does not re-read infra_config and the dept tree per row.
     */
    TopologySnapshot loadSnapshot();

    String derivePlant(String area);

    void validateAreaLocation(String area, String workLocation);

    record AreaTopology(String areaCode, String plantCode, List<String> workLocations) { }

    record PositionTopology(Long deptId, String positionName, Long defaultSectionDeptId,
                            List<Long> allowedSectionDeptIds) { }

    record VacationRules(int chineseMonths, int nonChineseDays, int warningLeadDays) { }

    record TopologySnapshot(List<AreaTopology> areas, List<PositionTopology> positions,
                            Set<Long> sectionIds, Map<Long, DeptRespDTO> departments) {

        public TopologySnapshot {
            departments = departments == null ? Map.of() : Map.copyOf(departments);
        }

        public DeptRespDTO department(Long deptId) {
            return deptId == null ? null : departments.get(deptId);
        }

        public String derivePlant(String area) {
            return areas.stream().filter(item -> item.areaCode().equals(area)).findFirst()
                    .orElseThrow(() -> exception(EMPLOYEE_AREA_LOCATION_MISMATCH)).plantCode();
        }

        public void validateAreaLocation(String area, String workLocation) {
            if (areas.stream().noneMatch(item -> item.areaCode().equals(area) && item.workLocations().contains(workLocation))) {
                throw exception(EMPLOYEE_AREA_LOCATION_MISMATCH);
            }
        }

        public Long resolvePositionSection(Long deptId, String position, Long inputSectionDeptId) {
            boolean production = PersonnelScopeResolver.PRODUCTION_DEPT_ID.equals(deptId) || sectionIds.contains(deptId);
            if (!production) {
                if (inputSectionDeptId != null && !inputSectionDeptId.equals(deptId)) {
                    throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
                }
                return deptId;
            }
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
                    : sectionIds.contains(deptId) ? deptId : mapping.defaultSectionDeptId();
            if (!mapping.allowedSectionDeptIds().contains(selected)) {
                throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
            }
            return selected;
        }

        public boolean isProductionSection(Long deptId) {
            return deptId != null && sectionIds.contains(deptId);
        }
    }
}
