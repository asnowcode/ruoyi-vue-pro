package cn.iocoder.yudao.module.personnel.dal.redis;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelCertificateTypeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelPositionSectionDO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PersonnelRedisHashCacheTest extends BaseMockitoUnitTest {
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private HashOperations<String, Object, Object> hashOperations;

    private PersonnelPositionSectionRedisDAO positionDAO;
    private PersonnelCertificateTypeRedisDAO certificateDAO;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        lenient().when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        positionDAO = new PersonnelPositionSectionRedisDAO();
        ReflectionTestUtils.setField(positionDAO, "stringRedisTemplate", redisTemplate);
        certificateDAO = new PersonnelCertificateTypeRedisDAO();
        ReflectionTestUtils.setField(certificateDAO, "stringRedisTemplate", redisTemplate);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void putAllWritesTmpKeySetsTtlAndRenamesAtomically() {
        var cert1 = new PersonnelCertificateTypeDO();
        cert1.setCode("ELECTRICIAN");
        cert1.setName("电工证");
        cert1.setSort(2);
        var cert2 = new PersonnelCertificateTypeDO();
        cert2.setCode("H2S");
        cert2.setName("硫化氢防护证 (H2S)");
        cert2.setSort(1);

        certificateDAO.putAll(List.of(cert1, cert2));

        ArgumentCaptor<String> tmpKeyCaptor = ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<Object, Object>> mapCaptor = ArgumentCaptor.forClass(Map.class);
        verify(hashOperations).putAll(tmpKeyCaptor.capture(), mapCaptor.capture());
        String tmpKey = tmpKeyCaptor.getValue();
        assertTrue(tmpKey.startsWith("personnel:certificate_type:1:tmp:"));
        assertEquals(2, mapCaptor.getValue().size());
        verify(redisTemplate).expire(tmpKey, PersonnelRedisHashCache.DEFAULT_TTL);
        verify(redisTemplate).rename(tmpKey, "personnel:certificate_type:1");
        verify(redisTemplate, never()).delete("personnel:certificate_type:1");

        // Round-trip via getAll sorts by sort asc
        Map<Object, Object> stored = new LinkedHashMap<>(mapCaptor.getValue());
        when(hashOperations.entries("personnel:certificate_type:1")).thenReturn(stored);
        List<PersonnelCertificateTypeDO> loaded = certificateDAO.getAll();
        assertEquals(List.of("H2S", "ELECTRICIAN"), loaded.stream().map(PersonnelCertificateTypeDO::getCode).toList());
    }

    @Test
    void renameFailureCleansUpTmpKeyAndGetAllFallsBackOnRedisError() {
        var pos = new PersonnelPositionSectionDO();
        pos.setDeptId(101L);
        pos.setPositionName("Operator");
        pos.setSectionDeptId(106L);
        pos.setSort(1);

        doThrow(new RuntimeException("redis down")).when(redisTemplate).rename(anyString(), eq("personnel:position_section:1"));
        assertDoesNotThrow(() -> positionDAO.putAll(List.of(pos)));
        verify(redisTemplate).delete(argThat((String k) -> k != null && k.startsWith("personnel:position_section:1:tmp:")));

        when(hashOperations.entries("personnel:position_section:1")).thenThrow(new RuntimeException("timeout"));
        assertTrue(positionDAO.getAll().isEmpty());
    }
}
