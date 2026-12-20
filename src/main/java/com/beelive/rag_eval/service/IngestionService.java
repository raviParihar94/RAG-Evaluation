package com.beelive.rag_eval.service;

import com.beelive.rag_eval.model.IngestionMetadata;
import com.beelive.rag_eval.model.IngestionResult;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class IngestionService {

    private final JdbcTemplate jdbcTemplate;
    private final VectorStore vectorStore;
    private final SemanticChunkerService chunker;
    private TransactionOperations transactions = TransactionOperations.withoutTransaction();

    @Value("${rag.ingestion.database.query-timeout-seconds:30}")
    private int queryTimeoutSeconds = 30;

    @Value("${rag.ingestion.database.max-rows:10000}")
    private int maxRows = 10_000;

    @Value("${rag.retrieval.text-search-language:english}")
    private String textSearchLanguage = "english";

    public IngestionService(
            JdbcTemplate jdbcTemplate,
            VectorStore vectorStore,
            SemanticChunkerService chunker) {
        this.jdbcTemplate = jdbcTemplate;
        this.vectorStore = vectorStore;
        this.chunker = chunker;
    }

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @PostConstruct
    void initializeRegistry() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS rag_ingested_documents (
                    tenant VARCHAR(255) NOT NULL,
                    document_id VARCHAR(255) NOT NULL,
                    version VARCHAR(255) NOT NULL,
                    content_hash VARCHAR(64) NOT NULL,
                    updated_at TIMESTAMPTZ NOT NULL,
                    PRIMARY KEY (tenant, document_id)
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS rag_ingested_chunks (
                    tenant VARCHAR(255) NOT NULL,
                    document_id VARCHAR(255) NOT NULL,
                    chunk_id VARCHAR(255) NOT NULL,
                    PRIMARY KEY (tenant, document_id, chunk_id)
                )
                """);
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS vector_store_content_%1$s_fts_idx
                ON vector_store USING gin (to_tsvector('%1$s', content))
                """.formatted(HybridRetrievalService.requireValidLanguage(textSearchLanguage)));
        // The previous index used the 'simple' configuration, which keyword search never queries.
        jdbcTemplate.execute("DROP INDEX IF EXISTS vector_store_content_fts_idx");
    }

    /**
     * Ingests a PDF file Resource. Extracts raw text from PDF pages
     * and forwards it to the main ingestion pipeline.
     */
    @Transactional
    public IngestionResult ingest(Resource resource, IngestionMetadata metadata) {
        PdfDocumentReaderConfig config = PdfDocumentReaderConfig.builder().build();
        PagePdfDocumentReader pdfReader = new PagePdfDocumentReader(resource, config);
        List<Document> pdfPages = pdfReader.get();

        String extractedText = pdfPages.stream()
                .map(Document::getText)
                .filter(text -> text != null && !text.isBlank())
                .collect(Collectors.joining("\n\n"));

        return ingest(extractedText, metadata);
    }

    @Transactional
    public IngestionResult ingest(String text, IngestionMetadata metadata) {
        String contentHash = sha256(text);
        ExistingDocument existing = findExisting(metadata.tenant(), metadata.documentId());
        if (existing != null
                && existing.contentHash().equals(contentHash)
                && existing.version().equals(metadata.version())) {
            int chunkCount = countChunks(metadata.tenant(), metadata.documentId());
            return new IngestionResult(metadata.tenant(), metadata.documentId(), metadata.version(), chunkCount, false);
        }

        List<String> chunks = chunker.chunk(text);


        // Safely delete previous vector entries using valid UUID formats
        List<String> rawPreviousChunkIds = findChunkIds(metadata.tenant(), metadata.documentId());


        if (!rawPreviousChunkIds.isEmpty()) {
            List<String> safePreviousUuids = rawPreviousChunkIds.stream()
                    .map(id -> {
                        try {
                            UUID.fromString(id);
                            return id;
                        } catch (IllegalArgumentException e) {
                            return UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)).toString();
                        }
                    })
                    .collect(Collectors.toList());
            vectorStore.delete(safePreviousUuids);
            jdbcTemplate.update("DELETE FROM rag_ingested_chunks WHERE tenant = ? AND document_id = ?",
                    metadata.tenant(), metadata.documentId());
        }

        List<Document> documents = new ArrayList<>();
        List<String> chunkIds = new ArrayList<>();

        for (int index = 0; index < chunks.size(); index++) {
            String rawSeed = metadata.tenant() + ":" + metadata.documentId() + ":" + contentHash + ":" + index;
            String uuidChunkId = UUID.nameUUIDFromBytes(rawSeed.getBytes(StandardCharsets.UTF_8)).toString();
            chunkIds.add(uuidChunkId);

            Map<String, Object> documentMetadata = new HashMap<>();
            documentMetadata.put("tenant", metadata.tenant());
            documentMetadata.put("documentId", metadata.documentId());
            documentMetadata.put("version", metadata.version());
            documentMetadata.put("permissions", metadata.permissions());
            documentMetadata.put("sourceUrl", metadata.sourceUrl() == null ? "" : metadata.sourceUrl());
            documentMetadata.put("timestamp", metadata.timestamp().toString());
            documentMetadata.put("contentHash", contentHash);
            documentMetadata.put("chunkIndex", index);

            documents.add(new Document(uuidChunkId, chunks.get(index), documentMetadata));
        }

        if (!documents.isEmpty()) {
            vectorStore.add(documents);
        }
        for (String chunkId : chunkIds) {
            jdbcTemplate.update("INSERT INTO rag_ingested_chunks (tenant, document_id, chunk_id) VALUES (?, ?, ?)",
                    metadata.tenant(), metadata.documentId(), chunkId);
        }
        jdbcTemplate.update("""
    INSERT INTO rag_ingested_documents (tenant, document_id, version, content_hash, updated_at)
    VALUES (?, ?, ?, ?, ?)
    ON CONFLICT (tenant, document_id) DO UPDATE SET
        version = EXCLUDED.version,
        content_hash = EXCLUDED.content_hash,
        updated_at = EXCLUDED.updated_at
    """,
                metadata.tenant(),
                metadata.documentId(),
                metadata.version(),
                contentHash,
                java.sql.Timestamp.from(metadata.timestamp())
        );
        return new IngestionResult(metadata.tenant(), metadata.documentId(), metadata.version(), chunks.size(), true);
    }



    public IngestionResult ingestDatabaseQuery(String query, String contentColumn, IngestionMetadata metadata) {
        validateSingleSelectStatement(query);

        List<Map<String, Object>> rows = readRows(query);
        if (rows.size() > maxRows) {
            throw new IllegalArgumentException("Query returned more than " + maxRows + " rows. Add a filter or LIMIT.");
        }

        String text = rows.stream()
                .map(row -> row.get(contentColumn))
                .filter(value -> value != null)
                .map(Object::toString)
                .collect(Collectors.joining("\n\n"));
        // Calling ingest() on this object skips its @Transactional proxy, so open the transaction here.
        return transactions.execute(status -> ingest(text, metadata));
    }

    private List<Map<String, Object>> readRows(String query) {
        try {
            return jdbcTemplate.execute((ConnectionCallback<List<Map<String, Object>>>) connection -> {
                boolean previousReadOnly = connection.isReadOnly();
                connection.setReadOnly(true);
                try (Statement statement = connection.createStatement()) {
                    statement.setQueryTimeout(queryTimeoutSeconds);
                    // One extra row shows that the limit was exceeded.
                    statement.setMaxRows(maxRows + 1);
                    try (ResultSet resultSet = statement.executeQuery(query)) {
                        return extractRows(resultSet);
                    }
                }
                finally {
                    connection.setReadOnly(previousReadOnly);
                }
            });
        }
        catch (QueryTimeoutException exception) {
            throw new IllegalArgumentException("Query took longer than " + queryTimeoutSeconds + " seconds", exception);
        }
    }

    @Transactional
    public void deleteDocument(String tenant, String documentId) {
        if (findExisting(tenant, documentId) == null) {
            throw new NoSuchElementException("Document was not found");
        }
        List<String> chunkIds = findChunkIds(tenant, documentId);
        if (!chunkIds.isEmpty()) {
            vectorStore.delete(chunkIds);
        }
        jdbcTemplate.update("DELETE FROM rag_ingested_chunks WHERE tenant = ? AND document_id = ?", tenant, documentId);
        jdbcTemplate.update("DELETE FROM rag_ingested_documents WHERE tenant = ? AND document_id = ?", tenant, documentId);
    }

    private void validateSingleSelectStatement(String query) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Query must not be empty");
        }
        String normalized = query.strip();
        if (!normalized.toLowerCase(Locale.ROOT).startsWith("select")) {
            throw new IllegalArgumentException("Database ingestion accepts SELECT queries only");
        }
        String withoutTrailingSemicolon = normalized.endsWith(";")
                ? normalized.substring(0, normalized.length() - 1)
                : normalized;
        if (withoutTrailingSemicolon.contains(";")) {
            throw new IllegalArgumentException("Database ingestion does not allow multiple statements");
        }
    }

    private List<Map<String, Object>> extractRows(ResultSet resultSet) throws java.sql.SQLException {
        ResultSetMetaData metadata = resultSet.getMetaData();
        List<Map<String, Object>> rows = new ArrayList<>();
        while (resultSet.next()) {
            Map<String, Object> row = new HashMap<>();
            for (int column = 1; column <= metadata.getColumnCount(); column++) {
                row.put(metadata.getColumnLabel(column), resultSet.getObject(column));
            }
            rows.add(row);
        }
        return rows;
    }

    private ExistingDocument findExisting(String tenant, String documentId) {
        List<ExistingDocument> records = jdbcTemplate.query(
                "SELECT version, content_hash FROM rag_ingested_documents WHERE tenant = ? AND document_id = ?",
                (resultSet, rowNumber) -> new ExistingDocument(resultSet.getString("version"), resultSet.getString("content_hash")),
                tenant, documentId);
        return records.isEmpty() ? null : records.get(0);
    }

    private List<String> findChunkIds(String tenant, String documentId) {
        return jdbcTemplate.queryForList(
                "SELECT chunk_id FROM rag_ingested_chunks WHERE tenant = ? AND document_id = ?",
                String.class, tenant, documentId);
    }

    private int countChunks(String tenant, String documentId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM rag_ingested_chunks WHERE tenant = ? AND document_id = ?",
                Integer.class, tenant, documentId);
        return count == null ? 0 : count;
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hash = new StringBuilder(digest.length * 2);
            for (byte current : digest) {
                hash.append(String.format("%02x", current));
            }
            return hash.toString();
        }
        catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private record ExistingDocument(String version, String contentHash) {
    }
}