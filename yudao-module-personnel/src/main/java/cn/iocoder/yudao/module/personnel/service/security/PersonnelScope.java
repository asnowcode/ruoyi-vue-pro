package cn.iocoder.yudao.module.personnel.service.security;

import cn.iocoder.yudao.module.personnel.enums.PersonnelTypeEnum;

import java.util.List;
import java.util.Set;

public record PersonnelScope(List<Scope> readScope, List<Scope> writeScope, List<Scope> deleteScope,
                             boolean canExport, boolean supervisorDeny, boolean admin,
                             boolean canDemobilize, boolean canDelete) {

    public PersonnelScope {
        readScope = List.copyOf(readScope);
        writeScope = List.copyOf(writeScope);
        deleteScope = List.copyOf(deleteScope);
    }

    public PersonnelScope(List<Scope> readScope, List<Scope> writeScope,
                          boolean canExport, boolean supervisorDeny, boolean admin,
                          boolean canDemobilize, boolean canDelete) {
        this(readScope, writeScope, canDelete ? writeScope : List.of(),
                canExport, supervisorDeny, admin, canDemobilize, canDelete);
    }

    public PersonnelScope(List<Scope> readScope, List<Scope> writeScope,
                          boolean canExport, boolean supervisorDeny, boolean admin) {
        this(readScope, writeScope,
                !supervisorDeny && (admin || !writeScope.isEmpty()) ? writeScope : List.of(),
                canExport, supervisorDeny, admin,
                admin && !supervisorDeny,
                !supervisorDeny && (admin || !writeScope.isEmpty()));
    }

    public static final PersonnelScope NONE = new PersonnelScope(List.of(), List.of(), List.of(), false, false, false, false, false);

    public boolean canRead(Long deptId, String plant, String area, String personnelType) {
        return readScope.stream().anyMatch(scope -> scope.matches(deptId, plant, area, personnelType));
    }

    public boolean canWrite(Long deptId, String plant, String area, String personnelType) {
        return !supervisorDeny && canRead(deptId, plant, area, personnelType)
                && writeScope.stream().anyMatch(scope -> scope.matches(deptId, plant, area, personnelType));
    }

    public boolean canDelete(Long deptId, String plant, String area, String personnelType) {
        return !supervisorDeny && canDelete && canRead(deptId, plant, area, personnelType)
                && deleteScope.stream().anyMatch(scope -> scope.matches(deptId, plant, area, personnelType));
    }

    public record Scope(Set<Long> deptIds, Set<String> plants, Set<String> areas, boolean excludePureContractor,
                        boolean timelineObserver) {
        public Scope {
            deptIds = Set.copyOf(deptIds);
            plants = Set.copyOf(plants);
            areas = Set.copyOf(areas);
        }

        // 兼容旧调用点：默认非动迁时间线观察者（仅只读角色在解析器中显式置 true）
        public Scope(Set<Long> deptIds, Set<String> plants, Set<String> areas, boolean excludePureContractor) {
            this(deptIds, plants, areas, excludePureContractor, false);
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
