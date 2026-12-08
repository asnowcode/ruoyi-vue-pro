package cn.iocoder.yudao.module.personnel.service.security;

import cn.iocoder.yudao.module.personnel.enums.PersonnelTypeEnum;

import java.util.List;
import java.util.Set;

public record PersonnelScope(List<Scope> readScope, List<Scope> writeScope,
                             boolean canExport, boolean supervisorDeny, boolean admin) {

    public PersonnelScope {
        readScope = List.copyOf(readScope);
        writeScope = List.copyOf(writeScope);
    }

    public static final PersonnelScope NONE = new PersonnelScope(List.of(), List.of(), false, false, false);

    public boolean canRead(Long deptId, String plant, String area, String personnelType) {
        return readScope.stream().anyMatch(scope -> scope.matches(deptId, plant, area, personnelType));
    }

    public boolean canWrite(Long deptId, String plant, String area, String personnelType) {
        return !supervisorDeny && canRead(deptId, plant, area, personnelType)
                && writeScope.stream().anyMatch(scope -> scope.matches(deptId, plant, area, personnelType));
    }

    public record Scope(Set<Long> deptIds, Set<String> plants, Set<String> areas, boolean excludePureContractor) {
        public Scope {
            deptIds = Set.copyOf(deptIds);
            plants = Set.copyOf(plants);
            areas = Set.copyOf(areas);
        }

        public boolean matches(Long deptId, String plant, String area, String personnelType) {
            return (deptIds.isEmpty() || deptId != null && deptIds.contains(deptId))
                    && (plants.isEmpty() || plant != null && plants.contains(plant))
                    && (areas.isEmpty() || area != null && areas.contains(area))
                    && (!excludePureContractor || PersonnelTypeEnum.OWN_DIRECT.getType().equals(personnelType)
                    || PersonnelTypeEnum.DEPT_MANAGED_CONTRACTOR.getType().equals(personnelType));
        }
    }
}
