package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.model.AIModelEvaluationResult;
import com.beelive.rag_eval.service.AIModelEvaluationService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class AIModelEvaluationControllerTests {

    @Test
    void returnsCombinedModelEvaluation() throws Exception {
        AIModelEvaluationService service = mock(AIModelEvaluationService.class);
        when(service.evaluate(any(), anyDouble())).thenReturn(
                new AIModelEvaluationResult(0.9, 0.8, 0.9, 0.7, 1.0, 0.86, true, "strong"));
        MockMvc mockMvc = standaloneSetup(new AIModelEvaluationController(service)).build();

        mockMvc.perform(post("/api/v1/ai-evaluations")
                        .param("threshold", "0.7")
                        .contentType("application/json")
                        .content("""
                                {
                                  "input": "What is RAG?",
                                  "actualOutput": "RAG retrieves context.",
                                  "expectedOutput": "RAG retrieves context.",
                                  "retrievalContext": ["RAG retrieves context."],
                                  "retrievalContextDocumentIds": ["source-1"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overallScore").value(0.86))
                .andExpect(jsonPath("$.passed").value(true));
    }
}
