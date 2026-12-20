package com.beelive.rag_eval.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JudgeModelConfiguration {

    public static final String JUDGE = "judgeChatClientBuilder";

    /** Not a default candidate, so every other component keeps using the standard chat client builder. */
    @Bean(name = JUDGE, defaultCandidate = false)
    ChatClient.Builder judgeChatClientBuilder(
            ChatModel chatModel,
            @Value("${rag.evaluation.judge-model:}") String judgeModel) {
        ChatClient.Builder builder = ChatClient.builder(chatModel);
        return judgeModel.isBlank()
                ? builder
                : builder.defaultOptions(chatModel.getOptions().mutate().model(judgeModel));
    }
}
