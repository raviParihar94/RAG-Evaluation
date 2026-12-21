package com.beelive.rag_eval.service;

import com.beelive.rag_eval.TestDatabase;
import com.beelive.rag_eval.model.AccessScope;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class RetrievalAccessTests {

    private static final String SEMANTIC_ONLY = "zzz";
    private static final String KEYWORD = "salary";

    private final JdbcTemplate jdbc = TestDatabase.freshSchema("it_retrieval_access");
    private final EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
    private final HybridRetrievalService retrieval = new HybridRetrievalService(
            embeddingModel, jdbc, new ObjectMapper(),
            new TransactionTemplate(new JdbcTransactionManager(jdbc.getDataSource())));

    @BeforeEach
    void createVectorTable() {
        jdbc.execute("CREATE EXTENSION IF NOT EXISTS vector SCHEMA public");
        jdbc.execute("""
                CREATE TABLE vector_store (
                    id uuid DEFAULT gen_random_uuid() PRIMARY KEY, content text, metadata json, embedding vector(3))
                """);
        jdbc.execute("CREATE INDEX ON vector_store USING hnsw (embedding vector_cosine_ops)");
        when(embeddingModel.embed(anyString())).thenReturn(new float[] {1, 0, 0});
    }

    @Test
    void everySearchPathReturnsOnlyReadableChunks() {
        add("acme everyone salary", "{\"tenant\":\"acme\",\"permissions\":[]}");
        add("acme hr salary", "{\"tenant\":\"acme\",\"permissions\":[\"hr\",\"board\"]}");
        add("globex everyone salary", "{\"tenant\":\"globex\",\"permissions\":[]}");
        add("globex hr salary", "{\"tenant\":\"globex\",\"permissions\":[\"hr\"]}");
        add("no tenant salary", "{\"permissions\":[]}");
        add("no permissions salary", "{\"tenant\":\"acme\"}");
        add("invalid permissions salary", "{\"tenant\":\"acme\",\"permissions\":7}");

        assertVisible(AccessScope.of("acme", List.of()), "acme everyone salary");
        assertVisible(AccessScope.of("acme", List.of("sales")), "acme everyone salary");
        assertVisible(AccessScope.of("acme", List.of("sales", "hr")), "acme everyone salary", "acme hr salary");
        assertVisible(AccessScope.of("globex", List.of("board")), "globex everyone salary");
        assertVisible(AccessScope.of("' OR TRUE --", List.of("hr")));
        assertEquals(7, retrieval.retrieve(KEYWORD, 20, 0.0, AccessScope.everything()).size());
    }

    @Test
    void hidesHeldChunksFromEveryoneUntilApproved() {
        add("acme open salary", "{\"tenant\":\"acme\",\"permissions\":[]}");
        add("acme held salary", "{\"tenant\":\"acme\",\"permissions\":[],\"quarantined\":true}");
        add("acme approved salary", "{\"tenant\":\"acme\",\"permissions\":[],\"quarantined\":false}");
        IngestionService ingestion = new IngestionService(jdbc, mock(org.springframework.ai.vectorstore.VectorStore.class),
                new SemanticChunkerService(200));

        for (AccessScope scope : List.of(AccessScope.everything(), AccessScope.of("acme", List.of()))) {
            assertVisible(scope, "acme open salary", "acme approved salary");
        }
        var held = ingestion.quarantinedChunks();
        assertEquals(List.of("acme held salary"), held.stream().map(chunk -> chunk.excerpt()).toList());

        ingestion.approveChunk(held.get(0).chunkId(), "admin");

        assertVisible(AccessScope.of("acme", List.of()), "acme open salary", "acme held salary", "acme approved salary");
        assertEquals(List.of(), ingestion.quarantinedChunks());
        org.junit.jupiter.api.Assertions.assertThrows(java.util.NoSuchElementException.class,
                () -> ingestion.approveChunk(held.get(0).chunkId(), "admin"));
    }

    /** The other tenant's chunks are all closer to the question than the user's only chunk. */
    @Test
    void findsChunksOfASmallTenantAmongManyOthers() {
        jdbc.update("""
                INSERT INTO vector_store (content, metadata, embedding)
                SELECT 'other ' || n, '{"tenant":"globex","permissions":[]}',
                    ('[1,' || n / 100000.0 || ',0]')::vector FROM generate_series(1, 5000) n
                """);
        jdbc.update("""
                INSERT INTO vector_store (content, metadata, embedding)
                VALUES ('mine', '{"tenant":"acme","permissions":[]}', '[1,0.5,0]')
                """);
        jdbc.execute("ANALYZE vector_store");
        // PostgreSQL may skip the index for a table this small, and then this test would prove nothing.
        Properties indexOnly = new Properties();
        indexOnly.setProperty("options", "-c enable_seqscan=off");
        ((DriverManagerDataSource) jdbc.getDataSource()).setConnectionProperties(indexOnly);

        List<Document> found = retrieval.retrieve(SEMANTIC_ONLY, 8, 0.0, AccessScope.of("acme", List.of()));

        assertEquals(List.of("mine"), found.stream().map(Document::getText).toList());
    }

    private void assertVisible(AccessScope scope, String... expected) {
        Set<String> everyId = new HashSet<>(jdbc.queryForList("SELECT id::text FROM vector_store", String.class));
        assertEquals(Set.of(expected), texts(retrieval.retrieve(SEMANTIC_ONLY, 20, 0.0, scope)), "semantic");
        // A similarity above 1 is impossible, so only keyword matches remain.
        assertEquals(Set.of(expected), texts(retrieval.retrieve(KEYWORD, 20, 1.5, scope)), "keyword");
        assertEquals(Set.of(expected), texts(retrieval.retrieveByIds(everyId, scope)), "by ID");
    }

    private static Set<String> texts(List<Document> documents) {
        return documents.stream().map(Document::getText).collect(Collectors.toSet());
    }

    private void add(String content, String metadata) {
        jdbc.update("INSERT INTO vector_store (content, metadata, embedding) VALUES (?, ?::json, '[1,0.1,0]')",
                content, metadata);
    }
}
