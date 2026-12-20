package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.TestScopes;
import com.beelive.rag_eval.evaluator.AnswerRelevancyEvaluator;
import com.beelive.rag_eval.evaluator.FaithfulnessEvaluator;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import com.beelive.rag_eval.service.RagService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class RagEvalControllerTests {

    @Test
    void runsLegacyEvaluationEndpoint() throws Exception {
        RagService ragService = mock(RagService.class);
        AnswerRelevancyEvaluator relevancy = mock(AnswerRelevancyEvaluator.class);
        FaithfulnessEvaluator faithfulness = mock(FaithfulnessEvaluator.class);
        LLMTestCase testCase = new LLMTestCase("query", "answer", "expected", List.of("context"));
        when(ragService.executePipeline("query", "expected", TestScopes.ACME)).thenReturn(testCase);
        when(relevancy.evaluate(testCase, 0.7)).thenReturn(new MetricResult("relevancy", 0.8, "good", true));
        when(faithfulness.evaluate(testCase, 0.7)).thenReturn(new MetricResult("faithfulness", 0.9, "good", true));
        MockMvc mockMvc = standaloneSetup(new RagEvalController(ragService, relevancy, faithfulness, TestScopes.users())).build();

        mockMvc.perform(post("/api/eval/run").principal(TestScopes.USER)
                        .param("query", "query")
                        .param("expectedOutput", "expected"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.relevancyPassed").value(true))
                .andExpect(jsonPath("$.relevancyScore").value(0.8));
    }
}
