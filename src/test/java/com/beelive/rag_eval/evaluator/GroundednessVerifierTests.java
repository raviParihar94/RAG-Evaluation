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
        var result = verify("{\"score\": 0.9, \"reasoning\": \"supported\"}", "Pune office");

        assertEquals(0.9, result.llmScore());
        assertEquals(List.of(), result.hallucinations());
    }

    @Test
    void reportsFalseClaimsAboutNamesFoundInTheContext() {
        var result = verify("{\"score\": 0.1, \"ungroundedClaims\": [\"The Pune office closed in 2019\", \"no\"], "
                + "\"reasoning\": \"unsupported\"}", "The Pune office closed in 2019");

        assertEquals(List.of("The Pune office closed in 2019"), result.hallucinations());
    }

    private static GroundednessVerifier.GroundednessResult verify(String modelResponse, String answer) {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(
                new Generation(new AssistantMessage(modelResponse)))));
        GroundednessVerifier verifier = new GroundednessVerifier(ChatClient.builder(model));
        ReflectionTestUtils.setField(verifier, "hallucinationPromptResource",
                new ClassPathResource("prompts/hallucination-detection-prompt.st"));

        return verifier.verify(answer, List.of("The office is in Pune"), "Where?");
    }
}
