package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.TestScopes;
import com.beelive.rag_eval.model.GoldenEvaluationReport;
import com.beelive.rag_eval.service.GoldenEvaluationService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class GoldenEvaluationControllerTests {

    @Test
    void acceptsGoldenCasesAndReturnsReport() throws Exception {
        GoldenEvaluationService service = mock(GoldenEvaluationService.class);
        when(service.evaluate(anyList(), anyDouble(), org.mockito.ArgumentMatchers.eq(TestScopes.ACME)))
                .thenReturn(new GoldenEvaluationReport(List.of(), 1.0, 1.0, 1.0,
                        1.0, 1.0, 1.0, 1.0, 10, 20, 0.01));
        MockMvc mockMvc = standaloneSetup(new GoldenEvaluationController(service, TestScopes.users())).build();

        mockMvc.perform(post("/api/v1/evaluations/golden").principal(TestScopes.USER)
                        .param("threshold", "0.7")
                        .contentType("application/json")
                        .content("""
                                [{
                                  "input": "What is RAG?",
                                  "expectedAnswer": "RAG retrieves context.",
                                  "expectedSourceDocumentIds": ["source-1"],
                                  "acceptableVariations": [],
                                  "adversarial": false,
                                  "unanswerable": false
                                }]
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recallAtK").value(1.0))
                .andExpect(jsonPath("$.p95LatencyMilliseconds").value(20));
    }
}
