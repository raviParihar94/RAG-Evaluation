package com.beelive.rag_eval.model;

import java.util.List;
import java.util.Objects;

/**
 * The documents a user may read: those of their tenant that have no access groups, or share one with the user.
 * Administrators manage every document, so their scope is unrestricted.
 */
public record AccessScope(boolean unrestricted, String tenant, List<String> groups) {

    public AccessScope {
        if (!unrestricted) {
            Objects.requireNonNull(tenant, "Tenant must not be null");
        }
        groups = List.copyOf(groups);
    }

    public static AccessScope everything() {
        return new AccessScope(true, null, List.of());
    }

    public static AccessScope of(String tenant, List<String> groups) {
        return new AccessScope(false, tenant, groups);
    }
}
