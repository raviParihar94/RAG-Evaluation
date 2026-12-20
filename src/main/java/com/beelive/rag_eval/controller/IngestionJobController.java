package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.model.IngestionJob;
import com.beelive.rag_eval.model.IngestionMetadata;
import com.beelive.rag_eval.service.IngestionJobService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/documents/jobs")
public class IngestionJobController {

    private final IngestionJobService jobService;

    public IngestionJobController(IngestionJobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<IngestionJob> submit(
            @RequestParam("file") MultipartFile file,
            @RequestParam("tenant") @NotBlank @Size(max = 255) String tenant,
            @RequestParam("documentId") @NotBlank @Size(max = 255) String documentId,
            @RequestParam("version") @NotBlank @Size(max = 255) String version,
            @RequestParam(value = "permissions", required = false) List<String> permissions,
            @RequestParam(value = "sourceUrl", required = false) String sourceUrl) throws IOException {
        IngestionMetadata metadata = new IngestionMetadata(
                tenant, documentId, version, permissions, sourceUrl, Instant.now());
        return ResponseEntity.accepted().body(
                jobService.submit(file.getBytes(), file.getOriginalFilename(), file.getContentType(), metadata));
    }

    @GetMapping("/{jobId}")
    public IngestionJob status(@PathVariable UUID jobId) {
        return jobService.find(jobId);
    }
}
