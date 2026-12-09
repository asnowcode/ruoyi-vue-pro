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
        for (int plant = 1; plant <= 2; plant++) {
            if (permissionApi.hasAnyRoles(userId, "personnel_plant" + plant + "_maintainer")) {
                Set<Long> departments = deptTree(PRODUCTION_DEPT_ID);
                PersonnelScope.Scope plantWrite = new PersonnelScope.Scope(departments, Set.of("PLANT_" + plant), Set.of(), true);
                read.add(new PersonnelScope.Scope(departments, Set.of(), Set.of(), true));
                write.add(plantWrite);
                delete.add(plantWrite);
                canExport = true;
                maintainer = true;
            }
        }
        if (permissionApi.hasAnyRoles(userId, "personnel_niamey_maintainer")) {
            PersonnelScope.Scope niamey = new PersonnelScope.Scope(deptTree(PRODUCTION_DEPT_ID), Set.of(), Set.of("Niamey"), true);
            read.add(niamey);
            write.add(niamey);
            delete.add(niamey);
            canExport = true;
            maintainer = true;
        }
        for (String area : AREAS) {
            if (permissionApi.hasAnyRoles(userId, "personnel_area_chief_" + area.toLowerCase(java.util.Locale.ROOT))) {
                // 片长是只读时间线观察者：可读命中本片区的已生效动迁
                read.add(new PersonnelScope.Scope(Set.of(), Set.of(), Set.of(area), false, true));
            }
        }
        boolean leader = permissionApi.hasAnyRoles(userId, "personnel_dept_leader");
        if (leader || supervisor) {
            String deptId = user.getInfo() == null ? null : user.getInfo().get(LoginUser.INFO_KEY_DEPT_ID);
            if (deptId != null && deptId.matches("[0-9]{1,18}")) {
                read.add(new PersonnelScope.Scope(deptTree(Long.valueOf(deptId)), Set.of(), Set.of(), !supervisor, true));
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
