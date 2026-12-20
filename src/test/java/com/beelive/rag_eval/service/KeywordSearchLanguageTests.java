package com.beelive.rag_eval.service;

import com.beelive.rag_eval.TestDatabase;
import com.beelive.rag_eval.model.AccessScope;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class KeywordSearchLanguageTests {

    private final JdbcTemplate jdbc = TestDatabase.freshSchema("it_search_language");

    /** Every test needs its own table, or queries reach the one the application creates in the public schema. */
    @BeforeEach
    void createVectorTable() {
        jdbc.execute("CREATE EXTENSION IF NOT EXISTS vector SCHEMA public");
        jdbc.execute("CREATE TABLE vector_store (id uuid PRIMARY KEY, content text, metadata json, embedding vector(2))");
    }

    @Test
    void matchesWordFormsOfTheConfiguredLanguage() {
        // "employees" in the document, "employee" in the question
        jdbc.update("INSERT INTO vector_store VALUES (gen_random_uuid(), ?, '{}')", "कर्मचारियों को बीस दिन मिलते हैं");

        assertEquals(1, search("hindi", "कर्मचारी"));
        assertEquals(0, search("english", "कर्मचारी"));
    }

    @Test
    void rejectsUnsafeLanguageNames() {
        assertThrows(IllegalArgumentException.class, () -> search("english') --", "word"));
    }

    private int search(String language, String query) {
        EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
        when(embeddingModel.embed(query)).thenReturn(new float[] {1, 0});
        HybridRetrievalService service = new HybridRetrievalService(
                embeddingModel, jdbc, new ObjectMapper(),
                new TransactionTemplate(new JdbcTransactionManager(jdbc.getDataSource())));
        ReflectionTestUtils.setField(service, "textSearchLanguage", language);
        return service.retrieve(query, 5, 0.0, AccessScope.everything()).size();
    }
}
