package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.model.ChatRequest;
import com.beelive.rag_eval.model.ChatResponse;
import com.beelive.rag_eval.model.ChatSessionRequest;
import com.beelive.rag_eval.model.ChatSession;
import com.beelive.rag_eval.model.ChatMessage;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.service.RagService;
import com.beelive.rag_eval.service.ChatSessionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.UUID;

import java.util.Locale;

@RestController
@RequestMapping("/api/v1/chat")
public class ChatController {

    private static final String INSUFFICIENT_EVIDENCE = "I do not have enough relevant source information";

    private final RagService ragService;
    private final ChatSessionService chatSessionService;

    public ChatController(RagService ragService, ChatSessionService chatSessionService) {
        this.ragService = ragService;
        this.chatSessionService = chatSessionService;
    }

    @GetMapping("/sessions")
    public List<ChatSession> sessions(Authentication authentication) {
        return chatSessionService.list(authentication.getName());
    }

    @PostMapping("/sessions")
    public ChatSession createSession(@RequestBody ChatSessionRequest request, Authentication authentication) {
        return chatSessionService.create(authentication.getName());
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public List<ChatMessage> messages(@PathVariable UUID sessionId, Authentication authentication) {
        return chatSessionService.messages(sessionId, authentication.getName());
    }

    /** Source IDs select stored chunks directly, so only server-side history may supply them. */
    private static List<com.beelive.rag_eval.model.ChatRequest.ChatMessageDto> withoutSourceIds(
            List<com.beelive.rag_eval.model.ChatRequest.ChatMessageDto> history) {
        return history == null ? null : history.stream()
                .filter(java.util.Objects::nonNull)
                .map(message -> new com.beelive.rag_eval.model.ChatRequest.ChatMessageDto(
                        message.sender(), message.text(), List.of()))
                .toList();
    }

    @PostMapping
    public ResponseEntity<ChatResponse> chat(@RequestBody ChatRequest request, Authentication authentication) {
        if (request == null || request.message() == null || request.message().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        UUID sessionId = request.sessionId();
        List<com.beelive.rag_eval.model.ChatRequest.ChatMessageDto> history = withoutSourceIds(request.history());
        if (sessionId != null) {
            history = chatSessionService.historyDtos(sessionId, authentication.getName());
        }
        LLMTestCase answer = ragService.answer(request.message().trim(), history);
        if (sessionId != null) {
            chatSessionService.append(sessionId, authentication.getName(), "user", request.message().trim(), List.of());
            chatSessionService.append(sessionId, authentication.getName(), "assistant", answer.actualOutput(), answer.retrievalContextDocumentIds());
        }
        boolean insufficientEvidence = answer.actualOutput()
                .toLowerCase(Locale.ROOT)
                .contains(INSUFFICIENT_EVIDENCE.toLowerCase(Locale.ROOT));
        return ResponseEntity.ok(new ChatResponse(
                answer.actualOutput(),
                answer.retrievalContextDocumentIds(),
                insufficientEvidence,
                sessionId));
    }
}
