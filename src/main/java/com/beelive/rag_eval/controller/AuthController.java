package com.beelive.rag_eval.controller;

import io.micrometer.core.instrument.Metrics;
import com.beelive.rag_eval.model.LoginRequest;
import com.beelive.rag_eval.model.LoginResponse;
import com.beelive.rag_eval.service.LoginAttemptService;
import com.beelive.rag_eval.service.UserAccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public static final String TOKEN_VERSION = "ver";
    private static final long TOKEN_LIFETIME_SECONDS = 3600;

    private final AuthenticationManager authenticationManager;
    private final JwtEncoder jwtEncoder;
    private final LoginAttemptService loginAttempts;
    private final UserAccountService users;

    public AuthController(
            AuthenticationManager authenticationManager,
            JwtEncoder jwtEncoder,
            LoginAttemptService loginAttempts,
            UserAccountService users) {
        this.users = users;
        this.loginAttempts = loginAttempts;
        this.authenticationManager = authenticationManager;
        this.jwtEncoder = jwtEncoder;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        String address = http.getRemoteAddr();
        // Normalized first, so changing the case does not give extra attempts.
        String username = UserAccountService.normalize(request.username());
        try {
            loginAttempts.requireAllowed(username, address);
        } catch (RuntimeException blocked) {
            Metrics.counter("rag.login.blocked").increment();
            throw blocked;
        }
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(username, request.password()));
        } catch (AuthenticationException exception) {
            loginAttempts.recordFailure(username, address);
            Metrics.counter("rag.login.failures").increment();
            throw exception;
        }
        loginAttempts.recordSuccess(username, address);
        List<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                // Spring Security also adds internal authorities such as FACTOR_PASSWORD.
                .filter(authority -> authority != null && authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .toList();
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer("rag-evaluation-demo")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(TOKEN_LIFETIME_SECONDS))
                .subject(authentication.getName())
                .claim("roles", roles)
                .claim(TOKEN_VERSION, users.tokenVersion(authentication.getName()))
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return ResponseEntity.ok(new LoginResponse(token, authentication.getName(), roles, TOKEN_LIFETIME_SECONDS));
    }
}
