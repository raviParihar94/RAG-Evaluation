package com.beelive.rag_eval.model;

import java.time.Instant;
import java.util.List;

public record UserAccount(
        String username,
        UserRole role,
        String tenant,
        List<String> groups,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt
) {
}
