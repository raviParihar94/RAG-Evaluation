package com.beelive.rag_eval.evaluator;

import com.beelive.rag_eval.model.BatchReport;
import com.beelive.rag_eval.model.EvaluationReport;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.service.EvaluationService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BatchEvaluationServiceTests {

    @Test
    void countsPassedReports() {
        EvaluationService evaluationService = mock(EvaluationService.class);
        LLMTestCase first = new LLMTestCase("one", "answer", "expected", List.of());
        LLMTestCase second = new LLMTestCase("two", "answer", "expected", List.of());
        EvaluationReport passed = new EvaluationReport(first, List.of(), true);
        EvaluationReport failed = new EvaluationReport(second, List.of(), false);
        when(evaluationService.evaluateTestCase(any(LLMTestCase.class), anyDouble()))
                .thenReturn(passed, failed);

        BatchReport report = new BatchEvaluationService(evaluationService)
                .runBatchEvaluation(List.of(first, second), 0.7);

        assertEquals(2, report.totalTestCases());
        assertEquals(1, report.passedCasesCount());
        assertEquals(2, report.testReports().size());
    }
}
