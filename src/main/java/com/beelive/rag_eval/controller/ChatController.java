package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.model.ChatRequest;
import com.beelive.rag_eval.model.ChatResponse;
import com.beelive.rag_eval.model.ChatSessionRequest;
import com.beelive.rag_eval.model.ChatSession;
import com.beelive.rag_eval.model.ChatMessage;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.service.RagService;
import com.beelive.rag_eval.service.UserAccountService;
import com.beelive.rag_eval.service.Refusals;
import com.beelive.rag_eval.service.ChatSessionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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


@RestController
@RequestMapping("/api/v1/chat")
public class ChatController {


    private final RagService ragService;
    private final ChatSessionService chatSessionService;
    private final UserAccountService users;

    public ChatController(RagService ragService, ChatSessionService chatSessionService, UserAccountService users) {
        this.users = users;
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

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> deleteSession(@PathVariable UUID sessionId, Authentication authentication) {
        chatSessionService.delete(sessionId, authentication.getName());
        return ResponseEntity.noContent().build();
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
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest request, Authentication authentication) {
        if (request == null || request.message() == null || request.message().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        UUID sessionId = request.sessionId();
        List<com.beelive.rag_eval.model.ChatRequest.ChatMessageDto> history = withoutSourceIds(request.history());
        if (sessionId != null) {
            history = chatSessionService.historyDtos(sessionId, authentication.getName());
            // Saved before the model call so the question survives a failed answer.
            chatSessionService.append(sessionId, authentication.getName(), "user", request.message().trim(), List.of());
        }
        LLMTestCase answer = ragService.answer(
                request.message().trim(), history, users.accessScope(authentication.getName()));
        if (sessionId != null) {
            chatSessionService.append(sessionId, authentication.getName(), "assistant", answer.actualOutput(), answer.retrievalContextDocumentIds());
        }
        boolean insufficientEvidence = Refusals.isRefusal(answer.actualOutput());
        return ResponseEntity.ok(new ChatResponse(
                answer.actualOutput(),
                answer.retrievalContextDocumentIds(),
                insufficientEvidence,
                sessionId));
    }
}
