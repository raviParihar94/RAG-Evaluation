package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.model.QuarantinedChunk;
import com.beelive.rag_eval.service.IngestionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Administrators only, through the security rule for /api/v1/documents. */
@RestController
@RequestMapping("/api/v1/documents/quarantine")
public class QuarantineController {

    private final IngestionService ingestionService;

    public QuarantineController(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @GetMapping
    public List<QuarantinedChunk> list() {
        return ingestionService.quarantinedChunks();
    }

    @PostMapping("/{chunkId}/approve")
    public ResponseEntity<Void> approve(@PathVariable String chunkId, Authentication administrator) {
        ingestionService.approveChunk(chunkId, administrator.getName());
        return ResponseEntity.noContent().build();
    }
}
