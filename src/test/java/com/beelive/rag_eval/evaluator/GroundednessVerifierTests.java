package com.beelive.rag_eval.evaluator;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GroundednessVerifierTests {

    @Test
    void acceptsModelResponseWithoutClaims() {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(
                new Generation(new AssistantMessage("{\"score\": 0.9, \"reasoning\": \"supported\"}")))));
        GroundednessVerifier verifier = new GroundednessVerifier(ChatClient.builder(model));
        ReflectionTestUtils.setField(verifier, "hallucinationPromptResource",
                new ClassPathResource("prompts/hallucination-detection-prompt.st"));

        var result = verifier.verify("Pune office", List.of("The office is in Pune"), "Where?");

        assertEquals(0.9, result.llmScore());
        assertEquals(List.of(), result.hallucinations());
    }
}
