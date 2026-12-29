package ru.itmo.is2.cache;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import org.infinispan.Cache;
import org.infinispan.manager.EmbeddedCacheManager;
import org.infinispan.stats.Stats;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.persistence.EntityManagerFactory;
import lombok.extern.slf4j.Slf4j;
import ru.itmo.is2.dto.cache.L2CacheStatsDto;

@Slf4j
@Service
public class L2CacheStatisticsService {
    private final EmbeddedCacheManager cacheManager;
    private final EntityManagerFactory entityManagerFactory;
    private final AtomicBoolean loggingEnabled;

    public L2CacheStatisticsService(
            EmbeddedCacheManager cacheManager,
            EntityManagerFactory entityManagerFactory,
            @Value("${app.cache.logging-enabled:true}") boolean initialLoggingEnabled) {
        this.cacheManager = cacheManager;
        this.entityManagerFactory = entityManagerFactory;
        this.loggingEnabled = new AtomicBoolean(initialLoggingEnabled);
    }

    public boolean isLoggingEnabled() {
        return loggingEnabled.get();
    }

    public boolean setLoggingEnabled(boolean enabled) {
        loggingEnabled.set(enabled);
        log.atInfo()
                .setMessage("L2 JPA Cache statistics logging toggled")
                .addKeyValue("event", "l2_cache_logging_toggled")
                .addKeyValue("loggingEnabled", enabled)
                .log();
        return enabled;
    }

    public L2CacheStatsDto getSnapshot() {
        Map<String, L2CacheStatsDto.RegionStats> regions = new LinkedHashMap<>();
        long totalHits = 0;
        long totalMisses = 0;
        long totalStores = 0;
        long totalEvictions = 0;
        int totalEntries = 0;

        for (String name : InfinispanCacheHolder.configuredCacheNames()) {
            Cache<Object, Object> cache = cacheManager.getCache(name);
            Stats stats = cache.getAdvancedCache().getStats();
            long hits = stats.getHits();
            long misses = stats.getMisses();
            long stores = stats.getStores();
            long evictions = stats.getEvictions();
            int entries = (int) stats.getApproximateEntries();
            double ratio = computeHitRatio(hits, misses);

            regions.put(name, new L2CacheStatsDto.RegionStats(hits, misses, stores, evictions, entries, ratio));
            totalHits += hits;
            totalMisses += misses;
            totalStores += stores;
            totalEvictions += evictions;
            totalEntries += entries;
        }

        return new L2CacheStatsDto(
                loggingEnabled.get(),
                totalHits,
                totalMisses,
                totalStores,
                totalEvictions,
                totalEntries,
                computeHitRatio(totalHits, totalMisses),
                regions
        );
    }

    public void clearAll() {
        entityManagerFactory.getCache().evictAll();
        for (String name : InfinispanCacheHolder.configuredCacheNames()) {
            cacheManager.getCache(name).clear();
        }
        log.atInfo()
                .setMessage("L2 JPA Cache cleared")
                .addKeyValue("event", "l2_cache_cleared")
                .log();
    }

    public void resetStats() {
        for (String name : InfinispanCacheHolder.configuredCacheNames()) {
            cacheManager.getCache(name).getAdvancedCache().getStats().reset();
        }
    }

    private static double computeHitRatio(long hits, long misses) {
        long total = hits + misses;
        if (total == 0) {
            return 0.0;
        }
        return Math.round((hits * 10000.0) / total) / 100.0;
    }
}
