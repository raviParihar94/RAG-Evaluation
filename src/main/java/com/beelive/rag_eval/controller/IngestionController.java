package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.model.DatabaseIngestionRequest;
import com.beelive.rag_eval.model.TextIngestionRequest;
import com.beelive.rag_eval.model.IngestionMetadata;
import com.beelive.rag_eval.model.IngestionResult;
import com.beelive.rag_eval.service.DocumentParserService;
import com.beelive.rag_eval.service.IngestionService;
import org.springframework.http.MediaType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/documents")
public class IngestionController {

    private final DocumentParserService parserService;
    private final IngestionService ingestionService;

    public IngestionController(DocumentParserService parserService, IngestionService ingestionService) {
        this.parserService = parserService;
        this.ingestionService = ingestionService;
    }

    @PostMapping(value = "/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<IngestionResult> ingestFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam("tenant") @NotBlank @Size(max = 255) String tenant,
            @RequestParam("documentId") @NotBlank @Size(max = 255) String documentId,
            @RequestParam("version") @NotBlank @Size(max = 255) String version,
            @RequestParam(value = "permissions", required = false) List<String> permissions,
            @RequestParam(value = "sourceUrl", required = false) String sourceUrl) throws IOException {
        String text = parserService.parse(file.getBytes(), file.getOriginalFilename(), file.getContentType());
        IngestionMetadata metadata = new IngestionMetadata(
                tenant, documentId, version, permissions, sourceUrl, Instant.now());
        return ResponseEntity.ok(ingestionService.ingest(text, metadata));
    }

    @DeleteMapping
    public ResponseEntity<Void> deleteDocument(
            @RequestParam("tenant") String tenant,
            @RequestParam("documentId") String documentId) {
        ingestionService.deleteDocument(tenant, documentId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/database")
    public ResponseEntity<IngestionResult> ingestDatabaseContent(@Valid @RequestBody DatabaseIngestionRequest request) {
        IngestionMetadata metadata = new IngestionMetadata(
                request.tenant(), request.documentId(), request.version(),
                request.permissions(), request.sourceUrl(), Instant.now());
        return ResponseEntity.ok(ingestionService.ingestDatabaseQuery(
            request.query(), request.contentColumn(), metadata));
    }

    @PostMapping("/text")
    public ResponseEntity<IngestionResult> ingestTextContent(@Valid @RequestBody TextIngestionRequest request) {
        IngestionMetadata metadata = new IngestionMetadata(
                request.tenant(), request.documentId(), request.version(),
                request.permissions(), request.sourceUrl(), Instant.now());
        return ResponseEntity.ok(ingestionService.ingest(request.content(), metadata));
    }
}
