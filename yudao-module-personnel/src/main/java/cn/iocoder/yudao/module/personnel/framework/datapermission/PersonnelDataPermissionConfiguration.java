package cn.iocoder.yudao.module.personnel.framework.datapermission;

import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class PersonnelDataPermissionConfiguration {

    @Bean
    public PersonnelDataPermissionRule personnelDataPermissionRule(PersonnelScopeResolver scopeResolver) {
        return new PersonnelDataPermissionRule(scopeResolver);
    }

}
