package ru.itmo.is2.cache;

import java.util.HashMap;
import java.util.Map;

import org.eclipse.persistence.descriptors.ClassDescriptor;
import org.eclipse.persistence.internal.identitymaps.CacheKey;
import org.eclipse.persistence.internal.identitymaps.IdentityMap;
import org.eclipse.persistence.internal.sessions.AbstractSession;
import org.eclipse.persistence.sessions.interceptors.CacheInterceptor;
import org.eclipse.persistence.sessions.interceptors.CacheKeyInterceptor;
import org.infinispan.Cache;

public class InfinispanCacheInterceptor extends CacheInterceptor {

    public InfinispanCacheInterceptor(IdentityMap targetIdentityMap, AbstractSession interceptedSession) {
        super(targetIdentityMap, interceptedSession);
    }

    private Cache<Object, CacheKey> cache() {
        return InfinispanCacheHolder.getCache(getDescriptorClass());
    }

    private CacheKey lookupFromInfinispan(Object key) {
        Cache<Object, CacheKey> infinispan = cache();
        if (infinispan == null || key == null) {
            return null;
        }
        CacheKey cached = infinispan.get(key);
        if (cached == null) {
            targetIdentityMap.remove(key, null);
        }
        return cached;
    }

    void storeInInfinispan(Object key, CacheKey cacheKey) {
        Cache<Object, CacheKey> infinispan = cache();
        if (infinispan != null && key != null && cacheKey != null && cacheKey.getObject() != null) {
            infinispan.put(key, cacheKey);
        }
    }

    void removeFromInfinispan(Object key) {
        Cache<Object, CacheKey> infinispan = cache();
        if (infinispan != null && key != null) {
            infinispan.remove(key);
        }
    }

    @Override
    protected CacheKeyInterceptor createCacheKeyInterceptor(CacheKey wrappedKey) {
        return new InfinispanCacheKeyInterceptor(wrappedKey, this);
    }

    @Override
    public Object get(Object key) {
        CacheKey cached = lookupFromInfinispan(key);
        return cached == null ? null : cached.getObject();
    }

    @Override
    public CacheKey getCacheKey(Object key, boolean forMerge) {
        return lookupFromInfinispan(key);
    }

    @Override
    public CacheKey getCacheKeyForLock(Object key) {
        return lookupFromInfinispan(key);
    }

    @Override
    public CacheKey acquireReadLockOnCacheKey(Object key) {
        CacheKey cached = lookupFromInfinispan(key);
        if (cached != null) {
            cached.acquireReadLock();
        }
        return cached;
    }

    @Override
    public CacheKey acquireReadLockOnCacheKeyNoWait(Object key) {
        CacheKey cached = lookupFromInfinispan(key);
        return cached != null && cached.acquireReadLockNoWait() ? cached : null;
    }

    @Override
    public CacheKey acquireLock(Object key, boolean forMerge, boolean isNoWait) {
        CacheKey cached = lookupFromInfinispan(key);
        if (cached == null) {
            return super.acquireLock(key, forMerge, isNoWait);
        }
        if (isNoWait) {
            return cached.acquireNoWait(forMerge) ? cached : null;
        }
        cached.acquire(forMerge);
        return cached;
    }

    @Override
    public CacheKey acquireLockNoWait(Object key, boolean forMerge) {
        CacheKey cached = lookupFromInfinispan(key);
        if (cached == null) {
            return super.acquireLockNoWait(key, forMerge);
        }
        return cached.acquireNoWait(forMerge) ? cached : null;
    }

    @Override
    public CacheKey acquireDeferredLock(Object key, boolean isNoWait) {
        CacheKey cached = lookupFromInfinispan(key);
        if (cached == null) {
            return super.acquireDeferredLock(key, isNoWait);
        }
        cached.acquireDeferredLock();
        return cached;
    }

    @Override
    public CacheKey put(Object key, Object value, Object writeLockValue, long readTime) {
        CacheKey cacheKey = super.put(key, value, writeLockValue, readTime);
        storeInInfinispan(key, cacheKey);
        return cacheKey;
    }

    @Override
    public Object remove(Object key, Object object) {
        removeFromInfinispan(key);
        return super.remove(key, object);
    }

    @Override
    public Object remove(CacheKey cacheKey) {
        if (cacheKey != null) {
            removeFromInfinispan(cacheKey.getKey());
        }
        return super.remove(cacheKey);
    }

    @Override
    public boolean containsKey(Object key) {
        Cache<Object, CacheKey> infinispan = cache();
        return infinispan != null && key != null ? infinispan.containsKey(key) : super.containsKey(key);
    }

    @Override
    public int getSize() {
        Cache<Object, CacheKey> infinispan = cache();
        return infinispan != null ? infinispan.size() : super.getSize();
    }

    @Override
    public void release() {
        Cache<Object, CacheKey> infinispan = cache();
        if (infinispan != null) {
            infinispan.clear();
        }
        targetIdentityMap.release();
    }

    @Override
    public Object clone() {
        return new InfinispanCacheInterceptor((IdentityMap) targetIdentityMap.clone(), interceptedSession);
    }

    @Override
    public Map<Object, Object> getAllFromIdentityMapWithEntityPK(Object[] pkList,
                                                                 ClassDescriptor descriptor,
                                                                 AbstractSession session) {
        Map<Object, Object> result = new HashMap<>();
        if (pkList == null) {
            return result;
        }
        for (Object pk : pkList) {
            Object entity = get(pk);
            if (entity != null) {
                result.put(pk, entity);
            }
        }
        return result;
    }

    @Override
    public Map<Object, CacheKey> getAllCacheKeysFromIdentityMapWithEntityPK(Object[] pkList,
                                                                            ClassDescriptor descriptor,
                                                                            AbstractSession session) {
        Map<Object, CacheKey> result = new HashMap<>();
        if (pkList == null) {
            return result;
        }
        for (Object pk : pkList) {
            CacheKey cacheKey = getCacheKey(pk, false);
            if (cacheKey != null) {
                result.put(pk, cacheKey);
            }
        }
        return result;
    }
}
