package cn.iocoder.yudao.module.personnel.service.topology;

import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.EMPLOYEE_AREA_LOCATION_MISMATCH;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.EMPLOYEE_POSITION_SECTION_MISMATCH;

public interface PersonnelDictTopologyService {

    List<AreaTopology> getAreas();

    List<PositionTopology> getPositions();

    default List<CertificateTopology> getCertificates() {
        return List.of();
    }

    default void refreshPositionSectionCache() { }

    default void refreshCertificateTypeCache() { }

    VacationRules getVacationRules();

    /**
     * Loads the immutable topology (areas, positions, certificates, production sections) once, so a request that
     * validates many rows does not re-read Redis/DB and the dept tree per row.
     */
    TopologySnapshot loadSnapshot();

    String derivePlant(String area);

    void validateAreaLocation(String area, String workLocation);

    record AreaTopology(String areaCode, String plantCode, List<String> workLocations) { }

    record PositionTopology(Long deptId, String positionName, Long defaultSectionDeptId,
                            List<Long> allowedSectionDeptIds, String sectionCode, String sectionName) {
        public PositionTopology(Long deptId, String positionName, Long defaultSectionDeptId,
                                List<Long> allowedSectionDeptIds) {
            this(deptId, positionName, defaultSectionDeptId, allowedSectionDeptIds, null, null);
        }
    }

    record CertificateTopology(String code, String name, String englishName, Integer sort) { }

    record VacationRules(int chineseMonths, int nonChineseDays, int warningLeadDays) { }

    record TopologySnapshot(List<AreaTopology> areas, List<PositionTopology> positions,
                            Set<Long> sectionIds, Map<Long, DeptRespDTO> departments,
                            List<CertificateTopology> certificates) {

        private static final Pattern MULTI_SPACE = Pattern.compile("[\\s\\p{Z}]+");
        private static final Pattern CERT_SPLIT = Pattern.compile("[,，;；、]+");

        public TopologySnapshot(List<AreaTopology> areas, List<PositionTopology> positions,
                                Set<Long> sectionIds, Map<Long, DeptRespDTO> departments) {
            this(areas, positions, sectionIds, departments, List.of());
        }

        public TopologySnapshot {
            departments = departments == null ? Map.of() : Map.copyOf(departments);
            certificates = certificates == null ? List.of() : List.copyOf(certificates);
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

        public String normalizeCertificates(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String trimmed = raw.trim();
            if ("-".equals(trimmed) || "无".equals(trimmed) || "NONE".equalsIgnoreCase(trimmed)) {
                return null;
            }
            String[] tokens = CERT_SPLIT.split(trimmed);
            if (certificates.isEmpty()) {
                List<String> cleaned = new ArrayList<>();
                for (String token : tokens) {
                    String item = token.trim();
                    if (item.isEmpty() || "-".equals(item) || "无".equals(item) || "NONE".equalsIgnoreCase(item)) {
                        continue;
                    }
                    if (!cleaned.contains(item)) {
                        cleaned.add(item);
                    }
                }
                return cleaned.isEmpty() ? null : String.join(", ", cleaned);
            }
            Map<String, CertificateTopology> byKey = new LinkedHashMap<>();
            for (CertificateTopology cert : certificates) {
                byKey.put(normalizeCertKey(cert.name()), cert);
                byKey.put(normalizeCertKey(cert.code()), cert);
                if (cert.englishName() != null && !cert.englishName().isBlank()) {
                    byKey.put(normalizeCertKey(cert.englishName()), cert);
                }
            }
            Map<String, CertificateTopology> matched = new LinkedHashMap<>();
            for (String token : tokens) {
                String item = token.trim();
                if (item.isEmpty() || "-".equals(item)) {
                    continue;
                }
                CertificateTopology cert = byKey.get(normalizeCertKey(item));
                if (cert == null) {
                    throw invalidParamException("持证情况包含无效选项: " + item);
                }
                if ("NONE".equalsIgnoreCase(cert.code()) || "无".equals(cert.name())) {
                    continue;
                }
                matched.putIfAbsent(cert.code(), cert);
            }
            if (matched.isEmpty()) {
                return null;
            }
            return matched.values().stream()
                    .sorted(Comparator.comparing(CertificateTopology::sort, Comparator.nullsLast(Integer::compareTo)))
                    .map(CertificateTopology::name)
                    .reduce((a, b) -> a + ", " + b)
                    .orElse(null);
        }

        private static String normalizeCertKey(String value) {
            return MULTI_SPACE.matcher(value.replace("₂", "2").replace('（', '(').replace('）', ')').trim())
                    .replaceAll("")
                    .toLowerCase(Locale.ROOT);
        }

        public Long resolvePositionSection(Long deptId, String position, Long inputSectionDeptId) {
            boolean production = PersonnelScopeResolver.PRODUCTION_DEPT_ID.equals(deptId) || sectionIds.contains(deptId);
            if (!production) {
                if (inputSectionDeptId != null && !inputSectionDeptId.equals(deptId)) {
                    throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
                }
                return deptId;
            }
            if (position == null || position.isBlank()) {
                throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
            }
            PositionTopology mapping = positions.stream().filter(item -> item.positionName().equals(position)).findFirst().orElse(null);
            if (mapping == null) {
                String normalized = normalizePositionKey(position);
                List<PositionTopology> matches = positions.stream()
                        .filter(item -> normalizePositionKey(item.positionName()).equals(normalized)).toList();
                if (matches.isEmpty()) {
                    throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
                }
                long distinctSections = matches.stream().map(PositionTopology::defaultSectionDeptId).distinct().count();
                if (distinctSections != 1) {
                    throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
                }
                mapping = matches.getFirst();
            }
            Long selected;
            if (inputSectionDeptId != null) {
                selected = inputSectionDeptId;
            } else if (mapping.allowedSectionDeptIds().size() == 1) {
                // 1:1 岗位自动映射：即使未传 Section 列或存量员工更换了岗位，也自动映射到新岗位所属路
                selected = mapping.defaultSectionDeptId();
            } else {
                selected = sectionIds.contains(deptId) ? deptId : mapping.defaultSectionDeptId();
            }
            if (!mapping.allowedSectionDeptIds().contains(selected)) {
                throw exception(EMPLOYEE_POSITION_SECTION_MISMATCH);
            }
            return selected;
        }

        public boolean isProductionSection(Long deptId) {
            return deptId != null && sectionIds.contains(deptId);
        }

        private static String normalizePositionKey(String value) {
            return MULTI_SPACE.matcher(value.trim()).replaceAll(" ").toLowerCase(Locale.ROOT);
        }
    }
}
