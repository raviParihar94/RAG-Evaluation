package com.beelive.rag_eval.evaluator;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EvaluatorIdentityTests {

    @Test
    void exposesExpectedMetricNames() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(mock(ChatClient.class));

        assertEquals("AnswerRelevancy", new AnswerRelevancyEvaluator(builder).getMetricName());
        assertEquals("ContextualPrecision", new ContextualPrecisionEvaluator(builder).getMetricName());
        assertEquals("Faithfulness", new FaithfulnessEvaluator(builder).getMetricName());
    }
}
