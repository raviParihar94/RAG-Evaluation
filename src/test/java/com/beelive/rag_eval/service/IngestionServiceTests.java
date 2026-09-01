package com.beelive.rag_eval.service;

import com.beelive.rag_eval.model.IngestionMetadata;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class IngestionServiceTests {

    @Test
    void rejectsNonSelectDatabaseQueries() {
        IngestionService service = new IngestionService(
                mock(JdbcTemplate.class),
                mock(VectorStore.class),
                new SemanticChunkerService(200));
        IngestionMetadata metadata = new IngestionMetadata(
                "tenant", "document", "1", List.of(), null, Instant.now());

        assertThrows(IllegalArgumentException.class,
                () -> service.ingestDatabaseQuery("DELETE FROM documents", "content", metadata));
    }
}