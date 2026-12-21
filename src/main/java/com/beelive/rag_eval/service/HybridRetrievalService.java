package com.beelive.rag_eval.service;

import org.springframework.transaction.support.TransactionOperations;
import org.springframework.ai.embedding.EmbeddingModel;
import java.util.Collection;
import java.util.Arrays;
import java.sql.SQLException;
import java.sql.ResultSet;
import com.beelive.rag_eval.model.AccessScope;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.document.Document;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class HybridRetrievalService {

    /** Metadata key for the cosine similarity of a vector search result. Keyword-only results have none. */
    static final String SIMILARITY = "similarity";
    private static final int RRF_K = 60;

    private final EmbeddingModel embeddingModel;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final TransactionOperations transactions;

    @Value("${rag.retrieval.text-search-language:english}")
    private String textSearchLanguage = "english";

    public HybridRetrievalService(
            EmbeddingModel embeddingModel,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            TransactionOperations transactions) {
        this.embeddingModel = embeddingModel;
        this.transactions = transactions;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public List<Document> retrieve(String query, int topK, double minSimilarity, AccessScope scope) {
        List<Document> semanticDocuments = semanticSearch(query, topK, minSimilarity, scope);
        List<Document> keywordDocuments = keywordSearch(query, topK, scope);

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
            documentMap.putIfAbsent(doc.getId(), doc);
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

    public List<Document> retrieveByIds(Set<String> documentIds, AccessScope scope) {
        if (documentIds == null || documentIds.isEmpty()) {
            return List.of();
        }

        String placeholders = String.join(",", Collections.nCopies(documentIds.size(), "?"));
        ScopeFilter filter = ScopeFilter.of(scope);
        return jdbcTemplate.query(
                "SELECT id, content, metadata FROM vector_store WHERE id::text IN (" + placeholders + ") AND "
                        + filter.sql(),
                this::toDocument,
                parameters(documentIds, filter.parameters()));
    }

    /**
     * Queries the vector table directly because the filter must run inside the index scan. By default the index
     * returns its nearest rows first and filters afterwards, so a small tenant could get no results at all.
     */
    private List<Document> semanticSearch(String query, int topK, double minSimilarity, AccessScope scope) {
        // Embedded before the transaction starts, so a slow model does not hold a database connection.
        String vector = Arrays.toString(embeddingModel.embed(query));
        ScopeFilter filter = ScopeFilter.of(scope);
        return transactions.execute(status -> {
            jdbcTemplate.execute("SET LOCAL hnsw.iterative_scan = strict_order");
            return jdbcTemplate.query("""
                    SELECT id, content, metadata, 1 - (embedding <=> ?::vector) AS similarity FROM vector_store
                    WHERE (embedding <=> ?::vector) < ? AND %s
                    ORDER BY embedding <=> ?::vector
                    LIMIT ?
                    """.formatted(filter.sql()),
                    (resultSet, rowNumber) -> toDocument(resultSet, rowNumber).mutate()
                            .metadata(SIMILARITY, resultSet.getDouble("similarity")).build(),
                    parameters(List.of(vector, vector, 1.0 - minSimilarity), filter.parameters(), List.of(vector, topK)));
        });
    }

    private Document toDocument(ResultSet resultSet, int rowNumber) throws SQLException {
        return Document.builder()
                .id(resultSet.getString("id"))
                .text(resultSet.getString("content"))
                .metadata(parseMetadata(resultSet.getString("metadata")))
                .build();
    }

    private static Object[] parameters(Collection<?>... parts) {
        return Arrays.stream(parts).flatMap(Collection::stream).toArray();
    }

    /** Chunks without a tenant or a list of permissions match no restricted scope, so incomplete data stays hidden. */
    private record ScopeFilter(String sql, List<Object> parameters) {

        /** Held chunks are hidden from everyone, administrators included, because the risk is the model reading them. */
        private static final String NOT_QUARANTINED = "(metadata::jsonb ->> 'quarantined') IS DISTINCT FROM 'true'";

        static ScopeFilter of(AccessScope scope) {
            if (scope.unrestricted()) {
                return new ScopeFilter(NOT_QUARANTINED, List.of());
            }
            // "??|" is the JDBC spelling of the PostgreSQL operator "?|": does any of these strings exist?
            return new ScopeFilter(NOT_QUARANTINED + """
                     AND (metadata::jsonb ->> 'tenant' = ? AND (metadata::jsonb -> 'permissions' = '[]'::jsonb
                        OR metadata::jsonb -> 'permissions' ??| ?::text[]))""",
                    List.of(scope.tenant(), scope.groups().toArray(String[]::new)));
        }
    }

    /** The name becomes part of the SQL so PostgreSQL can use the matching index. Bind parameters prevent that. */
    static String requireValidLanguage(String language) {
        if (language == null || !language.matches("[a-z_]{1,63}")) {
            throw new IllegalArgumentException("Invalid text search language: " + language);
        }
        return language;
    }

    private List<Document> keywordSearch(String query, int topK, AccessScope scope) {
        if (query == null || query.isBlank()) {
            return List.of();
        }

        ScopeFilter filter = ScopeFilter.of(scope);
        // plainto_tsquery requires every term to match, which natural-language questions rarely satisfy.
        // Match any term instead and let ts_rank_cd order the results.
        return jdbcTemplate.query("""
                SELECT id, content, metadata, ts_rank_cd(
                    to_tsvector('%1$s', content), terms.query
                ) AS keyword_score
                FROM vector_store,
                     (SELECT replace(plainto_tsquery('%1$s', ?)::text, '&', '|')::tsquery AS query) terms
                WHERE to_tsvector('%1$s', content) @@ terms.query AND %2$s
                ORDER BY keyword_score DESC
                LIMIT ?
                """.formatted(requireValidLanguage(textSearchLanguage), filter.sql()),
                this::toDocument,
                parameters(List.of(query), filter.parameters(), List.of(topK)));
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
