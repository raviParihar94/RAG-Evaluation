package com.beelive.rag_eval;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Gives a test class its own PostgreSQL schema. Use only when DB_URL is set, as it is in CI. */
public final class TestDatabase {

    private TestDatabase() {
    }

    /** A schema with the application's migrations applied. */
    public static JdbcTemplate freshSchema(String name) {
        JdbcTemplate jdbc = emptySchema(name);
        migrate(name);
        return jdbc;
    }

    static void migrate(String name) {
        Flyway.configure()
                .dataSource(dataSource(name + ",public"))
                .schemas(name)
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load()
                .migrate();
    }

    static JdbcTemplate emptySchema(String name) {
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
