package com.beelive.rag_eval.service;

import com.beelive.rag_eval.TestDatabase;
import com.beelive.rag_eval.model.IngestionMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class DatabaseIngestionTransactionTests {

    @Test
    void keepsThePreviousVersionWhenReindexingFails() {
        JdbcTemplate jdbc = TestDatabase.freshSchema("it_ingestion_transaction");
        jdbc.execute("CREATE TABLE vector_store (id uuid PRIMARY KEY, content text)");
        VectorStore vectorStore = mock(VectorStore.class);
        IngestionService service = new IngestionService(jdbc, vectorStore, new SemanticChunkerService(200));
        service.setTransactionManager(new JdbcTransactionManager(jdbc.getDataSource()));
        service.initializeRegistry();
        service.ingestDatabaseQuery("SELECT 'first' AS content", "content", metadata("1"));

        doThrow(new IllegalStateException("embedding failed")).when(vectorStore).add(anyList());
        assertThrows(IllegalStateException.class, () -> service.ingestDatabaseQuery(
                "SELECT 'second' AS content", "content", metadata("2")));

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM rag_ingested_chunks", Integer.class));
        assertEquals("1", jdbc.queryForObject("SELECT version FROM rag_ingested_documents", String.class));
    }

    private static IngestionMetadata metadata(String version) {
        return new IngestionMetadata("tenant", "document", version, List.of(), null, Instant.now());
    }
}
