package ru.itmo.is2.config;

import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.alibaba.druid.pool.DruidDataSource;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Configuration
@EnableConfigurationProperties(DruidPoolProperties.class)
public class DruidDataSourceConfig {

    @Bean(initMethod = "init", destroyMethod = "close")
    @Primary
    public DataSource dataSource(DataSourceProperties base, DruidPoolProperties druid) throws SQLException {
        DruidDataSource dataSource = new DruidDataSource();
        dataSource.setUrl(base.getUrl());
        dataSource.setUsername(base.getUsername());
        dataSource.setPassword(base.getPassword());
        dataSource.setDriverClassName(base.determineDriverClassName());

        dataSource.setInitialSize(druid.getInitialSize());
        dataSource.setMinIdle(druid.getMinIdle());
        dataSource.setMaxActive(druid.getMaxActive());
        dataSource.setMaxWait(druid.getMaxWait());
        dataSource.setTimeBetweenEvictionRunsMillis(druid.getTimeBetweenEvictionRunsMillis());
        dataSource.setMinEvictableIdleTimeMillis(druid.getMinEvictableIdleTimeMillis());
        dataSource.setMaxEvictableIdleTimeMillis(druid.getMaxEvictableIdleTimeMillis());
        dataSource.setValidationQuery(druid.getValidationQuery());
        dataSource.setValidationQueryTimeout(druid.getValidationQueryTimeout());
        dataSource.setTestWhileIdle(druid.isTestWhileIdle());
        dataSource.setTestOnBorrow(druid.isTestOnBorrow());
        dataSource.setTestOnReturn(druid.isTestOnReturn());
        dataSource.setKeepAlive(druid.isKeepAlive());
        dataSource.setPoolPreparedStatements(druid.isPoolPreparedStatements());
        dataSource.setMaxPoolPreparedStatementPerConnectionSize(druid.getMaxPoolPreparedStatementPerConnectionSize());
        dataSource.setConnectionErrorRetryAttempts(druid.getConnectionErrorRetryAttempts());
        dataSource.setBreakAfterAcquireFailure(druid.isBreakAfterAcquireFailure());
        dataSource.setRemoveAbandoned(druid.isRemoveAbandoned());
        dataSource.setRemoveAbandonedTimeout(druid.getRemoveAbandonedTimeout());
        dataSource.setLogAbandoned(druid.isLogAbandoned());
        if (druid.getFilters() != null && !druid.getFilters().isBlank()) {
            dataSource.setFilters(druid.getFilters());
        }

        log.atInfo()
                .setMessage("Configured Druid connection pool")
                .addKeyValue("url", base.getUrl())
                .addKeyValue("initialSize", druid.getInitialSize())
                .addKeyValue("minIdle", druid.getMinIdle())
                .addKeyValue("maxActive", druid.getMaxActive())
                .addKeyValue("maxWaitMs", druid.getMaxWait())
                .log();
        return dataSource;
    }
}
