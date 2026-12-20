package com.beelive.rag_eval.service;

import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;

/** Remembers signed-out tokens until they expire. Stored in PostgreSQL so every instance sees them. */
@Service
public class TokenRevocationService {

    private final JdbcTemplate jdbcTemplate;

    public TokenRevocationService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    void initializeSchema() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS revoked_tokens (
                    token_id VARCHAR(64) PRIMARY KEY,
                    expires_at TIMESTAMPTZ NOT NULL
                )
                """);
    }

    public void revoke(String tokenId, Instant expiresAt) {
        jdbcTemplate.update("DELETE FROM revoked_tokens WHERE expires_at < ?", Timestamp.from(Instant.now().minusSeconds(300)));
        jdbcTemplate.update("INSERT INTO revoked_tokens (token_id, expires_at) VALUES (?, ?) ON CONFLICT DO NOTHING",
                tokenId, Timestamp.from(expiresAt));
    }

    public boolean isRevoked(String tokenId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM revoked_tokens WHERE token_id = ?)", Boolean.class, tokenId));
    }
}
