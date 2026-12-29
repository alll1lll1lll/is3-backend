package ru.itmo.is2.dto.cache;

import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class L2CacheStatsDto {
    private boolean loggingEnabled;
    private long totalHits;
    private long totalMisses;
    private long totalStores;
    private long totalEvictions;
    private int totalEntries;
    private double hitRatio;
    private Map<String, RegionStats> regions;

    @Getter
    @AllArgsConstructor
    public static class RegionStats {
        private long hits;
        private long misses;
        private long stores;
        private long evictions;
        private int entries;
        private double hitRatio;
    }
}
