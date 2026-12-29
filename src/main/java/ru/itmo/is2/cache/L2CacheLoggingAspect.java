package ru.itmo.is2.cache;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.itmo.is2.dto.cache.L2CacheStatsDto;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class L2CacheLoggingAspect {
    private final L2CacheStatisticsService statisticsService;

    @Around("execution(* ru.itmo.is2.service..*(..)) || execution(* ru.itmo.is2.imports..*(..))")
    public Object logL2CacheStatistics(ProceedingJoinPoint joinPoint) throws Throwable {
        if (!statisticsService.isLoggingEnabled()) {
            return joinPoint.proceed();
        }
        L2CacheStatsDto before = statisticsService.getSnapshot();
        try {
            return joinPoint.proceed();
        } finally {
            L2CacheStatsDto after = statisticsService.getSnapshot();
            long deltaHits = after.getTotalHits() - before.getTotalHits();
            long deltaMisses = after.getTotalMisses() - before.getTotalMisses();
            long deltaStores = after.getTotalStores() - before.getTotalStores();
            if (deltaHits > 0 || deltaMisses > 0 || deltaStores > 0) {
                log.atInfo()
                        .setMessage("L2 JPA Cache statistics")
                        .addKeyValue("event", "l2_cache_stats")
                        .addKeyValue("method", joinPoint.getSignature().toShortString())
                        .addKeyValue("deltaHits", deltaHits)
                        .addKeyValue("deltaMisses", deltaMisses)
                        .addKeyValue("deltaStores", deltaStores)
                        .addKeyValue("totalHits", after.getTotalHits())
                        .addKeyValue("totalMisses", after.getTotalMisses())
                        .addKeyValue("hitRatioPercent", after.getHitRatio())
                        .addKeyValue("entries", after.getTotalEntries())
                        .log();
            }
        }
    }
}
