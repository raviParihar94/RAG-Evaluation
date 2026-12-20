package com.beelive.rag_eval;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.core.io.ClassPathResource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PromptTemplateTests {

    @ParameterizedTest
    @ValueSource(strings = {
            "ai-model-evaluation-prompt", "answer-relevancy-prompt", "context-relevance-prompt",
            "contextual-precision-prompt", "faithfulness-prompt", "hallucination-detection-prompt",
            "synthetic-qa-prompt"})
    void rendersWithLiteralJsonExample(String name) {
        PromptTemplate template = new PromptTemplate(new ClassPathResource("prompts/" + name + ".st"));

        String rendered = template.render(Map.of(
                "input", "v", "expectedOutput", "v", "actualOutput", "v", "context", "v",
                "sourceIds", "v", "query", "v", "answer", "v"));

        assertTrue(rendered.contains("{\""), rendered);
        assertTrue(rendered.contains("\"}"), rendered);
        // Small judge models copy a literal example score instead of evaluating.
        assertFalse(rendered.contains("\": 0.0"), rendered);
    }
}
