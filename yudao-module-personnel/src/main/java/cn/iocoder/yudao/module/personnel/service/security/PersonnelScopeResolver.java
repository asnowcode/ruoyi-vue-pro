package cn.iocoder.yudao.module.personnel.service.security;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Component
public class PersonnelScopeResolver {

    private static final String CONTEXT_KEY = PersonnelScopeResolver.class.getName();
    public static final Long ORG_ROOT_DEPT_ID = 100L;
    public static final Long PRODUCTION_DEPT_ID = 101L;
    public static final Long CONTRACTOR_DEPT_ID = 123L;
    public static final List<String> AREAS = List.of("Goumeri", "Sokor", "Jaouro", "Dibeilla", "Koulele", "Niamey");

    @Resource
    private PermissionCommonApi permissionApi;
    @Resource
    private DeptApi deptApi;

    public PersonnelScope resolve() {
        LoginUser user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || user.getId() == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())) {
            return PersonnelScope.NONE;
        }
        PersonnelScope cached = user.getContext(CONTEXT_KEY, PersonnelScope.class);
        if (cached != null) {
            return cached;
        }
        PersonnelScope scope = resolve(user);
        user.setContext(CONTEXT_KEY, scope);
        return scope;
    }

    private PersonnelScope resolve(LoginUser user) {
        Long userId = user.getId();
        boolean superAdmin = permissionApi.hasAnyRoles(userId, "super_admin");
        boolean supervisor = !superAdmin && permissionApi.hasAnyRoles(userId, "personnel_field_supervisor");
        boolean admin = superAdmin || permissionApi.hasAnyRoles(userId, "personnel_admin");
        boolean hr = permissionApi.hasAnyRoles(userId, "personnel_hr");
        List<PersonnelScope.Scope> read = new ArrayList<>();
        List<PersonnelScope.Scope> write = new ArrayList<>();
        List<PersonnelScope.Scope> delete = new ArrayList<>();
        boolean canExport = false;
        boolean maintainer = false;
        if (admin) {
            PersonnelScope.Scope all = new PersonnelScope.Scope(Set.of(), Set.of(), Set.of(), false);
            read.add(all);
            write.add(all);
            delete.add(all);
            canExport = true;
        } else if (hr) {
            // HR 全司花名册读写/离岗，但不可删除；动迁页作为全司时间线只读观察者
            read.add(new PersonnelScope.Scope(Set.of(), Set.of(), Set.of(), false, true));
            write.add(new PersonnelScope.Scope(Set.of(), Set.of(), Set.of(), false));
            canExport = true;
        }
        Long userDeptId = parseDeptId(user);
        boolean validMaintainerDept = userDeptId != null && !ORG_ROOT_DEPT_ID.equals(userDeptId);
        boolean plant1 = permissionApi.hasAnyRoles(userId, "personnel_plant1_maintainer");
        boolean plant2 = permissionApi.hasAnyRoles(userId, "personnel_plant2_maintainer");
        boolean niameyMaintainer = permissionApi.hasAnyRoles(userId, "personnel_niamey_maintainer");
        Set<Long> userDeptTree = null;
        if ((plant1 || plant2 || niameyMaintainer) && validMaintainerDept) {
            userDeptTree = deptTree(userDeptId);
            boolean excludePureContractor = !isContractorDept(userDeptId);
            if (plant1) {
                PersonnelScope.Scope plantWrite = new PersonnelScope.Scope(
                        userDeptTree, Set.of("PLANT_1"), Set.of(), excludePureContractor);
                read.add(new PersonnelScope.Scope(userDeptTree, Set.of(), Set.of(), excludePureContractor));
                write.add(plantWrite);
                delete.add(plantWrite);
                canExport = true;
                maintainer = true;
            }
            if (plant2) {
                PersonnelScope.Scope plantWrite = new PersonnelScope.Scope(
                        userDeptTree, Set.of("PLANT_2"), Set.of(), excludePureContractor);
                read.add(new PersonnelScope.Scope(userDeptTree, Set.of(), Set.of(), excludePureContractor));
                write.add(plantWrite);
                delete.add(plantWrite);
                canExport = true;
                maintainer = true;
            }
            if (niameyMaintainer) {
                PersonnelScope.Scope niamey = new PersonnelScope.Scope(
                        userDeptTree, Set.of(), Set.of("Niamey"), excludePureContractor);
                read.add(niamey);
                write.add(niamey);
                delete.add(niamey);
                canExport = true;
                maintainer = true;
            }
        }
        for (String area : AREAS) {
            if (permissionApi.hasAnyRoles(userId, "personnel_area_chief_" + area.toLowerCase(java.util.Locale.ROOT))) {
                // 片长是只读时间线观察者：可读命中本片区的已生效动迁
                read.add(new PersonnelScope.Scope(Set.of(), Set.of(), Set.of(area), false, true));
            }
        }
        boolean leader = permissionApi.hasAnyRoles(userId, "personnel_dept_leader");
        if (leader || supervisor) {
            if (userDeptId != null) {
                // 部门领导与现场监督均可见本部门（及下级路）内含纯承包商在内的全部人员
                Set<Long> leaderDepts = userDeptTree != null ? userDeptTree : deptTree(userDeptId);
                read.add(new PersonnelScope.Scope(leaderDepts, Set.of(), Set.of(), false, true));
            }
            if (supervisor) {
                var assigned = permissionApi.getDeptDataPermission(userId);
                if (assigned != null && assigned.getDeptIds() != null) {
                    for (Long assignedDept : assigned.getDeptIds()) {
                        read.add(new PersonnelScope.Scope(deptTree(assignedDept), Set.of(), Set.of(), false, true));
                    }
                }
            }
            canExport |= leader;
        }
        return new PersonnelScope(read, supervisor ? List.of() : write, supervisor ? List.of() : delete,
                canExport && !supervisor, supervisor, admin,
                (admin || hr) && !supervisor, (admin || maintainer) && !supervisor);
    }

    private Long parseDeptId(LoginUser user) {
        String deptId = user.getInfo() == null ? null : user.getInfo().get(LoginUser.INFO_KEY_DEPT_ID);
        if (deptId == null || !deptId.matches("[0-9]{1,18}")) {
            return null;
        }
        Long parsed = Long.valueOf(deptId);
        return parsed > 0 ? parsed : null;
    }

    private boolean isContractorDept(Long deptId) {
        if (CONTRACTOR_DEPT_ID.equals(deptId)) {
            return true;
        }
        List<DeptRespDTO> parents = deptApi.getParentDeptList(deptId);
        return parents != null && parents.stream().anyMatch(parent -> CONTRACTOR_DEPT_ID.equals(parent.getId()));
    }

    private Set<Long> deptTree(Long deptId) {
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(deptId);
        List<DeptRespDTO> children = deptApi.getChildDeptList(deptId);
        if (children != null) {
            children.forEach(dept -> ids.add(dept.getId()));
        }
        return ids;
    }
}
