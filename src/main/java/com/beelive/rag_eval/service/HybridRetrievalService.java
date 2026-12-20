package com.beelive.rag_eval.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class HybridRetrievalService {

    private static final int RRF_K = 60;

    private final VectorStore vectorStore;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @Value("${rag.retrieval.text-search-language:english}")
    private String textSearchLanguage = "english";

    public HybridRetrievalService(
            VectorStore vectorStore,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper) {
        this.vectorStore = vectorStore;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public List<Document> retrieve(String query, int topK, double minSimilarity) {
        List<Document> semanticDocuments = vectorStore.similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(topK)
                .similarityThreshold(minSimilarity)
                .build());

        List<Document> keywordDocuments = keywordSearch(query, topK);

        // Track RRF scores across both retrieval channels
        Map<String, Document> documentMap = new HashMap<>();
        Map<String, Double> rrfScores = new HashMap<>();

        // Process Semantic Ranks
        for (int rank = 0; rank < semanticDocuments.size(); rank++) {
            Document doc = semanticDocuments.get(rank);
            documentMap.put(doc.getId(), doc);
            rrfScores.put(doc.getId(), rrfScores.getOrDefault(doc.getId(), 0.0) + (1.0 / (RRF_K + rank + 1)));
        }

        // Process Keyword Ranks
        for (int rank = 0; rank < keywordDocuments.size(); rank++) {
            Document doc = keywordDocuments.get(rank);
            documentMap.put(doc.getId(), doc);
            rrfScores.put(doc.getId(), rrfScores.getOrDefault(doc.getId(), 0.0) + (1.0 / (RRF_K + rank + 1)));
        }

        // Sort documents by fused RRF score
        return rrfScores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .map(entry -> {
                    Document doc = documentMap.get(entry.getKey());
                    return doc.mutate().score(entry.getValue()).build();
                })
                .limit(topK)
                .toList();
    }

    public List<Document> retrieveByIds(Set<String> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) {
            return List.of();
        }

        String placeholders = String.join(",", Collections.nCopies(documentIds.size(), "?"));
        return jdbcTemplate.query(
                "SELECT id, content, metadata FROM vector_store WHERE id::text IN (" + placeholders + ")",
                (resultSet, rowNumber) -> Document.builder()
                        .id(resultSet.getString("id"))
                        .text(resultSet.getString("content"))
                        .metadata(parseMetadata(resultSet.getString("metadata")))
                        .build(),
                documentIds.toArray());
    }

    /** The name becomes part of the SQL so PostgreSQL can use the matching index. Bind parameters prevent that. */
    static String requireValidLanguage(String language) {
        if (language == null || !language.matches("[a-z_]{1,63}")) {
            throw new IllegalArgumentException("Invalid text search language: " + language);
        }
        return language;
    }

    private List<Document> keywordSearch(String query, int topK) {
        if (query == null || query.isBlank()) {
            return List.of();
        }

        // plainto_tsquery requires every term to match, which natural-language questions rarely satisfy.
        // Match any term instead and let ts_rank_cd order the results.
        return jdbcTemplate.query("""
                SELECT id, content, metadata, ts_rank_cd(
                    to_tsvector('%1$s', content), terms.query
                ) AS keyword_score
                FROM vector_store,
                     (SELECT replace(plainto_tsquery('%1$s', ?)::text, '&', '|')::tsquery AS query) terms
                WHERE to_tsvector('%1$s', content) @@ terms.query
                ORDER BY keyword_score DESC
                LIMIT ?
                """.formatted(requireValidLanguage(textSearchLanguage)), (resultSet, rowNumber) -> {
            Map<String, Object> metadata = parseMetadata(resultSet.getString("metadata"));
            return Document.builder()
                    .id(resultSet.getString("id"))
                    .text(resultSet.getString("content"))
                    .metadata(metadata)
                    .build();
        }, query, topK);
    }

    private Map<String, Object> parseMetadata(String metadataJson) {
        if (metadataJson == null || metadataJson.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(metadataJson, new TypeReference<>() {});
        } catch (Exception exception) {
            return Map.of();
        }
    }
}