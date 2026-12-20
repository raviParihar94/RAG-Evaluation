package com.beelive.rag_eval;

import com.beelive.rag_eval.model.AccessScope;
import com.beelive.rag_eval.service.UserAccountService;
import org.springframework.security.authentication.TestingAuthenticationToken;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A signed-in user "user" of tenant "acme" for controller and service tests. */
public final class TestScopes {

    public static final AccessScope ACME = AccessScope.of("acme", List.of());
    public static final TestingAuthenticationToken USER = new TestingAuthenticationToken("user", null);

    private TestScopes() {
    }

    public static UserAccountService users() {
        UserAccountService users = mock(UserAccountService.class);
        when(users.accessScope("user")).thenReturn(ACME);
        return users;
    }
}
