package ru.itmo.is2.cache;

import java.util.List;
import java.util.Map;

import org.infinispan.Cache;
import org.infinispan.manager.EmbeddedCacheManager;

import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.model.Coordinates;
import ru.itmo.is2.model.ImportOperation;
import ru.itmo.is2.model.Location;
import ru.itmo.is2.model.Route;

public final class InfinispanCacheHolder {
    public static final String DEFAULT_CACHE = "default-l2-cache";

    private static final List<String> CONFIGURED_CACHES = List.of(
            "route-cache",
            "location-cache",
            "coordinates-cache",
            "user-cache",
            "import-operation-cache"
    );

    private static final Map<Class<?>, String> ENTITY_CACHES = Map.of(
            Route.class, "route-cache",
            Location.class, "location-cache",
            Coordinates.class, "coordinates-cache",
            AppUser.class, "user-cache",
            ImportOperation.class, "import-operation-cache"
    );

    private static volatile EmbeddedCacheManager cacheManager;

    private InfinispanCacheHolder() {
    }

    public static void setCacheManager(EmbeddedCacheManager manager) {
        cacheManager = manager;
    }

    public static EmbeddedCacheManager getCacheManager() {
        return cacheManager;
    }

    public static String cacheNameFor(Class<?> entityClass) {
        return entityClass == null ? DEFAULT_CACHE : ENTITY_CACHES.getOrDefault(entityClass, DEFAULT_CACHE);
    }

    public static List<String> configuredCacheNames() {
        return CONFIGURED_CACHES;
    }

    @SuppressWarnings("unchecked")
    public static <K, V> Cache<K, V> getCache(Class<?> entityClass) {
        EmbeddedCacheManager manager = cacheManager;
        return manager == null ? null : manager.getCache(cacheNameFor(entityClass));
    }
}
