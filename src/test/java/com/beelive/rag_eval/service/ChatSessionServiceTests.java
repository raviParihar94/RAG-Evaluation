package com.beelive.rag_eval.service;

import com.beelive.rag_eval.TestDatabase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class ChatSessionServiceTests {

    private final JdbcTemplate jdbc = TestDatabase.freshSchema("it_chat_sessions");
    private final ChatSessionService service = new ChatSessionService(jdbc, new ObjectMapper());

    @BeforeEach
    void createTables() {
        service.initializeSchema();
    }

    @Test
    void hidesSessionsFromOtherUsers() {
        UUID sessionId = service.create("alice").id();
        service.append(sessionId, "alice", "user", "private", List.of());

        assertEquals(List.of(), service.list("bob"));
        assertThrows(NoSuchElementException.class, () -> service.messages(sessionId, "bob"));
        assertThrows(NoSuchElementException.class,
                () -> service.append(sessionId, "bob", "user", "intruder", List.of()));
        assertEquals(1, service.messages(sessionId, "alice").size());
    }

    @Test
    void returnsMessagesInOrderWithTheirSources() {
        UUID sessionId = service.create("alice").id();
        service.append(sessionId, "alice", "user", "question", List.of());
        service.append(sessionId, "alice", "assistant", "answer", List.of("chunk-1", "chunk-2"));

        var history = service.historyDtos(sessionId, "alice");

        assertEquals(List.of("question", "answer"), history.stream().map(message -> message.text()).toList());
        assertEquals(List.of("chunk-1", "chunk-2"), history.get(1).sourceDocumentIds());
    }

    @Test
    void listsTheMostRecentlyUsedSessionFirstAndShortensItsTitle() {
        UUID older = service.create("alice").id();
        UUID newer = service.create("alice").id();
        service.append(older, "alice", "user", "x".repeat(100), List.of());

        var sessions = service.list("alice");

        assertEquals(List.of(older, newer), sessions.stream().map(session -> session.id()).toList());
        assertEquals("x".repeat(75) + "...", sessions.get(0).title());
    }

    @Test
    void rejectsBlankUsers() {
        assertThrows(IllegalArgumentException.class, () -> service.create(" "));
    }
}
