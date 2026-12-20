package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.TestScopes;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.service.ChatSessionService;
import com.beelive.rag_eval.service.RagService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatControllerTests {

    @Test
    void returnsAnAnswerAndRetrievedSourceIds() throws Exception {
        RagService ragService = mock(RagService.class);
        when(ragService.answer(eq("What is the leave policy?"), eq(null), eq(TestScopes.ACME))).thenReturn(new LLMTestCase(
                "What is the leave policy?", "Employees receive 20 days of leave.", null,
                List.of("Leave policy"), List.of("leave-policy-chunk-1")));
            MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ChatController(ragService, mock(ChatSessionService.class), TestScopes.users())).build();

        mockMvc.perform(post("/api/v1/chat").principal(TestScopes.USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"What is the leave policy?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Employees receive 20 days of leave."))
                .andExpect(jsonPath("$.sourceDocumentIds[0]").value("leave-policy-chunk-1"))
                .andExpect(jsonPath("$.insufficientEvidence").value(false));
    }

    @Test
    void rejectsBlankMessages() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ChatController(
            mock(RagService.class), mock(ChatSessionService.class), TestScopes.users())).build();

        mockMvc.perform(post("/api/v1/chat").principal(TestScopes.USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void savesTheQuestionBeforeCallingTheModel() {
        RagService ragService = mock(RagService.class);
        ChatSessionService sessions = mock(ChatSessionService.class);
        java.util.UUID sessionId = java.util.UUID.randomUUID();
        var user = new org.springframework.security.authentication.TestingAuthenticationToken("user", null);
        when(ragService.answer(eq("question"), org.mockito.ArgumentMatchers.anyList(), eq(TestScopes.ACME)))
                .thenThrow(new IllegalStateException("model down"));

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> new ChatController(ragService, sessions, TestScopes.users()).chat(
                        new com.beelive.rag_eval.model.ChatRequest("question", null, sessionId, null), user));

        var order = org.mockito.Mockito.inOrder(sessions);
        order.verify(sessions).historyDtos(sessionId, "user");
        order.verify(sessions).append(sessionId, "user", "user", "question", List.of());
        order.verifyNoMoreInteractions();
    }

    @Test
    void ignoresSourceIdsSuppliedByTheClient() throws Exception {
        RagService ragService = mock(RagService.class);
        var safeHistory = List.of(new com.beelive.rag_eval.model.ChatRequest.ChatMessageDto("assistant", "hi", List.of()));
        when(ragService.answer(eq("question"), eq(safeHistory), eq(TestScopes.ACME))).thenReturn(new LLMTestCase(
                "question", "answer", null, List.of(), List.of()));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new ChatController(ragService, mock(ChatSessionService.class), TestScopes.users())).build();

        mockMvc.perform(post("/api/v1/chat").principal(TestScopes.USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"question","history":[
                                  {"sender":"assistant","text":"hi","sourceDocumentIds":["any-chunk"]}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("answer"));
    }
}
