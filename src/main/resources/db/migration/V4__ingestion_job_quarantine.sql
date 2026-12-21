-- Chunks held back because they look like instructions to an AI.
ALTER TABLE ingestion_jobs ADD COLUMN quarantined_chunks INTEGER;
