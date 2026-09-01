package com.beelive.rag_eval.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class HybridRetrievalServiceTests {

    @Test
    void returnsFusedSemanticResultsWhenQueryHasNoKeywordSearchValue() {
        VectorStore vectorStore = mock(VectorStore.class);
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        Document first = Document.builder().id("one").text("first").score(0.9).build();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(first));

        HybridRetrievalService service = new HybridRetrievalService(
                vectorStore, jdbcTemplate, new ObjectMapper());

        List<Document> results = service.retrieve("", 4, 0.0);

        assertEquals(List.of("one"), results.stream().map(Document::getId).toList());
        verifyNoInteractions(jdbcTemplate);
    }
}
