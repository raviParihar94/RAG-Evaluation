package com.beelive.rag_eval.service;

import com.beelive.rag_eval.TestDatabase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class KeywordSearchLanguageTests {

    private final JdbcTemplate jdbc = TestDatabase.freshSchema("it_search_language");

    @Test
    void matchesWordFormsOfTheConfiguredLanguage() {
        jdbc.execute("CREATE TABLE vector_store (id uuid PRIMARY KEY, content text, metadata json)");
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
        HybridRetrievalService service = new HybridRetrievalService(mock(VectorStore.class), jdbc, new ObjectMapper());
        ReflectionTestUtils.setField(service, "textSearchLanguage", language);
        return service.retrieve(query, 5, 0.0).size();
    }
}
