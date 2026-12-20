-- Baseline of the tables that earlier versions created from Java code.
-- IF NOT EXISTS lets this run on databases that already have some or all of them.
-- Spring AI creates vector_store itself, because its vector size depends on the embedding model.

CREATE TABLE IF NOT EXISTS chat_sessions (
    id UUID PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL,
    title VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS chat_messages (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES chat_sessions(id) ON DELETE CASCADE,
    sender VARCHAR(32) NOT NULL,
    content TEXT NOT NULL,
    source_document_ids TEXT NOT NULL DEFAULT '[]',
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS chat_sessions_user_updated_idx ON chat_sessions(user_id, updated_at DESC);
CREATE INDEX IF NOT EXISTS chat_messages_session_created_idx ON chat_messages(session_id, created_at);

CREATE TABLE IF NOT EXISTS rag_ingested_documents (
    tenant VARCHAR(255) NOT NULL,
    document_id VARCHAR(255) NOT NULL,
    version VARCHAR(255) NOT NULL,
    content_hash VARCHAR(64) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant, document_id)
);

CREATE TABLE IF NOT EXISTS rag_ingested_chunks (
    tenant VARCHAR(255) NOT NULL,
    document_id VARCHAR(255) NOT NULL,
    chunk_id VARCHAR(255) NOT NULL,
    PRIMARY KEY (tenant, document_id, chunk_id)
);

CREATE TABLE IF NOT EXISTS ingestion_jobs (
    id UUID PRIMARY KEY,
    document_id VARCHAR(255) NOT NULL,
    status VARCHAR(16) NOT NULL,
    chunk_count INTEGER,
    reindexed BOOLEAN,
    error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS revoked_tokens (
    token_id VARCHAR(64) PRIMARY KEY,
    expires_at TIMESTAMPTZ NOT NULL
);
