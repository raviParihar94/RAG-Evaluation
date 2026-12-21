package com.beelive.rag_eval.service;

import io.micrometer.core.instrument.Metrics;
import com.beelive.rag_eval.model.QuarantinedChunk;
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

    /** Chunk metadata keys. Search skips chunks whose QUARANTINED value is true. */
    public static final String QUARANTINED = "quarantined";
    public static final String INJECTION_SUSPECTED = "injectionSuspected";

    private final JdbcTemplate jdbcTemplate;
    private final VectorStore vectorStore;
    private final SemanticChunkerService chunker;
    private TransactionOperations transactions = TransactionOperations.withoutTransaction();
    private InjectionDetector injectionDetector;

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

    @Autowired(required = false)
    void setInjectionDetector(InjectionDetector injectionDetector) {
        this.injectionDetector = injectionDetector;
    }

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /** Not a Flyway migration: Spring AI creates vector_store after migrations run, and the language is configurable. */
    @PostConstruct
    void initializeSearchIndex() {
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

    /**
     * Checks the chunks for injected instructions first, outside the transaction, because the check calls a model
     * and can take minutes for a large document. The stored data then changes in one transaction.
     */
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
        List<Boolean> suspicious = chunks.stream()
                .map(chunk -> injectionDetector != null
                        && Metrics.timer("rag.injection.check").record(() -> injectionDetector.isSuspicious(chunk)))
                .toList();
        boolean quarantine = injectionDetector != null && injectionDetector.mode() == InjectionDetector.Mode.QUARANTINE;
        return transactions.execute(status -> store(metadata, contentHash, chunks, suspicious, quarantine));
    }

    private IngestionResult store(
            IngestionMetadata metadata,
            String contentHash,
            List<String> chunks,
            List<Boolean> suspicious,
            boolean quarantine) {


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
            documentMetadata.put(INJECTION_SUSPECTED, suspicious.get(index));
            documentMetadata.put(QUARANTINED, quarantine && suspicious.get(index));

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
        int quarantined = quarantine ? (int) suspicious.stream().filter(Boolean::booleanValue).count() : 0;
        Metrics.counter("rag.ingestion.chunks", "result", "stored").increment(chunks.size() - quarantined);
        Metrics.counter("rag.ingestion.chunks", "result", "quarantined").increment(quarantined);
        return new IngestionResult(
                metadata.tenant(), metadata.documentId(), metadata.version(), chunks.size(), true, quarantined);
    }

    public List<QuarantinedChunk> quarantinedChunks() {
        return jdbcTemplate.query("""
                SELECT id::text, metadata::jsonb ->> 'tenant' AS tenant, metadata::jsonb ->> 'documentId' AS document_id,
                    metadata::jsonb ->> 'version' AS version, left(content, 300) AS excerpt
                FROM vector_store WHERE metadata::jsonb ->> 'quarantined' = 'true'
                ORDER BY tenant, document_id, id
                """, (resultSet, rowNumber) -> new QuarantinedChunk(resultSet.getString("id"), resultSet.getString("tenant"),
                resultSet.getString("document_id"), resultSet.getString("version"), resultSet.getString("excerpt")));
    }

    /** Makes a held chunk searchable again. The administrator's name is kept with the chunk. */
    public void approveChunk(String chunkId, String administrator) {
        int updated = jdbcTemplate.update("""
                UPDATE vector_store
                SET metadata = (metadata::jsonb || jsonb_build_object('quarantined', false, 'approvedBy', ?::text))::json
                WHERE id::text = ? AND metadata::jsonb ->> 'quarantined' = 'true'
                """, administrator, chunkId);
        if (updated == 0) {
            throw new NoSuchElementException("No held chunk with this ID");
        }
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
        // ingest() opens its own transaction after the injection check.
        return ingest(text, metadata);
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
