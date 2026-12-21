package com.beelive.rag_eval.service;

import com.beelive.rag_eval.TestDatabase;
import com.beelive.rag_eval.model.IngestionJob;
import com.beelive.rag_eval.model.IngestionMetadata;
import com.beelive.rag_eval.model.IngestionResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class IngestionJobServiceTests {

    private final JdbcTemplate jdbc = TestDatabase.freshSchema("it_ingestion_jobs");
    private final DocumentParserService parser = mock(DocumentParserService.class);
    private final IngestionService ingestion = mock(IngestionService.class);
    private final IngestionJobService jobs = new IngestionJobService(jdbc, parser, ingestion);
    private final IngestionMetadata metadata =
            new IngestionMetadata("tenant", "guide", "1", List.of(), null, Instant.now());

    @BeforeEach
    void start() {
        jobs.failInterruptedJobs();
    }

    @AfterEach
    void stop() throws InterruptedException {
        jobs.stop();
    }

    @Test
    void returnsBeforeIndexingFinishes() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        when(parser.parse(any(), any(), any())).thenReturn("text");
        when(ingestion.ingest(eq("text"), any())).thenAnswer(invocation -> {
            release.await();
            return new IngestionResult("tenant", "guide", "1", 3, true);
        });

        IngestionJob submitted = jobs.submit(new byte[] {1}, "a.txt", "text/plain", metadata);
        assertFalse(List.of("SUCCEEDED", "FAILED").contains(submitted.status()));
        release.countDown();

        IngestionJob finished = waitFor(submitted.id());
        assertEquals(new IngestionJob(submitted.id(), "guide", "SUCCEEDED", 3, true, 0, null), finished);
    }

    @Test
    void reportsFailuresWithoutInternalDetails() throws Exception {
        when(parser.parse(any(), any(), any())).thenThrow(new IllegalStateException("SQL secret"));

        IngestionJob finished = waitFor(jobs.submit(new byte[] {1}, "a.txt", "text/plain", metadata).id());

        assertEquals("FAILED", finished.status());
        assertFalse(finished.error().contains("secret"));
    }

    @Test
    void failsUnfinishedJobsAfterARestart() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO ingestion_jobs (id, document_id, status) VALUES (?, 'guide', 'RUNNING')", id);

        jobs.failInterruptedJobs();

        assertEquals("FAILED", jobs.find(id).status());
        assertThrows(NoSuchElementException.class, () -> jobs.find(UUID.randomUUID()));
    }

    private IngestionJob waitFor(UUID id) throws InterruptedException {
        long deadline = System.nanoTime() + 10_000_000_000L;
        IngestionJob job = jobs.find(id);
        while (List.of("QUEUED", "RUNNING").contains(job.status()) && System.nanoTime() < deadline) {
            Thread.sleep(20);
            job = jobs.find(id);
        }
        return job;
    }
}
