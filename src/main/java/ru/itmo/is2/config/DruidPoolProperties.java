package ru.itmo.is2.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "spring.datasource.druid")
public class DruidPoolProperties {
    private int initialSize = 5;
    private int minIdle = 5;
    private int maxActive = 30;
    private long maxWait = 10000L;
    private long timeBetweenEvictionRunsMillis = 60000L;
    private long minEvictableIdleTimeMillis = 300000L;
    private long maxEvictableIdleTimeMillis = 900000L;
    private String validationQuery = "SELECT 1";
    private int validationQueryTimeout = 5;
    private boolean testWhileIdle = true;
    private boolean testOnBorrow = false;
    private boolean testOnReturn = false;
    private boolean keepAlive = true;
    private boolean poolPreparedStatements = true;
    private int maxPoolPreparedStatementPerConnectionSize = 20;
    private int connectionErrorRetryAttempts = 2;
    private boolean breakAfterAcquireFailure = false;
    private boolean removeAbandoned = true;
    private int removeAbandonedTimeout = 180;
    private boolean logAbandoned = true;
    private String filters = "stat";
}
