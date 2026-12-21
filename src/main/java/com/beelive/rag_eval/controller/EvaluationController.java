package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.evaluator.BatchEvaluationService;
import com.beelive.rag_eval.model.BatchReport;
import com.beelive.rag_eval.model.EvaluationReport;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.SeedAndRunRequest;
import com.beelive.rag_eval.service.EvaluationService;
import com.beelive.rag_eval.service.RagService;
import com.beelive.rag_eval.service.SyntheticDatasetGeneratorService;
import com.beelive.rag_eval.service.UserAccountService;
import org.springframework.security.core.Authentication;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/evaluations")
public class EvaluationController {

    private final RagService ragService;
    private final EvaluationService evaluationService;
    private final BatchEvaluationService batchEvaluationService;
    private final SyntheticDatasetGeneratorService datasetGeneratorService;
    private final UserAccountService users;

    public EvaluationController(
            RagService ragService,
            EvaluationService evaluationService,
            BatchEvaluationService batchEvaluationService,
            SyntheticDatasetGeneratorService datasetGeneratorService,
            UserAccountService users) {
        this.users = users;
        this.ragService = ragService;
        this.evaluationService = evaluationService;
        this.batchEvaluationService = batchEvaluationService;
        this.datasetGeneratorService = datasetGeneratorService;
    }

    @PostMapping("/run")
    public ResponseEntity<EvaluationReport> runSingleEvaluation(
            @RequestParam String query,
            @RequestParam String expectedOutput,
            @RequestParam(defaultValue = "0.7") double threshold,
            Authentication authentication) {

        LLMTestCase testCase = this.ragService.executePipeline(
                query, expectedOutput, users.accessScope(authentication.getName()));
        EvaluationReport report = this.evaluationService.evaluateTestCase(testCase, threshold);
        return ResponseEntity.ok(report);
    }

    @PostMapping("/seed-and-run")
    public ResponseEntity<EvaluationReport> seedAndRun(@Valid @RequestBody SeedAndRunRequest request) {
        LLMTestCase testCase = this.ragService.answerFromContexts(
                request.query(),
                request.expectedOutput(),
                request.contexts());
        EvaluationReport report = this.evaluationService.evaluateTestCase(
                testCase,
                request.resolvedThreshold());
        return ResponseEntity.ok(report);
    }

    @PostMapping("/batch")
    public ResponseEntity<BatchReport> runBatchEvaluation(
            @RequestBody List<LLMTestCase> testCases,
            @RequestParam(defaultValue = "0.7") double threshold) {

        BatchReport report = this.batchEvaluationService.runBatchEvaluation(testCases, threshold);
        return ResponseEntity.ok(report);
    }

    @PostMapping("/generate-dataset")
    public ResponseEntity<List<LLMTestCase>> generateSyntheticDataset(
            @RequestBody List<String> rawContexts) {

        List<LLMTestCase> testCases = this.datasetGeneratorService.generateFromContexts(rawContexts);
        return ResponseEntity.ok(testCases);
    }
}
