package com.beelive.rag_eval.config;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JudgeModelConfigurationTests {

    @Test
    void usesTheConfiguredJudgeModelAndKeepsOtherOptions() {
        ChatOptions options = optionsUsedWith("judge-model");

        assertEquals("judge-model", options.getModel());
        assertEquals(0.2, options.getTemperature());
    }

    @Test
    void fallsBackToTheChatModel() {
        assertEquals("chat-model", optionsUsedWith("").getModel());
    }

    private static ChatOptions optionsUsedWith(String judgeModel) {
        ChatModel model = mock(ChatModel.class);
        org.mockito.Mockito.doReturn(ChatOptions.builder().model("chat-model").temperature(0.2).build())
                .when(model).getOptions();
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(
                new Generation(new AssistantMessage("ok")))));
        ChatClient.Builder builder = new JudgeModelConfiguration().judgeChatClientBuilder(model, judgeModel);

        builder.build().prompt().user("score this").call().content();

        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(prompt.capture());
        return prompt.getValue().getOptions();
    }
}
