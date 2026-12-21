package com.beelive.rag_eval.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import com.beelive.rag_eval.evaluator.Evaluator;
import com.beelive.rag_eval.model.EvaluationReport;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EvaluationServiceTests {

    @Test
    void marksReportPassedWhenAllEvaluatorsPass() {
        Evaluator first = mock(Evaluator.class);
        Evaluator second = mock(Evaluator.class);
        LLMTestCase testCase = new LLMTestCase("query", "answer", "expected", List.of("context"));
        when(first.evaluate(testCase, 0.7)).thenReturn(new MetricResult("first", 0.9, "good", true));
        when(second.evaluate(testCase, 0.7)).thenReturn(new MetricResult("second", 0.8, "good", true));

        EvaluationReport report = new EvaluationService(List.of(first, second))
                .evaluateTestCase(testCase, 0.7);

        assertTrue(report.overallPassed());
    }

    @Test
    void marksReportFailedWhenAnyEvaluatorFails() {
        Evaluator evaluator = mock(Evaluator.class);
        LLMTestCase testCase = new LLMTestCase("query", "answer", "expected", List.of());
        when(evaluator.evaluate(testCase, 0.7)).thenReturn(new MetricResult("quality", 0.2, "poor", false));

        EvaluationReport report = new EvaluationService(List.of(evaluator))
                .evaluateTestCase(testCase, 0.7);

        assertFalse(report.overallPassed());
    }

    @Test
    void recordsFailedMetricWhenJudgeResponseIsMalformed() {
        Evaluator malformed = mock(Evaluator.class);
        Evaluator healthy = mock(Evaluator.class);
        LLMTestCase testCase = new LLMTestCase("query", "answer", "expected", List.of("context"));
        when(malformed.getMetricName()).thenReturn("Faithfulness");
        when(malformed.evaluate(testCase, 0.7))
                .thenThrow(tools.jackson.databind.exc.MismatchedInputException.from(null, double.class, "null score"));
        when(healthy.evaluate(testCase, 0.7)).thenReturn(new MetricResult("other", 0.9, "good", true));

        EvaluationReport report = new EvaluationService(List.of(malformed, healthy))
                .evaluateTestCase(testCase, 0.7);

        assertFalse(report.overallPassed());
        assertEquals(2, report.results().size());
        assertTrue(report.results().get(0).reason().startsWith("Evaluation failed"));
        assertTrue(report.results().get(1).passed());
    }
}
