package com.beelive.rag_eval.service;

import com.beelive.rag_eval.model.ChatMessage;
import com.beelive.rag_eval.model.ChatRequest.ChatMessageDto;
import com.beelive.rag_eval.model.ChatSession;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class ChatSessionService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public ChatSessionService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    void initializeSchema() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS chat_sessions (
                    id UUID PRIMARY KEY,
                    user_id VARCHAR(255) NOT NULL,
                    title VARCHAR(255) NOT NULL,
                    created_at TIMESTAMPTZ NOT NULL,
                    updated_at TIMESTAMPTZ NOT NULL
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS chat_messages (
                    id UUID PRIMARY KEY,
                    session_id UUID NOT NULL REFERENCES chat_sessions(id) ON DELETE CASCADE,
                    sender VARCHAR(32) NOT NULL,
                    content TEXT NOT NULL,
                    source_document_ids TEXT NOT NULL DEFAULT '[]',
                    created_at TIMESTAMPTZ NOT NULL
                )
                """);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS chat_sessions_user_updated_idx ON chat_sessions(user_id, updated_at DESC)");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS chat_messages_session_created_idx ON chat_messages(session_id, created_at)");
    }

    public ChatSession create(String userId) {
        String safeUserId = requireUserId(userId);
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbcTemplate.update(
                "INSERT INTO chat_sessions (id, user_id, title, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
                id, safeUserId, "New chat", Timestamp.from(now), Timestamp.from(now));
        return new ChatSession(id, "New chat", now, now);
    }

    public List<ChatSession> list(String userId) {
        String safeUserId = requireUserId(userId);
        return jdbcTemplate.query(
                "SELECT id, title, created_at, updated_at FROM chat_sessions WHERE user_id = ? ORDER BY updated_at DESC",
                (resultSet, rowNumber) -> new ChatSession(
                        resultSet.getObject("id", UUID.class),
                        resultSet.getString("title"),
                        resultSet.getTimestamp("created_at").toInstant(),
                        resultSet.getTimestamp("updated_at").toInstant()),
                safeUserId);
    }

    public List<ChatMessage> messages(UUID sessionId, String userId) {
        requireOwnedSession(sessionId, userId);
        return jdbcTemplate.query(
                "SELECT id, sender, content, source_document_ids, created_at FROM chat_messages WHERE session_id = ? ORDER BY created_at, id",
                (resultSet, rowNumber) -> new ChatMessage(
                        resultSet.getObject("id", UUID.class),
                        resultSet.getString("sender"),
                        resultSet.getString("content"),
                        parseSourceIds(resultSet.getString("source_document_ids")),
                        resultSet.getTimestamp("created_at").toInstant()),
                sessionId);
    }

    public void append(UUID sessionId, String userId, String sender, String text, List<String> sourceDocumentIds) {
        requireOwnedSession(sessionId, userId);
        Instant now = Instant.now();
        jdbcTemplate.update(
                "INSERT INTO chat_messages (id, session_id, sender, content, source_document_ids, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), sessionId, sender, text, writeSourceIds(sourceDocumentIds), Timestamp.from(now));
        if ("user".equals(sender)) {
            jdbcTemplate.update("UPDATE chat_sessions SET title = ?, updated_at = ? WHERE id = ?", titleFor(text), Timestamp.from(now), sessionId);
        } else {
            jdbcTemplate.update("UPDATE chat_sessions SET updated_at = ? WHERE id = ?", Timestamp.from(now), sessionId);
        }
    }

    /** Messages are removed by the foreign key's cascade. */
    public void delete(UUID sessionId, String userId) {
        requireOwnedSession(sessionId, userId);
        jdbcTemplate.update("DELETE FROM chat_sessions WHERE id = ? AND user_id = ?", sessionId, userId);
    }

    public List<ChatMessageDto> historyDtos(UUID sessionId, String userId) {
        return messages(sessionId, userId).stream()
                .map(message -> new ChatMessageDto(message.sender(), message.text(), message.sourceDocumentIds()))
                .toList();
    }

    private void requireOwnedSession(UUID sessionId, String userId) {
        if (sessionId == null || jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chat_sessions WHERE id = ? AND user_id = ?",
                Integer.class, sessionId, requireUserId(userId)) == 0) {
            throw new NoSuchElementException("Chat session was not found");
        }
    }

    private String requireUserId(String userId) {
        if (userId == null || userId.isBlank() || userId.length() > 255) {
            throw new IllegalArgumentException("A valid user ID is required");
        }
        return userId;
    }

    private String titleFor(String text) {
        String title = text == null ? "New chat" : text.strip().replaceAll("\\s+", " ");
        if (title.isBlank()) {
            return "New chat";
        }
        return title.length() > 75 ? title.substring(0, 75) + "..." : title;
    }

    private String writeSourceIds(List<String> sourceDocumentIds) {
        try {
            return objectMapper.writeValueAsString(sourceDocumentIds == null ? List.of() : sourceDocumentIds);
        } catch (Exception exception) {
            return "[]";
        }
    }

    private List<String> parseSourceIds(String sourceDocumentIds) {
        try {
            return objectMapper.readValue(sourceDocumentIds, new TypeReference<>() {});
        } catch (Exception exception) {
            return new ArrayList<>();
        }
    }
}
