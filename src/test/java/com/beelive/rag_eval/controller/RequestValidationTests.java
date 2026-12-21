package com.beelive.rag_eval.controller;

import java.nio.charset.StandardCharsets;
import com.beelive.rag_eval.TestScopes;
import com.beelive.rag_eval.exception.GlobalExceptionHandler;
import com.beelive.rag_eval.service.ChatSessionService;
import com.beelive.rag_eval.service.DocumentParserService;
import com.beelive.rag_eval.service.IngestionJobService;
import com.beelive.rag_eval.service.IngestionService;
import com.beelive.rag_eval.service.RagService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class RequestValidationTests {

    private final IngestionService ingestion = mock(IngestionService.class);
    private final IngestionJobService jobs = mock(IngestionJobService.class);
    private final RagService rag = mock(RagService.class);
    private final MockMvc mockMvc = standaloneSetup(
            new IngestionController(mock(DocumentParserService.class), ingestion),
            new IngestionJobController(jobs),
            new ChatController(rag, mock(ChatSessionService.class), TestScopes.users()))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void namesMissingIngestionFields() throws Exception {
        mockMvc.perform(post("/api/v1/documents/text").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentId\":\"guide\",\"version\":\"1\",\"content\":\"text\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("tenant must not be blank"));
        verifyNoInteractions(ingestion);
    }

    @Test
    void namesBlankUploadFields() throws Exception {
        mockMvc.perform(multipart("/api/v1/documents/file")
                        .file(new MockMultipartFile("file", "a.txt", "text/plain", "text".getBytes(StandardCharsets.UTF_8)))
                        .param("tenant", " ").param("documentId", "guide").param("version", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("tenant must not be blank"));
        verifyNoInteractions(ingestion);
    }

    @Test
    void namesBlankBackgroundUploadFields() throws Exception {
        mockMvc.perform(multipart("/api/v1/documents/jobs")
                        .file(new MockMultipartFile("file", "a.txt", "text/plain", "text".getBytes(StandardCharsets.UTF_8)))
                        .param("tenant", "acme").param("documentId", " ").param("version", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("documentId must not be blank"));
        verifyNoInteractions(jobs);
    }

    @Test
    void limitsMessageLength() throws Exception {
        mockMvc.perform(post("/api/v1/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"" + "x".repeat(4001) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("message size must be")));
        verifyNoInteractions(rag);
    }
}
