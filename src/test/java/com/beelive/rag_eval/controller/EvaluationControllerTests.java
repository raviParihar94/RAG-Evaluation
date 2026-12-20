package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.TestScopes;
import com.beelive.rag_eval.evaluator.BatchEvaluationService;
import com.beelive.rag_eval.model.EvaluationReport;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import com.beelive.rag_eval.service.EvaluationService;
import com.beelive.rag_eval.service.RagService;
import com.beelive.rag_eval.service.SyntheticDatasetGeneratorService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class EvaluationControllerTests {

    @Test
    void seedAndRunAddsContextsAndReturnsEvaluationReport() throws Exception {
        RagService ragService = mock(RagService.class);
        EvaluationService evaluationService = mock(EvaluationService.class);
        BatchEvaluationService batchEvaluationService = mock(BatchEvaluationService.class);
        SyntheticDatasetGeneratorService datasetGeneratorService = mock(SyntheticDatasetGeneratorService.class);

        LLMTestCase testCase = new LLMTestCase(
                "What is RAG?",
                "RAG retrieves relevant context.",
                "RAG retrieves context.",
                List.of("RAG retrieves context."));
        EvaluationReport report = new EvaluationReport(
                testCase,
                List.of(new MetricResult("Faithfulness", 1.0, "Supported", true)),
                true);
        when(ragService.answerFromContexts("What is RAG?", "RAG retrieves context.", List.of("RAG retrieves context.")))
                .thenReturn(testCase);
        when(evaluationService.evaluateTestCase(testCase, 0.8)).thenReturn(report);

        EvaluationController controller = new EvaluationController(
                ragService,
                evaluationService,
                batchEvaluationService,
                datasetGeneratorService,
                TestScopes.users());
        MockMvc mockMvc = standaloneSetup(controller).build();

        mockMvc.perform(post("/api/v1/evaluations/seed-and-run")
                        .contentType("application/json")
                        .content("""
                                {
                                  "contexts": ["RAG retrieves context."],
                                  "query": "What is RAG?",
                                  "expectedOutput": "RAG retrieves context.",
                                  "threshold": 0.8
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overallPassed").value(true))
                .andExpect(jsonPath("$.testCase.input").value("What is RAG?"));

        verify(evaluationService).evaluateTestCase(testCase, 0.8);
    }
}
