package com.beelive.rag_eval.service;


import com.beelive.rag_eval.model.LLMTestCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    public RagService(ChatClient.Builder chatClientBuilder, VectorStore vectorStore) {
        this.chatClient = chatClientBuilder.build();
        this.vectorStore = vectorStore;
    }

    public LLMTestCase executePipeline(String userQuery, String expectedOutput) {
        log.info("Executing RAG retrieval and response generation for query: {}", userQuery);

        List<Document> documents = this.vectorStore.similaritySearch(userQuery);
        List<String> contexts = documents.stream().map(Document::getText).toList();

        String systemPrompt = "Answer using context strictly:\n" + String.join("\n---\n", contexts);

        String actualOutput = this.chatClient.prompt()
                .system(systemPrompt)
                .user(userQuery)
                .call()
                .content();

        return new LLMTestCase(userQuery, actualOutput, expectedOutput, contexts);
    }
}