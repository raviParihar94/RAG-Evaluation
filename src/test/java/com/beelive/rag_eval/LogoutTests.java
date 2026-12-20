package com.beelive.rag_eval;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
@ActiveProfiles("local")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LogoutTests {

    @Value("${local.server.port}")
    private int port;

    @Value("${app.auth.user-password}")
    private String password;

    @Test
    void signedOutTokensStopWorkingWhileOthersContinue() throws Exception {
        String first = login();
        String second = login();
        assertEquals(200, send("GET", "/api/v1/chat/sessions", first, "").statusCode());

        assertEquals(204, send("POST", "/api/auth/logout", first, "").statusCode());

        assertEquals(401, send("GET", "/api/v1/chat/sessions", first, "").statusCode());
        assertEquals(200, send("GET", "/api/v1/chat/sessions", second, "").statusCode());
        assertEquals(401, send("POST", "/api/auth/logout", null, "").statusCode());
    }

    private String login() throws Exception {
        String body = send("POST", "/api/auth/login", null,
                "{\"username\":\"user\",\"password\":\"" + password + "\"}").body();
        return body.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
    }

    private HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
