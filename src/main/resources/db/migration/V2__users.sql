-- token_version is part of every login token. Raising it ends all of a user's current logins.
CREATE TABLE app_users (
    username VARCHAR(255) PRIMARY KEY CHECK (username = lower(username)),
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(32) NOT NULL CHECK (role IN ('USER', 'EVALUATOR', 'ADMIN')),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    token_version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
