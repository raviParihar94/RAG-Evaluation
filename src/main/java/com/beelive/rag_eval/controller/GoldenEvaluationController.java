package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.model.GoldenEvaluationReport;
import com.beelive.rag_eval.model.GoldenTestCase;
import com.beelive.rag_eval.service.GoldenEvaluationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/evaluations/golden")
public class GoldenEvaluationController {

    private final GoldenEvaluationService goldenEvaluationService;

    public GoldenEvaluationController(GoldenEvaluationService goldenEvaluationService) {
        this.goldenEvaluationService = goldenEvaluationService;
    }

    @PostMapping
    public ResponseEntity<GoldenEvaluationReport> evaluate(
            @RequestBody List<GoldenTestCase> goldenCases,
            @RequestParam(defaultValue = "0.7") double threshold) {
        return ResponseEntity.ok(goldenEvaluationService.evaluate(goldenCases, threshold));
    }
}
