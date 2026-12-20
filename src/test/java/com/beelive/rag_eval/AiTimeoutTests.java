package com.beelive.rag_eval;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** Points the app at a server that accepts connections but never answers. */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
@ActiveProfiles("local")
@SpringBootTest(properties = {"AI_READ_TIMEOUT=1s", "AI_MAX_ATTEMPTS=1"})
class AiTimeoutTests {

    private static final ServerSocket SILENT_SERVER = open();

    @Autowired
    private ChatClient.Builder chatClientBuilder;

    @DynamicPropertySource
    static void ollama(DynamicPropertyRegistry registry) {
        registry.add("OLLAMA_BASE_URL", () -> "http://localhost:" + SILENT_SERVER.getLocalPort());
    }

    @Test
    void givesUpOnASilentModel() {
        assertTimeoutPreemptively(Duration.ofSeconds(15), () -> assertThrows(RuntimeException.class,
                () -> chatClientBuilder.build().prompt().user("hello").call().content()));
    }

    @AfterAll
    static void close() throws IOException {
        SILENT_SERVER.close();
    }

    private static ServerSocket open() {
        try {
            return new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
