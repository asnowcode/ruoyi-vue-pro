package cn.iocoder.yudao.module.personnel.dal.redis;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * 人员拓扑字典共用的 Redis Hash 缓存辅助类：
 * 采用「临时 Key 写入 + 设置 TTL + 原子 RENAME 切换」消除删后写竞态与永久陈旧缓存。
 */
@Slf4j
final class PersonnelRedisHashCache {

    static final Duration DEFAULT_TTL = Duration.ofHours(24);

    private PersonnelRedisHashCache() { }

    static String tenantKey(String prefix) {
        Long tenantId = TenantContextHolder.getTenantId();
        return prefix + (tenantId != null ? tenantId : 1L);
    }

    static <T> List<T> getAll(StringRedisTemplate redis, String key, Class<T> type, Comparator<T> comparator) {
        if (redis == null) {
            return List.of();
        }
        try {
            Map<Object, Object> entries = redis.opsForHash().entries(key);
            if (CollUtil.isEmpty(entries)) {
                return List.of();
            }
            List<T> rows = new ArrayList<>(entries.size());
            for (Object rawValue : entries.values()) {
                if (rawValue == null) {
                    continue;
                }
                T parsed = JsonUtils.parseObject(rawValue.toString(), type);
                if (parsed != null) {
                    rows.add(parsed);
                }
            }
            rows.sort(comparator);
            return rows;
        } catch (RuntimeException ex) {
            log.warn("Failed to read Redis Hash key={}, falling back to DB", key, ex);
            return List.of();
        }
    }

    static <T> void putAll(StringRedisTemplate redis, String key, List<T> rows, Function<T, String> fieldExtractor) {
        if (redis == null || CollUtil.isEmpty(rows)) {
            return;
        }
        Map<String, String> map = new LinkedHashMap<>(rows.size());
        for (T row : rows) {
            String field = row == null ? null : fieldExtractor.apply(row);
            if (field != null) {
                map.put(field, JsonUtils.toJsonString(row));
            }
        }
        if (map.isEmpty()) {
            return;
        }
        String tmpKey = key + ":tmp:" + UUID.randomUUID();
        try {
            redis.opsForHash().putAll(tmpKey, map);
            redis.expire(tmpKey, DEFAULT_TTL);
            redis.rename(tmpKey, key);
        } catch (RuntimeException ex) {
            try {
                redis.delete(tmpKey);
            } catch (RuntimeException ignored) {
                // ignore cleanup failure
            }
            log.warn("Failed to atomically persist Redis Hash key={}", key, ex);
        }
    }

    static void delete(StringRedisTemplate redis, String key) {
        if (redis == null) {
            return;
        }
        try {
            redis.delete(key);
        } catch (RuntimeException ex) {
            log.warn("Failed to evict Redis Hash key={}", key, ex);
        }
    }
}
