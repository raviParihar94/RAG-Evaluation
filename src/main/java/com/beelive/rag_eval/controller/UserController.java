package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.model.ChangePasswordRequest;
import com.beelive.rag_eval.model.CreateUserRequest;
import com.beelive.rag_eval.model.UpdateUserRequest;
import com.beelive.rag_eval.model.UserAccount;
import com.beelive.rag_eval.service.LoginAttemptService;
import com.beelive.rag_eval.service.UserAccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The security configuration limits everything except /me to administrators. */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserAccountService users;
    private final LoginAttemptService loginAttempts;

    public UserController(UserAccountService users, LoginAttemptService loginAttempts) {
        this.users = users;
        this.loginAttempts = loginAttempts;
    }

    @GetMapping
    public List<UserAccount> list() {
        return users.list();
    }

    @PostMapping
    public ResponseEntity<UserAccount> create(
            @Valid @RequestBody CreateUserRequest request, Authentication administrator) {
        return ResponseEntity.status(HttpStatus.CREATED).body(users.create(request, administrator.getName()));
    }

    @PatchMapping("/{username}")
    public UserAccount update(
            @PathVariable String username,
            @Valid @RequestBody UpdateUserRequest request,
            Authentication administrator) {
        return users.update(username, request, administrator.getName());
    }

    @PostMapping("/me/password")
    public ResponseEntity<Void> changeOwnPassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication,
            HttpServletRequest http) {
        String username = authentication.getName();
        loginAttempts.requireAllowed(username, http.getRemoteAddr());
        if (!users.changePassword(username, request.currentPassword(), request.newPassword())) {
            loginAttempts.recordFailure(username, http.getRemoteAddr());
            throw new IllegalArgumentException("The current password is wrong");
        }
        return ResponseEntity.noContent().build();
    }
}
