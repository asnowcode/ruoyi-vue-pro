package cn.iocoder.yudao.module.system.api.dept;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.DeptMapper;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Import({DeptApiImpl.class, DeptApiImplTest.TenantTestConfiguration.class})
class DeptApiImplTest extends BaseDbUnitTest {

    @Resource
    private DeptApi deptApi;
    @Resource
    private DeptMapper deptMapper;
    @MockitoBean
    private DeptService deptService;

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void testGetDeptListByNamesReturnsAllExactMatchesInCurrentTenant() {
        TenantContextHolder.setTenantId(1L);
        DeptDO first = insertDept("Finance", CommonStatusEnum.ENABLE);
        DeptDO second = insertDept("Finance", CommonStatusEnum.DISABLE);
        DeptDO third = insertDept("HR", CommonStatusEnum.ENABLE);
        insertDept("Finance team", CommonStatusEnum.ENABLE);
        insertDept("finance", CommonStatusEnum.ENABLE);
        TenantContextHolder.setTenantId(2L);
        insertDept("Finance", CommonStatusEnum.ENABLE);
        TenantContextHolder.setTenantId(1L);

        List<DeptRespDTO> result = deptApi.getDeptListByNames(List.of("Finance", "HR"));

        assertEquals(Set.of(first.getId(), second.getId(), third.getId()),
                result.stream().map(DeptRespDTO::getId).collect(Collectors.toSet()));
        assertEquals(3, result.size());
        assertEquals("Finance", result.stream().filter(dept -> dept.getId().equals(second.getId()))
                .findFirst().orElseThrow().getName());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), result.stream()
                .filter(dept -> dept.getId().equals(second.getId())).findFirst().orElseThrow().getStatus());
    }

    @Test
    void testGetDeptListByNamesEmptyInputNeedsNoTenantOrQuery() {
        TenantContextHolder.clear(); // A query would fail without the tenant required by the interceptor.
        assertEquals(List.of(), deptApi.getDeptListByNames(null));
        assertEquals(List.of(), deptApi.getDeptListByNames(List.of()));
    }

    private DeptDO insertDept(String name, CommonStatusEnum status) {
        DeptDO dept = new DeptDO().setName(name).setStatus(status.getStatus());
        deptMapper.insert(dept);
        return dept;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantTestConfiguration {

        @Bean
        static BeanPostProcessor tenantMybatisPlusInterceptorPostProcessor() {
            return new BeanPostProcessor() {

                @Override
                public Object postProcessBeforeInitialization(Object bean, String beanName) {
                    if (bean instanceof MybatisPlusInterceptor) {
                        MyBatisUtils.addInterceptor((MybatisPlusInterceptor) bean, new TenantLineInnerInterceptor(
                                new TenantDatabaseInterceptor(new TenantProperties())), 0);
                    }
                    return bean;
                }
            };
        }
    }

}
