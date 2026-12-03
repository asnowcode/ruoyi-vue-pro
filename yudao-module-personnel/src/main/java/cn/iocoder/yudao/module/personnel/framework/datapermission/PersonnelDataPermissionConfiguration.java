package cn.iocoder.yudao.module.personnel.framework.datapermission;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class PersonnelDataPermissionConfiguration {

    @Bean
    public PersonnelDataPermissionRule personnelDataPermissionRule(PermissionCommonApi permissionApi) {
        return new PersonnelDataPermissionRule(permissionApi);
    }

}
