package com.beelive.rag_eval.service;


import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.SyntheticQA;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SyntheticDatasetGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(SyntheticDatasetGeneratorService.class);

    private final ChatClient chatClient;

    @Value("classpath:prompts/synthetic-qa-prompt.st")
    private Resource promptResource;

    public SyntheticDatasetGeneratorService(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    public List<LLMTestCase> generateFromContexts(List<String> rawContexts) {
        log.info("Generating synthetic dataset for {} context blocks", rawContexts.size());

        PromptTemplate template = new PromptTemplate(this.promptResource);

        return rawContexts.stream().map(context -> {
            String rendered = template.render(java.util.Map.of("context", context));

            SyntheticQA generatedQa = this.chatClient.prompt()
                    .user(rendered)
                    .call()
                    .entity(SyntheticQA.class);
            if (generatedQa == null) {
                throw new IllegalStateException("The model returned no question for a chunk");
            }

            return new LLMTestCase(generatedQa.input(), "", generatedQa.expectedOutput(), List.of(context));
        }).toList();
    }
}
