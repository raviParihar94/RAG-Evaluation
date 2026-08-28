# Spring AI RAG Evaluation Framework

Production-grade Spring Boot port of Python's `deepeval` framework using Spring AI Evaluator APIs.

## Features
- **RAG Execution Engine**: Vector search retrieval and dynamic LLM contextual response generation.
- **RAG Triad Metrics**: Faithfulness, Contextual Precision, and Answer Relevancy LLM-as-a-Judge evaluators.
- **Synthetic Dataset Generation**: Automatic generation of test cases from document context.
- **Batch Evaluation Pipeline**: Batch assertion testing with automated scoring reports.
- **JUnit 5 Integration**: Automated assertion testing for CI/CD environments.

## Quick Start
```bash
export DB_PASSWORD="your-local-password"
./mvnw spring-boot:run
```

## Document Ingestion

Upload PDF, Word, HTML, Markdown, or plain text files:

```text
POST /api/v1/documents/file
```

Required multipart fields are `file`, `tenant`, `documentId`, and `version`. Optional fields are `permissions` and `sourceUrl`.

Ingest content from a database using a read-only query:

```text
POST /api/v1/documents/database
```

```json
{
	"tenant": "acme",
	"documentId": "product-guide",
	"version": "2026-08-28",
	"permissions": ["support"],
	"sourceUrl": "database:product_docs",
	"query": "SELECT content FROM product_docs WHERE tenant = 'acme'",
	"contentColumn": "content"
}
```

Documents are cleaned, split at semantic headings and paragraph boundaries, enriched with metadata, and indexed only when the content hash or version changes.

Retrieval combines pgvector semantic search with PostgreSQL full-text search using reciprocal-rank fusion. The fused candidates are then score-reranked before answer generation. Tune candidate and final context counts with `RAG_RETRIEVAL_TOP_K` and `RAG_RERANK_TOP_K`.

The final reranking step uses the configured Ollama chat model to score each candidate against the query in one structured call. If the model is unavailable or returns invalid data, the pipeline falls back to the fused retrieval order.

## Golden Evaluation

Questions can be evaluated against expected source document IDs, expected answers, acceptable variations, adversarial cases, and unanswerable cases:

```text
POST /api/v1/evaluations/golden
```

The report includes Recall@k, Precision@k, MRR, nDCG, faithfulness, answer correctness, citation precision, refusal accuracy, p50/p95 latency, and configured cost per request. Set `RAG_EVALUATION_COST_PER_REQUEST` to record an estimated request cost.

## AI Model Evaluation

Evaluate one generated answer with a single structured Ollama judge call:

```text
POST /api/v1/ai-evaluations?threshold=0.7
```

The request body is an `LLMTestCase`. The response contains answer correctness, faithfulness, answer relevance, citation precision, refusal accuracy, the average `overallScore`, and `passed`.