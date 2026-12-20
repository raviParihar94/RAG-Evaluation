package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.evaluator.BatchEvaluationService;
import com.beelive.rag_eval.model.BatchReport;
import com.beelive.rag_eval.model.EvaluationReport;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.SeedAndRunRequest;
import com.beelive.rag_eval.service.EvaluationService;
import com.beelive.rag_eval.service.RagService;
import com.beelive.rag_eval.service.SyntheticDatasetGeneratorService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/evaluations")
public class EvaluationController {

    private final RagService ragService;
    private final EvaluationService evaluationService;
    private final BatchEvaluationService batchEvaluationService;
    private final SyntheticDatasetGeneratorService datasetGeneratorService;

    public EvaluationController(
            RagService ragService,
            EvaluationService evaluationService,
            BatchEvaluationService batchEvaluationService,
            SyntheticDatasetGeneratorService datasetGeneratorService) {
        this.ragService = ragService;
        this.evaluationService = evaluationService;
        this.batchEvaluationService = batchEvaluationService;
        this.datasetGeneratorService = datasetGeneratorService;
    }

    @PostMapping("/run")
    public ResponseEntity<EvaluationReport> runSingleEvaluation(
            @RequestParam String query,
            @RequestParam String expectedOutput,
            @RequestParam(defaultValue = "0.7") double threshold) {

        LLMTestCase testCase = this.ragService.executePipeline(query, expectedOutput);
        EvaluationReport report = this.evaluationService.evaluateTestCase(testCase, threshold);
        return ResponseEntity.ok(report);
    }

    @PostMapping("/seed-and-run")
    public ResponseEntity<EvaluationReport> seedAndRun(@Valid @RequestBody SeedAndRunRequest request) {
        this.ragService.addContexts(request.contexts());
        LLMTestCase testCase = this.ragService.executePipeline(
                request.query(),
                request.expectedOutput());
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
