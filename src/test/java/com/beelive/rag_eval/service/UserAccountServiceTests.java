package com.beelive.rag_eval.service;

import com.beelive.rag_eval.TestDatabase;
import com.beelive.rag_eval.model.AccessScope;
import com.beelive.rag_eval.model.CreateUserRequest;
import com.beelive.rag_eval.model.UpdateUserRequest;
import com.beelive.rag_eval.model.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class UserAccountServiceTests {

    private final JdbcTemplate jdbc = TestDatabase.freshSchema("it_users");
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);

    @Test
    void needsAnAdminPasswordOnlyForTheFirstStart() {
        assertTrue(assertThrows(IllegalStateException.class, () -> start("", "", ""))
                .getMessage().contains("APP_AUTH_ADMIN_PASSWORD"));

        UserAccountService users = start("first-password", "", "");
        assertEquals(List.of("admin"), users.list().stream().map(user -> user.username()).toList());

        start("", "", "");
        start("changed-password", "late", "late");
        assertTrue(encoder.matches("first-password", users.loadUserByUsername("admin").getPassword()));
        assertEquals(1, users.list().size());
    }

    @Test
    void usernamesIgnoreCase() {
        UserAccountService users = start("first-password", "", "");

        assertEquals("asha", users.create(
                new CreateUserRequest("Asha", "a-long-password", UserRole.USER, "acme", List.of("hr")), "admin").username());

        assertEquals("asha", users.loadUserByUsername("ASHA").getUsername());
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> users.create(
                new CreateUserRequest("aSHA", "a-long-password", UserRole.USER, "acme", List.of("hr")), "admin")).getStatusCode().value());
    }

    @Test
    void everyAccountChangeEndsExistingLogins() {
        UserAccountService users = start("first-password", "", "");
        users.create(new CreateUserRequest("asha", "a-long-password", UserRole.USER, "acme", List.of("hr")), "admin");

        for (UpdateUserRequest change : List.of(
                new UpdateUserRequest(UserRole.EVALUATOR, null, null, null, null),
                new UpdateUserRequest(null, null, "another-password", null, null))) {
            int version = users.tokenVersion("asha");
            assertTrue(users.isTokenCurrent("asha", version));
            users.update("asha", change, "admin");
            assertFalse(users.isTokenCurrent("asha", version));
        }
        assertTrue(encoder.matches("another-password", users.loadUserByUsername("asha").getPassword()));

        users.update("asha", new UpdateUserRequest(null, false, null, null, null), "admin");
        assertFalse(users.isTokenCurrent("asha", users.tokenVersion("asha")));
        assertThrows(UsernameNotFoundException.class, () -> users.loadUserByUsername("asha"));
    }

    @Test
    void keepsAtLeastOneActiveAdministrator() {
        UserAccountService users = start("first-password", "", "");
        UpdateUserRequest disable = new UpdateUserRequest(null, false, null, null, null);

        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> users.update("admin", disable, "admin")).getStatusCode().value());
        assertThrows(ResponseStatusException.class,
                () -> users.update("admin", new UpdateUserRequest(UserRole.USER, null, null, null, null), "admin"));

        users.create(new CreateUserRequest("second", "a-long-password", UserRole.ADMIN, "acme", List.of("hr")), "admin");
        assertFalse(users.update("admin", disable, "second").enabled());
    }

    @Test
    void accessScopeFollowsTheAccount() {
        UserAccountService users = start("first-password", "", "user-password");
        assertEquals(AccessScope.everything(), users.accessScope("admin"));
        assertEquals(AccessScope.of("default", List.of()), users.accessScope("user"));

        users.create(new CreateUserRequest("asha", "a-long-password", UserRole.USER, "acme", List.of("hr", "hr")), "admin");
        assertEquals(AccessScope.of("acme", List.of("hr")), users.accessScope("asha"));

        users.update("asha", new UpdateUserRequest(null, null, null, "globex", List.of()), "admin");
        assertEquals(AccessScope.of("globex", List.of()), users.accessScope("asha"));

        users.update("asha", new UpdateUserRequest(null, false, null, null, null), "admin");
        assertThrows(java.util.NoSuchElementException.class, () -> users.accessScope("asha"));
    }

    private UserAccountService start(String admin, String evaluator, String user) {
        UserAccountService service = new UserAccountService(jdbc, encoder, admin, evaluator, user);
        service.createInitialAccounts();
        return service;
    }
}
