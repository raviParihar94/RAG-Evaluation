package com.beelive.rag_eval.service;

import com.beelive.rag_eval.TestDatabase;
import com.beelive.rag_eval.model.IngestionMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class DatabaseIngestionLimitTests {

    private final IngestionService service = new IngestionService(
            TestDatabase.freshSchema("it_query_limits"), mock(VectorStore.class), new SemanticChunkerService(200));
    private final IngestionMetadata metadata =
            new IngestionMetadata("tenant", "document", "1", List.of(), null, Instant.now());

    @Test
    void rejectsQueriesThatReturnTooManyRows() {
        ReflectionTestUtils.setField(service, "maxRows", 5);

        String message = assertThrows(IllegalArgumentException.class, () -> service.ingestDatabaseQuery(
                "SELECT g::text AS content FROM generate_series(1, 6) g", "content", metadata)).getMessage();

        assertTrue(message.contains("more than 5 rows"), message);
    }

    @Test
    void stopsSlowQueries() {
        ReflectionTestUtils.setField(service, "queryTimeoutSeconds", 1);

        String message = assertThrows(IllegalArgumentException.class, () -> service.ingestDatabaseQuery(
                "SELECT pg_sleep(20)::text AS content", "content", metadata)).getMessage();

        assertTrue(message.contains("longer than 1 seconds"), message);
    }
}
