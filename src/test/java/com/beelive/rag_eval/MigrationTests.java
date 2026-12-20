package com.beelive.rag_eval;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class MigrationTests {

    private static final List<String> TABLES = List.of("app_users", "chat_messages", "chat_sessions", "ingestion_jobs",
            "rag_ingested_chunks", "rag_ingested_documents", "revoked_tokens");

    @Test
    void createsEveryTableInAnEmptyDatabase() {
        JdbcTemplate jdbc = TestDatabase.emptySchema("it_migration_new");

        TestDatabase.migrate("it_migration_new");

        assertEquals(TABLES, tables(jdbc, "it_migration_new"));
    }

    @Test
    void keepsDataFromVersionsWithoutMigrations() {
        JdbcTemplate jdbc = TestDatabase.emptySchema("it_migration_existing");
        jdbc.execute("""
                CREATE TABLE chat_sessions (
                    id UUID PRIMARY KEY, user_id VARCHAR(255) NOT NULL, title VARCHAR(255) NOT NULL,
                    created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL)
                """);
        jdbc.update("INSERT INTO chat_sessions VALUES (gen_random_uuid(), 'alice', 'Old chat', now(), now())");

        TestDatabase.migrate("it_migration_existing");
        TestDatabase.migrate("it_migration_existing");

        assertEquals("Old chat", jdbc.queryForObject("SELECT title FROM chat_sessions", String.class));
        assertEquals(TABLES, tables(jdbc, "it_migration_existing"));
    }

    private static List<String> tables(JdbcTemplate jdbc, String schema) {
        return jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = ? AND table_name <> 'flyway_schema_history' ORDER BY table_name
                """, String.class, schema);
    }
}
