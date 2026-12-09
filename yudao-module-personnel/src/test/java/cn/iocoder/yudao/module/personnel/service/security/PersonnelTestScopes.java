package cn.iocoder.yudao.module.personnel.service.security;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;

import java.util.List;
import java.util.Set;

public final class PersonnelTestScopes {
    private PersonnelTestScopes() { }

    public static PersonnelScope resolve(PermissionCommonApi permissionApi) {
        LoginUser user = SecurityFrameworkUtils.getLoginUser();
        if (user == null) {
            return PersonnelScope.NONE;
        }
        String key = PersonnelTestScopes.class.getName();
        PersonnelScope cached = user.getContext(key, PersonnelScope.class);
        if (cached != null) {
            return cached;
        }
        var departments = permissionApi.getDeptDataPermission(user.getId());
        PersonnelScope scope = PersonnelScope.NONE;
        if (departments != null && (Boolean.TRUE.equals(departments.getAll())
                || departments.getDeptIds() != null && !departments.getDeptIds().isEmpty())) {
            var predicate = new PersonnelScope.Scope(Boolean.TRUE.equals(departments.getAll()) ? Set.of() : departments.getDeptIds(),
                    Set.of(), Set.of(), false);
            scope = new PersonnelScope(List.of(predicate), List.of(predicate), true, false, Boolean.TRUE.equals(departments.getAll()));
        }
        user.setContext(key, scope);
        return scope;
    }
}
