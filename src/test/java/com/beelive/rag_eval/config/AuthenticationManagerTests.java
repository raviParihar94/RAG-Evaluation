package com.beelive.rag_eval.config;

import com.beelive.rag_eval.controller.AuthController;
import com.beelive.rag_eval.model.LoginRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthenticationManagerTests {

    private final AuthenticationManager manager = manager();

    @Test
    void authenticatesConfiguredUser() {
        var authentication = manager.authenticate(token("admin", "a-pass"));

        assertEquals("admin", authentication.getName());
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority())));
    }

    @Test
    void reportsEveryBadLoginIdentically() {
        String wrongPassword = assertThrows(BadCredentialsException.class,
                () -> manager.authenticate(token("admin", "wrong"))).getMessage();
        String unknownUser = assertThrows(BadCredentialsException.class,
                () -> manager.authenticate(token("nobody", "wrong"))).getMessage();

        assertEquals(wrongPassword, unknownUser);
        assertThrows(BadCredentialsException.class, () -> manager.authenticate(token("admin", null)));
        assertThrows(BadCredentialsException.class, () -> manager.authenticate(token(null, null)));
    }

    @Test
    void loginReturnsOnlyApplicationRoles() {
        McpServerConfiguration configuration = new McpServerConfiguration();
        var secret = configuration.jwtSecret("test-secret-that-is-at-least-32-bytes-long");
        AuthController controller = new AuthController(manager, configuration.jwtEncoder(secret),
                new com.beelive.rag_eval.service.LoginAttemptService());

        var login = controller.login(new LoginRequest("admin", "a-pass"),
                new org.springframework.mock.web.MockHttpServletRequest()).getBody();

        assertEquals(List.of("ADMIN"), login.roles());
        assertEquals(List.of("ADMIN"), configuration.jwtDecoder(secret, org.mockito.Mockito.mock(com.beelive.rag_eval.service.TokenRevocationService.class))
                .decode(login.accessToken()).getClaimAsStringList("roles"));
    }

    private static AuthenticationManager manager() {
        McpServerConfiguration configuration = new McpServerConfiguration();
        var encoder = configuration.passwordEncoder();
        return configuration.authenticationManager(
                configuration.userDetailsService(encoder, "a-pass", "e-pass", "u-pass"), encoder);
    }

    private static UsernamePasswordAuthenticationToken token(String username, String password) {
        return UsernamePasswordAuthenticationToken.unauthenticated(username, password);
    }

    @Test
    void refusesToStartWithoutPasswords() {
        McpServerConfiguration configuration = new McpServerConfiguration();

        String message = assertThrows(IllegalStateException.class, () -> configuration.userDetailsService(
                configuration.passwordEncoder(), "a-pass", "", "u-pass")).getMessage();

        assertTrue(message.contains("APP_AUTH_EVALUATOR_PASSWORD"));
    }

    @Test
    void usesADifferentRandomSecretWhenNoneIsConfigured() {
        McpServerConfiguration configuration = new McpServerConfiguration();

        byte[] first = configuration.jwtSecret("").getEncoded();
        byte[] second = configuration.jwtSecret("").getEncoded();

        assertEquals(32, first.length);
        assertTrue(!java.util.Arrays.equals(first, second));
        assertThrows(IllegalArgumentException.class, () -> configuration.jwtSecret("too-short"));
    }
}
