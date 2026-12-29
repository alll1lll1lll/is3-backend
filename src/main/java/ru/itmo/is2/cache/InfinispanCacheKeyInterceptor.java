package ru.itmo.is2.cache;

import org.eclipse.persistence.internal.identitymaps.CacheKey;
import org.eclipse.persistence.sessions.interceptors.CacheKeyInterceptor;

class InfinispanCacheKeyInterceptor extends CacheKeyInterceptor {
    private final InfinispanCacheInterceptor owner;

    InfinispanCacheKeyInterceptor(CacheKey wrappedKey, InfinispanCacheInterceptor owner) {
        super(wrappedKey);
        this.owner = owner;
    }

    @Override
    public void setObject(Object object) {
        super.setObject(object);
        if (object != null) {
            owner.storeInInfinispan(getKey(), this);
        }
    }

    @Override
    public Object removeFromOwningMap() {
        owner.removeFromInfinispan(getKey());
        return super.removeFromOwningMap();
    }
}
