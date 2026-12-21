package com.beelive.rag_eval;

import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
@ActiveProfiles("local")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UserManagementTests {

    private static final String NAME = "it.user@example.test";

    @Value("${local.server.port}")
    private int port;

    @Value("${app.auth.admin-password}")
    private String adminPassword;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void removeTestUser() {
        jdbc.update("DELETE FROM app_users WHERE username = ?", NAME);
    }

    @Test
    void administratorsManageUsers() throws Exception {
        String admin = login("admin", adminPassword);
        HttpResponse<String> created = send("POST", "/api/v1/users", admin, user("USER"));
        assertEquals(201, created.statusCode());
        assertFalse(created.body().contains("password"), created.body());
        assertEquals(409, send("POST", "/api/v1/users", admin, user("USER")).statusCode());

        String token = login(NAME, "first-long-password");
        assertEquals(200, send("GET", "/api/v1/chat/sessions", token, "").statusCode());
        assertEquals(403, send("GET", "/api/v1/users", token, "").statusCode());
        assertEquals(403, send("POST", "/api/v1/users", token, user("ADMIN")).statusCode());
        assertEquals(403, send("PATCH", "/api/v1/users/" + NAME, token, "{\"role\":\"ADMIN\"}").statusCode());

        assertEquals(200, send("PATCH", "/api/v1/users/" + NAME, admin, "{\"enabled\":false}").statusCode());
        assertEquals(401, send("GET", "/api/v1/chat/sessions", token, "").statusCode());
        assertEquals(401, attemptLogin(NAME, "first-long-password").statusCode());
    }

    @Test
    void usersChangeTheirOwnPassword() throws Exception {
        send("POST", "/api/v1/users", login("admin", adminPassword), user("USER"));
        String token = login(NAME, "first-long-password");

        assertEquals(400, send("POST", "/api/v1/users/me/password", token, passwords("wrong", "second-long-password")).statusCode());
        assertEquals(400, send("POST", "/api/v1/users/me/password", token, passwords("first-long-password", "short")).statusCode());
        assertEquals(204, send("POST", "/api/v1/users/me/password", token,
                passwords("first-long-password", "second-long-password")).statusCode());

        assertEquals(401, send("GET", "/api/v1/chat/sessions", token, "").statusCode());
        assertEquals(401, attemptLogin(NAME, "first-long-password").statusCode());
        assertTrue(login(NAME.toUpperCase(Locale.ROOT), "second-long-password").length() > 20);
    }

    @Test
    void rejectsInvalidAccounts() throws Exception {
        String admin = login("admin", adminPassword);

        HttpResponse<String> invalid = send("POST", "/api/v1/users", admin,
                "{\"username\":\"a b\",\"password\":\"short\",\"role\":\"USER\",\"tenant\":\" \"}");

        assertEquals(400, invalid.statusCode());
        assertTrue(invalid.body().contains("username may contain only") && invalid.body().contains("password size")
                        && invalid.body().contains("tenant must not be blank"),
                invalid.body());
        assertEquals(400, send("POST", "/api/v1/users", admin, user("OWNER")).statusCode());
        assertEquals(404, send("PATCH", "/api/v1/users/nobody", admin, "{\"enabled\":false}").statusCode());
        assertEquals(401, send("GET", "/api/v1/users", null, "").statusCode());
    }

    private static String user(String role) {
        return "{\"username\":\"" + NAME + "\",\"password\":\"first-long-password\",\"role\":\"" + role
                + "\",\"tenant\":\"acme\",\"groups\":[\"hr\"]}";
    }

    private static String passwords(String current, String next) {
        return "{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}";
    }

    private HttpResponse<String> attemptLogin(String username, String password) throws Exception {
        return send("POST", "/api/auth/login", null,
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}");
    }

    private String login(String username, String password) throws Exception {
        HttpResponse<String> response = attemptLogin(username, password);
        assertEquals(200, response.statusCode(), response.body());
        return response.body().replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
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
