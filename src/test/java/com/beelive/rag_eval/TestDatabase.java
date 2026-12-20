package com.beelive.rag_eval;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Gives a test class its own empty PostgreSQL schema. Use only when DB_URL is set, as it is in CI. */
public final class TestDatabase {

    private TestDatabase() {
    }

    public static JdbcTemplate freshSchema(String name) {
        JdbcTemplate admin = new JdbcTemplate(dataSource("public"));
        admin.execute("DROP SCHEMA IF EXISTS " + name + " CASCADE");
        admin.execute("CREATE SCHEMA " + name);
        return new JdbcTemplate(dataSource(name + ",public"));
    }

    private static DriverManagerDataSource dataSource(String schemas) {
        String url = System.getenv("DB_URL");
        return new DriverManagerDataSource(
                url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schemas,
                System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
    }
}
