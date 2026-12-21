package com.beelive.rag_eval.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import com.beelive.rag_eval.controller.AuthController;
import com.beelive.rag_eval.model.LoginRequest;
import com.beelive.rag_eval.service.UserAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
        UserAccountService users = mock(UserAccountService.class);
        when(users.tokenVersion("admin")).thenReturn(3);
        when(users.isTokenCurrent("admin", 3)).thenReturn(true);
        AuthController controller = new AuthController(manager, configuration.jwtEncoder(secret),
                new com.beelive.rag_eval.service.LoginAttemptService(), users);

        var login = controller.login(new LoginRequest("admin", "a-pass"),
                new org.springframework.mock.web.MockHttpServletRequest()).getBody();

        assertEquals(List.of("ADMIN"), login.roles());
        assertEquals(List.of("ADMIN"), configuration.jwtDecoder(secret, mock(com.beelive.rag_eval.service.TokenRevocationService.class), users)
                .decode(login.accessToken()).getClaimAsStringList("roles"));
    }

    private static AuthenticationManager manager() {
        McpServerConfiguration configuration = new McpServerConfiguration();
        var encoder = configuration.passwordEncoder();
        return configuration.authenticationManager(
                new InMemoryUserDetailsManager(User.withUsername("admin")
                        .password(encoder.encode("a-pass")).roles("ADMIN").build()), encoder);
    }

    private static UsernamePasswordAuthenticationToken token(String username, String password) {
        return UsernamePasswordAuthenticationToken.unauthenticated(username, password);
    }

    @Test
    void usesADifferentRandomSecretWhenNoneIsConfigured() {
        McpServerConfiguration configuration = new McpServerConfiguration();

        byte[] first = configuration.jwtSecret("").getEncoded();
        byte[] second = configuration.jwtSecret("").getEncoded();

        assertEquals(32, first.length);
        assertFalse(java.util.Arrays.equals(first, second));
        assertThrows(IllegalArgumentException.class, () -> configuration.jwtSecret("too-short"));
    }
}
