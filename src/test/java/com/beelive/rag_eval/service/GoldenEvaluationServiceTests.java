package com.beelive.rag_eval.service;

import com.beelive.rag_eval.model.EvaluationReport;
import com.beelive.rag_eval.model.GoldenEvaluationReport;
import com.beelive.rag_eval.model.GoldenTestCase;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GoldenEvaluationServiceTests {

    @Test
    void calculatesRetrievalMetricsFromExpectedSourceIds() {
        RagService ragService = mock(RagService.class);
        EvaluationService evaluationService = mock(EvaluationService.class);
        GoldenEvaluationService service = new GoldenEvaluationService(ragService, evaluationService, 0.01);
        GoldenTestCase goldenCase = new GoldenTestCase(
                "What is RAG?", "RAG retrieves context.", List.of("source-1"),
                List.of("RAG retrieves context."), false, false);
        LLMTestCase testCase = new LLMTestCase(
                goldenCase.input(), goldenCase.expectedAnswer(), goldenCase.expectedAnswer(),
                List.of("context"), List.of("source-1", "source-2"));
        EvaluationReport evaluation = new EvaluationReport(
                testCase, List.of(new MetricResult("Faithfulness", 0.9, "Supported", true)), true);
        when(ragService.executePipeline(eq(goldenCase.input()), eq(goldenCase.expectedAnswer()), anyList()))
                .thenReturn(testCase);
        when(evaluationService.evaluateTestCase(eq(testCase), anyDouble())).thenReturn(evaluation);

        GoldenEvaluationReport report = service.evaluate(List.of(goldenCase), 0.7);

        assertEquals(1.0, report.recallAtK());
        assertEquals(0.5, report.precisionAtK());
        assertEquals(1.0, report.meanReciprocalRank());
        assertEquals(0.9, report.faithfulness());
        assertEquals(1.0, report.answerCorrectness());
        assertEquals(0.5, report.citationPrecision());
        assertEquals(0.01, report.costPerRequest());
    }

    @Test
    void matchesStableDocumentIdsAndCountsEachDocumentOnce() {
        RagService ragService = mock(RagService.class);
        EvaluationService evaluationService = mock(EvaluationService.class);
        GoldenTestCase goldenCase = new GoldenTestCase(
                "question", "answer", List.of("leave-policy"), List.of(), false, false);
        LLMTestCase testCase = new LLMTestCase("question", "answer", "answer", List.of("a", "b", "c"),
                List.of("chunk-1", "chunk-2", "chunk-3"), List.of("leave-policy", "leave-policy", "office"));
        when(ragService.executePipeline(eq("question"), eq("answer"), anyList())).thenReturn(testCase);
        when(evaluationService.evaluateTestCase(eq(testCase), anyDouble()))
                .thenReturn(new EvaluationReport(testCase, List.of(), true));

        GoldenEvaluationReport report = new GoldenEvaluationService(ragService, evaluationService, 0.0)
                .evaluate(List.of(goldenCase), 0.7);

        assertEquals(1.0, report.recallAtK());
        assertEquals(2.0 / 3, report.precisionAtK(), 1e-9);
        assertEquals(1.0, report.ndcgAtK());
    }
}
