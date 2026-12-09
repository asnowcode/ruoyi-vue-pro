package cn.iocoder.yudao.module.personnel.dal.redis;

import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelCertificateTypeDO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;

/**
 * 持证情况字典的 Redis Hash 持久化缓存。
 * Key: {@code personnel:certificate_type:{tenantId}}
 */
@Repository
public class PersonnelCertificateTypeRedisDAO {

    public static final String KEY_PREFIX = "personnel:certificate_type:";
    private static final Comparator<PersonnelCertificateTypeDO> ORDER =
            Comparator.comparing(PersonnelCertificateTypeDO::getSort, Comparator.nullsLast(Integer::compareTo))
                    .thenComparing(PersonnelCertificateTypeDO::getId, Comparator.nullsLast(Long::compareTo));

    @Autowired(required = false)
    private StringRedisTemplate stringRedisTemplate;

    public List<PersonnelCertificateTypeDO> getAll() {
        return PersonnelRedisHashCache.getAll(stringRedisTemplate, formatKey(), PersonnelCertificateTypeDO.class, ORDER);
    }

    public void putAll(List<PersonnelCertificateTypeDO> rows) {
        PersonnelRedisHashCache.putAll(stringRedisTemplate, formatKey(), rows, PersonnelCertificateTypeDO::getCode);
    }

    public void delete() {
        PersonnelRedisHashCache.delete(stringRedisTemplate, formatKey());
    }

    public static String formatKey() {
        return PersonnelRedisHashCache.tenantKey(KEY_PREFIX);
    }
}
