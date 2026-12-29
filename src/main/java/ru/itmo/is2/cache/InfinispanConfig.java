package ru.itmo.is2.cache;

import java.io.IOException;
import java.io.InputStream;

import org.infinispan.manager.DefaultCacheManager;
import org.infinispan.manager.EmbeddedCacheManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Configuration
public class InfinispanConfig {

    @Bean(destroyMethod = "stop")
    public EmbeddedCacheManager infinispanCacheManager(
            @Value("${app.cache.infinispan-config:infinispan.xml}") String configPath) throws IOException {
        ClassPathResource resource = new ClassPathResource(configPath);
        DefaultCacheManager manager;
        try (InputStream is = resource.getInputStream()) {
            manager = new DefaultCacheManager(is);
        }
        InfinispanCacheHolder.setCacheManager(manager);
        for (String name : InfinispanCacheHolder.configuredCacheNames()) {
            manager.getCache(name);
        }
        log.atInfo()
                .setMessage("Initialized Infinispan L2 JPA Cache manager")
                .addKeyValue("config", configPath)
                .addKeyValue("caches", InfinispanCacheHolder.configuredCacheNames())
                .log();
        return manager;
    }
}
