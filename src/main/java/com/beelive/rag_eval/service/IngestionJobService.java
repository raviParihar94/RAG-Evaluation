package com.beelive.rag_eval.service;

import io.micrometer.core.instrument.Metrics;
import com.beelive.rag_eval.model.IngestionJob;
import com.beelive.rag_eval.model.IngestionMetadata;
import com.beelive.rag_eval.model.IngestionResult;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Indexes uploads in the background. One worker keeps uploads of the same document in order and protects the
 * embedding model from overload. Waiting files are held in memory, so a restart fails unfinished jobs.
 */
@Service
public class IngestionJobService {

    private static final Logger log = LoggerFactory.getLogger(IngestionJobService.class);
    private static final int MAX_WAITING = 10;

    private final JdbcTemplate jdbcTemplate;
    private final DocumentParserService parserService;
    private final IngestionService ingestionService;
    private final ExecutorService worker = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(MAX_WAITING));

    static {
        for (String status : List.of("succeeded", "failed", "rejected")) {
            Metrics.counter("rag.ingestion.jobs", "status", status);
        }
    }

    public IngestionJobService(
            JdbcTemplate jdbcTemplate,
            DocumentParserService parserService,
            IngestionService ingestionService) {
        this.jdbcTemplate = jdbcTemplate;
        this.parserService = parserService;
        this.ingestionService = ingestionService;
    }

    @PostConstruct
    void failInterruptedJobs() {
        jdbcTemplate.update("""
                UPDATE ingestion_jobs SET status = 'FAILED', error = 'The application restarted. Upload the file again.'
                WHERE status IN ('QUEUED', 'RUNNING')
                """);
    }

    public IngestionJob submit(byte[] content, String filename, String contentType, IngestionMetadata metadata) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO ingestion_jobs (id, document_id, status) VALUES (?, ?, 'QUEUED')",
                id, metadata.documentId());
        try {
            worker.execute(() -> run(id, content, filename, contentType, metadata));
        } catch (RejectedExecutionException exception) {
            fail(id, "Too many uploads are waiting. Try again later.");
            Metrics.counter("rag.ingestion.jobs", "status", "rejected").increment();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Too many uploads are waiting. Try again later.", exception);
        }
        return find(id);
    }

    public IngestionJob find(UUID id) {
        List<IngestionJob> jobs = jdbcTemplate.query(
                "SELECT id, document_id, status, chunk_count, reindexed, quarantined_chunks, error FROM ingestion_jobs WHERE id = ?",
                (resultSet, rowNumber) -> new IngestionJob(
                        resultSet.getObject("id", UUID.class),
                        resultSet.getString("document_id"),
                        resultSet.getString("status"),
                        resultSet.getObject("chunk_count", Integer.class),
                        resultSet.getObject("reindexed", Boolean.class),
                        resultSet.getObject("quarantined_chunks", Integer.class),
                        resultSet.getString("error")),
                id);
        if (jobs.isEmpty()) {
            throw new NoSuchElementException("Ingestion job was not found");
        }
        return jobs.get(0);
    }

    private void run(UUID id, byte[] content, String filename, String contentType, IngestionMetadata metadata) {
        try {
            jdbcTemplate.update("UPDATE ingestion_jobs SET status = 'RUNNING' WHERE id = ?", id);
            IngestionResult result = ingestionService.ingest(
                    parserService.parse(content, filename, contentType), metadata);
            jdbcTemplate.update(
                    """
                    UPDATE ingestion_jobs SET status = 'SUCCEEDED', chunk_count = ?, reindexed = ?, quarantined_chunks = ?
                    WHERE id = ?
                    """, result.chunkCount(), result.reindexed(), result.quarantinedChunks(), id);
            Metrics.counter("rag.ingestion.jobs", "status", "succeeded").increment();
        } catch (RuntimeException exception) {
            log.error("Ingestion job {} failed", id, exception);
            Metrics.counter("rag.ingestion.jobs", "status", "failed").increment();
            fail(id, "The document could not be indexed. Job: " + id);
        }
    }

    private void fail(UUID id, String error) {
        jdbcTemplate.update("UPDATE ingestion_jobs SET status = 'FAILED', error = ? WHERE id = ?", error, id);
    }

    @PreDestroy
    void stop() throws InterruptedException {
        worker.shutdown();
        if (!worker.awaitTermination(20, TimeUnit.SECONDS)) {
            worker.shutdownNow();
        }
    }
}
