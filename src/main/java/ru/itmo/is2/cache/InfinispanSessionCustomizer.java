package ru.itmo.is2.cache;

import org.eclipse.persistence.config.CacheIsolationType;
import org.eclipse.persistence.descriptors.ClassDescriptor;
import org.eclipse.persistence.sessions.Session;
import org.eclipse.persistence.sessions.SessionCustomizer;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class InfinispanSessionCustomizer implements SessionCustomizer {

    @Override
    public void customize(Session session) {
        for (ClassDescriptor descriptor : session.getDescriptors().values()) {
            CacheIsolationType isolation = descriptor.getCacheIsolation();
            if (isolation == null || isolation == CacheIsolationType.SHARED) {
                descriptor.setCacheInterceptorClass(InfinispanCacheInterceptor.class);
                log.atDebug()
                        .setMessage("Attached Infinispan L2 cache interceptor to entity descriptor")
                        .addKeyValue("entity", descriptor.getJavaClassName())
                        .addKeyValue("cache", InfinispanCacheHolder.cacheNameFor(descriptor.getJavaClass()))
                        .log();
            }
        }
    }
}
