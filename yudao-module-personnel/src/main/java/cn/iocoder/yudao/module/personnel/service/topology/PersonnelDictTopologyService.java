package cn.iocoder.yudao.module.personnel.service.topology;

import java.util.List;

public interface PersonnelDictTopologyService {

    List<AreaTopology> getAreas();

    List<PositionTopology> getPositions();

    VacationRules getVacationRules();

    String derivePlant(String area);

    void validateAreaLocation(String area, String workLocation);

    Long resolvePositionSection(Long deptId, String position, Long inputSectionDeptId);

    record AreaTopology(String areaCode, String plantCode, List<String> workLocations) { }

    record PositionTopology(Long deptId, String positionName, Long defaultSectionDeptId,
                            List<Long> allowedSectionDeptIds) { }

    record VacationRules(int chineseMonths, int nonChineseDays, int warningLeadDays) { }
}
