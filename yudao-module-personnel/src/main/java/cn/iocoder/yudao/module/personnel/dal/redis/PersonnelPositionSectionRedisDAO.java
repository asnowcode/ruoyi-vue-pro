package cn.iocoder.yudao.module.personnel.dal.redis;

import cn.iocoder.yudao.module.personnel.dal.dataobject.topology.PersonnelPositionSectionDO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;

/**
 * 岗位与路（Section）映射的 Redis Hash 持久化缓存。
 * Key: {@code personnel:position_section:{tenantId}}
 */
@Repository
public class PersonnelPositionSectionRedisDAO {

    public static final String KEY_PREFIX = "personnel:position_section:";
    private static final Comparator<PersonnelPositionSectionDO> ORDER =
            Comparator.comparing(PersonnelPositionSectionDO::getSort, Comparator.nullsLast(Integer::compareTo))
                    .thenComparing(PersonnelPositionSectionDO::getId, Comparator.nullsLast(Long::compareTo));

    @Autowired(required = false)
    private StringRedisTemplate stringRedisTemplate;

    public List<PersonnelPositionSectionDO> getAll() {
        return PersonnelRedisHashCache.getAll(stringRedisTemplate, formatKey(), PersonnelPositionSectionDO.class, ORDER);
    }

    public void putAll(List<PersonnelPositionSectionDO> rows) {
        PersonnelRedisHashCache.putAll(stringRedisTemplate, formatKey(), rows, PersonnelPositionSectionDO::getPositionName);
    }

    public void delete() {
        PersonnelRedisHashCache.delete(stringRedisTemplate, formatKey());
    }

    public static String formatKey() {
        return PersonnelRedisHashCache.tenantKey(KEY_PREFIX);
    }
}
