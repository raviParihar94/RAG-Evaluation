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
class ChatSessionDeletionTests {

    private final JdbcTemplate jdbc = TestDatabase.freshSchema("it_chat_deletion");
    private final ChatSessionService service = new ChatSessionService(jdbc, new ObjectMapper());

    @BeforeEach
    void createTables() {
        service.initializeSchema();
    }

    @Test
    void deletesOnlyTheOwnersSession() {
        UUID sessionId = service.create("alice").id();
        service.append(sessionId, "alice", "user", "hello", List.of());

        assertThrows(NoSuchElementException.class, () -> service.delete(sessionId, "bob"));
        assertEquals(1, service.messages(sessionId, "alice").size());

        service.delete(sessionId, "alice");

        assertEquals(List.of(), service.list("alice"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM chat_messages", Integer.class));
    }
}
