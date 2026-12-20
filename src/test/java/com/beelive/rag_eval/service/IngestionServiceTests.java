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

    @Test
    void stopsReindexingWhenOldVectorsCannotBeDeleted() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        VectorStore vectorStore = mock(VectorStore.class);
        org.mockito.Mockito.when(jdbcTemplate.queryForList(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(String.class), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any())).thenReturn(List.of(java.util.UUID.randomUUID().toString()));
        org.mockito.Mockito.doThrow(new IllegalStateException("delete failed"))
                .when(vectorStore).delete(org.mockito.ArgumentMatchers.anyList());
        IngestionService service = new IngestionService(jdbcTemplate, vectorStore, new SemanticChunkerService(200));

        assertThrows(IllegalStateException.class, () -> service.ingest("new text", new IngestionMetadata(
                "tenant", "document", "2", List.of(), null, Instant.now())));

        org.mockito.Mockito.verify(vectorStore, org.mockito.Mockito.never())
                .add(org.mockito.ArgumentMatchers.anyList());
    }
}
