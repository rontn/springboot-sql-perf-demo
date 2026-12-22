package com.example.orderperf.config;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Counts the SQL statements Hibernate prepares on the current thread, so the N+1 problem is
 * visible in a response header instead of having to be dug out of logs.
 */
@Configuration
public class SqlStatementCounter {

    private static final ThreadLocal<int[]> COUNT = ThreadLocal.withInitial(() -> new int[1]);

    public static void reset() {
        COUNT.get()[0] = 0;
    }

    public static int current() {
        return COUNT.get()[0];
    }

    @Bean
    HibernatePropertiesCustomizer statementCounting() {
        StatementInspector inspector = sql -> {
            COUNT.get()[0]++;
            return sql;
        };
        return properties -> properties.put(AvailableSettings.STATEMENT_INSPECTOR, inspector);
    }
}
