package com.beelive.rag_eval.evaluator;

// BatchEvaluationService.java


import com.beelive.rag_eval.model.BatchReport;
import com.beelive.rag_eval.model.EvaluationReport;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.service.EvaluationService;
import org.springframework.stereotype.Service;

import java.util.List;



@Service
public class BatchEvaluationService {

    private final EvaluationService evaluationService;

    public BatchEvaluationService(EvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    public BatchReport runBatchEvaluation(List<LLMTestCase> testCases, double threshold) {
        List<EvaluationReport> reports = testCases.stream()
                .map(testCase -> this.evaluationService.evaluateTestCase(testCase, threshold))
                .toList();

        long passedCount = reports.stream().filter(EvaluationReport::overallPassed).count();
        return new BatchReport(testCases.size(), passedCount, reports);
    }
}
