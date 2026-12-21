package com.beelive.rag_eval.service;

import com.beelive.rag_eval.model.AccessScope;
import com.beelive.rag_eval.model.CreateUserRequest;
import com.beelive.rag_eval.model.UpdateUserRequest;
import com.beelive.rag_eval.model.UserAccount;
import com.beelive.rag_eval.model.UserRole;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;

@Service
public class UserAccountService implements UserDetailsService {

    private static final Logger log = LoggerFactory.getLogger(UserAccountService.class);
    private static final String COLUMNS = "username, role, tenant, access_groups, enabled, created_at, updated_at";
    private static final RowMapper<UserAccount> ACCOUNT = (resultSet, rowNumber) -> new UserAccount(
            resultSet.getString("username"),
            UserRole.valueOf(resultSet.getString("role")),
            resultSet.getString("tenant"),
            List.of((String[]) resultSet.getArray("access_groups").getArray()),
            resultSet.getBoolean("enabled"),
            resultSet.getTimestamp("created_at").toInstant(),
            resultSet.getTimestamp("updated_at").toInstant());

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;
    private final String evaluatorPassword;
    private final String userPassword;

    public UserAccountService(
            JdbcTemplate jdbcTemplate,
            PasswordEncoder passwordEncoder,
            @Value("${app.auth.admin-password:}") String adminPassword,
            @Value("${app.auth.evaluator-password:}") String evaluatorPassword,
            @Value("${app.auth.user-password:}") String userPassword) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
        this.evaluatorPassword = evaluatorPassword;
        this.userPassword = userPassword;
    }

    /** Creates the first accounts. Afterwards the database is the only source, so later password settings are ignored. */
    @PostConstruct
    void createInitialAccounts() {
        boolean noUsers = count("SELECT COUNT(*) FROM app_users") == 0;
        if (count("SELECT COUNT(*) FROM app_users WHERE role = 'ADMIN' AND enabled") == 0) {
            if (adminPassword.isBlank()) {
                throw new IllegalStateException("Set APP_AUTH_ADMIN_PASSWORD to create the first administrator, "
                        + "or use the \"local\" profile for development passwords");
            }
            insertIfMissing("admin", adminPassword, UserRole.ADMIN);
        }
        if (noUsers && !evaluatorPassword.isBlank()) {
            insertIfMissing("evaluator", evaluatorPassword, UserRole.EVALUATOR);
        }
        if (noUsers && !userPassword.isBlank()) {
            insertIfMissing("user", userPassword, UserRole.USER);
        }
    }

    public static String normalize(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }

    /** Disabled accounts look unknown, so a login attempt does not reveal them. */
    @Override
    public UserDetails loadUserByUsername(String username) {
        return jdbcTemplate.query(
                        "SELECT username, password_hash, role FROM app_users WHERE username = ? AND enabled",
                        (resultSet, rowNumber) -> User.withUsername(resultSet.getString("username"))
                                .password(resultSet.getString("password_hash"))
                                .roles(resultSet.getString("role"))
                                .build(),
                        normalize(username))
                .stream().findFirst()
                .orElseThrow(() -> new UsernameNotFoundException("User was not found"));
    }

    public int tokenVersion(String username) {
        Integer version = jdbcTemplate.queryForObject(
                "SELECT token_version FROM app_users WHERE username = ?", Integer.class, username);
        return version == null ? 0 : version;
    }

    /** False once the account is disabled or its role or password changed after the token was issued. */
    public boolean isTokenCurrent(String username, int tokenVersion) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM app_users WHERE username = ? AND enabled AND token_version = ?)",
                Boolean.class, username, tokenVersion));
    }

    /** Read for every request, so a change of tenant or groups applies at once. */
    public AccessScope accessScope(String username) {
        return jdbcTemplate.query("SELECT " + COLUMNS + " FROM app_users WHERE username = ? AND enabled", ACCOUNT, username)
                .stream().findFirst()
                .map(user -> user.role() == UserRole.ADMIN
                        ? AccessScope.everything()
                        : AccessScope.of(user.tenant(), user.groups()))
                .orElseThrow(() -> new NoSuchElementException("User was not found"));
    }

    private static String[] toArray(List<String> groups) {
        return groups == null ? null : groups.stream().map(String::strip).distinct().toArray(String[]::new);
    }

    public List<UserAccount> list() {
        return jdbcTemplate.query("SELECT " + COLUMNS + " FROM app_users ORDER BY username", ACCOUNT);
    }

    public UserAccount create(CreateUserRequest request, String administrator) {
        String username = normalize(request.username());
        try {
            jdbcTemplate.update("""
                    INSERT INTO app_users (username, password_hash, role, tenant, access_groups)
                    VALUES (?, ?, ?, ?, ?::text[])
                    """, username, passwordEncoder.encode(request.password()), request.role().name(),
                    request.tenant(), toArray(request.groups() == null ? List.of() : request.groups()));
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username is already in use", exception);
        }
        log.info("User {} created with role {} by {}", username, request.role(), administrator);
        return find(username);
    }

    @Transactional
    public UserAccount update(String requestedUsername, UpdateUserRequest request, String administrator) {
        if (request.role() == null && request.enabled() == null && request.password() == null
                && request.tenant() == null && request.groups() == null) {
            throw new IllegalArgumentException("Provide role, enabled, password, tenant or groups");
        }
        String username = normalize(requestedUsername);
        // Locked so two administrators cannot remove each other at the same moment.
        List<String> administrators = jdbcTemplate.queryForList(
                "SELECT username FROM app_users WHERE role = 'ADMIN' AND enabled ORDER BY username FOR UPDATE",
                String.class);
        UserAccount current = find(username);
        UserRole role = request.role() == null ? current.role() : request.role();
        boolean enabled = request.enabled() == null ? current.enabled() : request.enabled();
        if (administrators.equals(List.of(username)) && (role != UserRole.ADMIN || !enabled)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The last administrator must stay active");
        }
        jdbcTemplate.update("""
                UPDATE app_users SET role = ?, enabled = ?, password_hash = COALESCE(?, password_hash),
                    tenant = COALESCE(?, tenant), access_groups = COALESCE(?::text[], access_groups),
                    token_version = token_version + 1, updated_at = now()
                WHERE username = ?
                """, role.name(), enabled,
                request.password() == null ? null : passwordEncoder.encode(request.password()),
                request.tenant(), toArray(request.groups()), username);
        log.info("User {} updated by {}: role {}, enabled {}, password changed {}",
                username, administrator, role, enabled, request.password() != null);
        return find(username);
    }

    /** Returns false when the current password is wrong. Success ends all of the user's logins. */
    public boolean changePassword(String username, String currentPassword, String newPassword) {
        if (!passwordEncoder.matches(currentPassword, loadUserByUsername(username).getPassword())) {
            return false;
        }
        jdbcTemplate.update("""
                UPDATE app_users SET password_hash = ?, token_version = token_version + 1, updated_at = now()
                WHERE username = ?
                """, passwordEncoder.encode(newPassword), username);
        return true;
    }

    private UserAccount find(String username) {
        return jdbcTemplate.query("SELECT " + COLUMNS + " FROM app_users WHERE username = ?", ACCOUNT, username)
                .stream().findFirst()
                .orElseThrow(() -> new NoSuchElementException("User was not found"));
    }

    private void insertIfMissing(String username, String password, UserRole role) {
        int created = jdbcTemplate.update(
                "INSERT INTO app_users (username, password_hash, role, tenant) VALUES (?, ?, ?, 'default') ON CONFLICT DO NOTHING",
                username, passwordEncoder.encode(password), role.name());
        if (created > 0) {
            log.info("Created initial account {} with role {}", username, role);
        }
    }

    private int count(String sql) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class);
        return count == null ? 0 : count;
    }
}
