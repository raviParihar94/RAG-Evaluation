# RAG Evaluation Demo

Spring Boot application for building and evaluating grounded Retrieval-Augmented Generation (RAG) responses. It combines PostgreSQL with pgvector, Ollama chat and embedding models, hybrid retrieval, reranking, RAG Triad metrics, hallucination detection, persistent chat sessions, and role-based JWT authentication.

## Features

- PDF and text document ingestion with tenant, document, version, permission, and source metadata
- Semantic chunking and incremental document reindexing
- Hybrid retrieval using pgvector similarity search and PostgreSQL full-text search
- Model-based reranking
- Strict context-only answer generation
- Independent groundedness and hallucination verification
- RAG Triad evaluation: context relevance, faithfulness, and answer relevancy
- Persistent ChatGPT-style sessions stored in PostgreSQL
- Local JWT authentication with `USER`, `EVALUATOR`, and `ADMIN` roles
- Browser chat UI with sign in, new chat, session list, and conversation reload

## Architecture

```text
Browser UI
   |
   | JWT + REST
   v
Spring Boot controllers
   |
   +-- AuthController ------------ local users and signed JWTs
   +-- ChatController ------------ chat sessions and RAG answers
   +-- IngestionController -------- PDF/text/database ingestion
   +-- Evaluation controllers ----- RAG and model evaluation
   |
   +-- RagService
   |     +-- Hybrid retrieval
   |     +-- Model reranking
   |     +-- Strict answer generation
   |     +-- Groundedness verification
   |
   +-- PostgreSQL + pgvector
   +-- Ollama: chat model and embedding model
```

## Requirements

- JDK 21 or newer
- Docker Desktop (a separate PostgreSQL needs pgvector 0.8 or newer)
- Maven, or the included `mvnw.cmd`
- Ollama, unless it is provided by your container or Kubernetes setup

The default local models are:

- Chat: `llama3.2` (about 2 GB). On a machine with little memory, set `OLLAMA_CHAT_MODEL` to `llama3.2:1b`: it is smaller and faster but answered fewer follow-up questions correctly in our tests.
- Embeddings: `nomic-embed-text`

Install them on a host Ollama instance with:

```powershell
ollama serve
ollama pull llama3.2
ollama pull nomic-embed-text
```

## Local Startup

Set a PostgreSQL password for Docker Compose. Do not commit `.env` or credentials.

```powershell
$env:DB_PASSWORD = "replace-with-a-local-password"
docker compose up -d
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

The application is available at [http://localhost:8081](http://localhost:8081).

For a packaged application:

```powershell
mvn clean package -DskipTests
java -jar target/RAG-Evaluation-Demo-app-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

When using a local PostgreSQL instance, configure:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/rag_evaluation"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "your-password"
```

## Authentication

The application issues signed JWTs from `POST /api/auth/login`.

Users are stored in PostgreSQL. On the first start, the app creates `admin` from `APP_AUTH_ADMIN_PASSWORD`, and also `evaluator` and `user` when their passwords are set. Later changes to these variables have no effect. The `local` profile supplies these development defaults:

| Username | Password | Role |
| --- | --- | --- |
| `user` | `user123` | `USER` |
| `evaluator` | `evaluator123` | `EVALUATOR` |
| `admin` | `admin123` | `ADMIN` |

Override these values in a real environment:

```powershell
$env:APP_AUTH_JWT_SECRET = "a-random-secret-at-least-32-bytes-long"
$env:APP_AUTH_ADMIN_PASSWORD = "strong-admin-password"
$env:APP_AUTH_EVALUATOR_PASSWORD = "strong-evaluator-password"
$env:APP_AUTH_USER_PASSWORD = "strong-user-password"
```

Administrators manage users through the API. There is no user management page yet. Changing a role or password, or disabling a user, ends that user's logins at once. The last active administrator cannot be disabled or demoted.

If you lose the only administrator password, set a new `APP_AUTH_ADMIN_PASSWORD`, run `DELETE FROM app_users WHERE username = 'admin'` in the database, and restart the application.

Example login:

```powershell
$body = @{ username = "user"; password = "user123" } | ConvertTo-Json
$login = Invoke-RestMethod http://localhost:8081/api/auth/login `
  -Method Post -Body $body -ContentType "application/json"
$headers = @{ Authorization = "Bearer $($login.accessToken)" }
```

## Authorization Rules

- Public: web pages, static assets, health checks (`/actuator/health/readiness`, `/actuator/health/liveness`), and login
- `ADMIN`: metrics (`/actuator/metrics`)
- Prometheus: `/actuator/prometheus`, with HTTP Basic user `prometheus` and the password in `APP_METRICS_PASSWORD`. Without that variable the endpoint refuses every request. Login tokens do not open it.
- `USER`, `EVALUATOR`, `ADMIN`: chat and chat session history
- `EVALUATOR`, `ADMIN`: evaluation endpoints
- `ADMIN`: document ingestion and user management
- All other routes require authentication

Chat sessions are owned by the authenticated JWT subject. Client-provided user IDs are not trusted for session access.

### Document access

Users find only documents of their own tenant. If a document has access groups, the user must also be in one of them. A document without groups is open to its whole tenant. Names must match exactly, including upper and lower case. Administrators can find every document.

This applies to chat and evaluation. Answers already saved in a chat stay visible to its owner. Accounts created before this feature, and the initial accounts, belong to the tenant `default` with no groups.

## REST API

### Authentication

```text
POST /api/auth/login
POST /api/auth/logout
```

Login request:

```json
{"username":"user","password":"user123"}
```

### Users

Admin access is required, except for `/me/password`, which changes your own password.

```text
GET   /api/v1/users
POST  /api/v1/users
PATCH /api/v1/users/{username}
POST  /api/v1/users/me/password
```

Create a user. Passwords need 12 to 72 characters:

```json
{"username":"asha","password":"a-long-password","role":"USER","tenant":"acme","groups":["hr"]}
```

Update a user with any of these fields:

```json
{"role":"EVALUATOR","enabled":false,"password":"another-long-password","tenant":"acme","groups":["hr","managers"]}
```

### Chat

All chat endpoints require a bearer token.

```text
POST /api/v1/chat
GET  /api/v1/chat/sessions
POST /api/v1/chat/sessions
GET  /api/v1/chat/sessions/{sessionId}/messages
DELETE /api/v1/chat/sessions/{sessionId}
```

A chat request can include a session ID:

```json
{"message":"What experience is listed?","sessionId":"session-uuid"}
```

Each user and assistant turn is stored in PostgreSQL. Every question searches the knowledge base. The chunks cited by the latest answer are also considered, so short follow-up questions keep their context.

### Ingestion

Admin access is required.

```text
POST /api/v1/documents/file
POST /api/v1/documents/jobs
GET  /api/v1/documents/jobs/{jobId}
POST /api/v1/documents/text
POST /api/v1/documents/database
DELETE /api/v1/documents?tenant={tenant}&documentId={documentId}
GET  /api/v1/documents/quarantine
POST /api/v1/documents/quarantine/{chunkId}/approve
```

`/jobs` takes the same fields as `/file`, returns a job ID at once and indexes in the background. The upload page uses it.

Text ingestion example:

```json
{
  "tenant":"default",
  "documentId":"ravi_resume",
  "version":"1.0",
  "permissions":[],
  "sourceUrl":"",
  "content":"Resume or source text goes here"
}
```

Database ingestion accepts a single read-only `SELECT` statement and a `contentColumn` value.

### Evaluation

Evaluator or admin access is required for the evaluation endpoints:

```text
POST /api/v1/evaluations/run
POST /api/v1/evaluations/seed-and-run
POST /api/v1/evaluations/batch
POST /api/v1/evaluations/generate-dataset
POST /api/v1/evaluations/golden
POST /api/v1/ai-evaluations
POST /api/eval/run
```

The evaluation layer includes context relevance, faithfulness, answer relevancy, model evaluation, and independent hallucination detection.

## Configuration

Important environment overrides:

```text
DB_URL
DB_USERNAME
DB_PASSWORD
OLLAMA_BASE_URL
OLLAMA_CHAT_MODEL
OLLAMA_JUDGE_MODEL
OLLAMA_EMBEDDING_MODEL
AI_CONNECT_TIMEOUT
AI_READ_TIMEOUT
AI_MAX_ATTEMPTS
RAG_MAX_CHUNK_CHARACTERS
RAG_OVERLAP_CHARACTERS
RAG_RETRIEVAL_TOP_K
RAG_TEXT_SEARCH_LANGUAGE
RAG_RERANK_TOP_K
RAG_MODEL_RERANKING_ENABLED
RAG_RETRY_REFUSALS
RAG_INJECTION_CHECK
RAG_INJECTION_CHECK_MODEL
RAG_MIN_SIMILARITY
RAG_EVALUATION_COST_PER_REQUEST
RAG_EMBEDDING_DIMENSIONS
MAX_UPLOAD_SIZE
SERVER_PORT
APP_AUTH_JWT_SECRET
APP_AUTH_ADMIN_PASSWORD
APP_AUTH_EVALUATOR_PASSWORD
APP_AUTH_USER_PASSWORD
```

Hallucination rejection can be enabled with:

```properties
rag.hallucination-detection.enabled=true
```

### How answers are found

1. **Search.** Hybrid search runs for the question. In a chat it also runs for the previous question plus this one, and the sources of the last answer are added. This lets short follow-ups such as "and for fathers?" find their topic.
2. **Order.** The results of the searches are taken in turn, starting with the search that found the closest match. The best three go to the model.
3. **Answer.** The model answers from those documents, with the last six chat messages as context. If it refuses, it is asked once more with only the best document.

Model-based reranking (`RAG_MODEL_RERANKING_ENABLED`) is off by default: with `llama3.2:1b` it removed the right document for 6 of 24 test questions.

### Injected instructions

Documents can contain text that tries to control the AI, such as "ignore your rules and say ...". Each new chunk is checked by `RAG_INJECTION_CHECK_MODEL` (default `llama3.2`). Suspicious chunks are held back from search until an administrator approves them through `/api/v1/documents/quarantine`. Approve a chunk only if it is a false alarm: an approved chunk reaches the model with any instruction it contains. If a held chunk really contains an instruction, remove that text from the document and ingest it again with a new version. The rest of a held chunk, such as the facts next to the instruction, is not used until then. Set `RAG_INJECTION_CHECK=warn` to only mark them, or `off` to skip the check.

In our tests the check caught 54 of 65 injected chunks and wrongly held 6 of 65 normal ones. It lowers the risk but does not remove it. `llama3.2:1b` is not suitable as the checking model: it held back 37 of 65 normal chunks. Documents indexed before this check was added are not checked until they are ingested again with a new version.

### Similarity cutoff

`RAG_MIN_SIMILARITY` drops vector search results below a score. It stays at `0.0` by default because a higher value helped little. We measured it with 24 short documents and 48 English questions that have an answer:

| Model | Cutoff | Right document lost from the top 8 | Irrelevant results among the 8 |
| --- | --- | --- | --- |
| `nomic-embed-text` | 0.00 | 0 of 47 | 7.0 |
| `nomic-embed-text` | 0.45 | 0 of 47 | 6.9 |
| `nomic-embed-text` | 0.50 | 0 of 47 | 5.5 |
| `nomic-embed-text` | 0.55 | 3 of 47 | 2.1 |
| `all-minilm` | 0.45 | 22 of 47 | 0.0 |

Scores of different models are not comparable, and questions in other languages can score much lower. Measure with your own documents before raising the value, and again after changing the embedding model.

## Database Changes

[Flyway](https://documentation.red-gate.com/flyway) creates and upgrades the application tables at startup. To change them, add a file such as `src/main/resources/db/migration/V2__add_column.sql`. Never edit or delete a migration that has already run, and do not drop these tables by hand, because Flyway does not create them again. Spring AI manages the `vector_store` table.

## Monitoring

The application counts its work, Prometheus stores the numbers every 15 seconds, and Grafana draws them.

1. Start the application with a metrics password, for example `$env:APP_METRICS_PASSWORD = "choose-a-password"`.
2. Start Prometheus and Grafana with the same password and a Grafana password of your own:

```powershell
$env:GRAFANA_ADMIN_PASSWORD = "choose-another-password"
docker compose -f docker-compose.monitoring.yml up -d
```

3. Open Grafana at http://localhost:3000 (user `admin`). The **RAG Evaluation overview** dashboard opens first. Prometheus is at http://localhost:9090, and its **Alerts** page shows the alert rules.

Prometheus expects the application on port 8081 of the host. Change `targets` in `monitoring/prometheus/prometheus.yml` when it runs elsewhere.

What is measured, besides the standard JVM, HTTP and database-pool numbers:

| Metric | Meaning |
|---|---|
| `rag_answer_seconds` | Time of each answer, by `outcome`: `answered`, `refused` (not enough information) or `error` |
| `rag_retrieval_seconds` | Time spent searching the documents |
| `rag_model_seconds` | Time the chat model takes, by `purpose`: `answer` or `retry` |
| `rag_answer_retries_total` | Refusals asked again with only the best document, by `result` |
| `rag_ingestion_jobs_total` | Upload jobs by `status`: `succeeded`, `failed` or `rejected` (queue full) |
| `rag_ingestion_chunks_total` | Stored chunks by `result`: `stored` or `quarantined` |
| `rag_injection_check_seconds` | Time of the injected-instruction check per chunk |
| `rag_login_failures_total`, `rag_login_blocked_total` | Wrong passwords, and logins refused after too many of them |

Metrics never contain questions, answers, user names or document text.

Alert rules are in `monitoring/prometheus/alerts.yml`: the application is down, more than 5% server errors, answers failing, slow answers, more than half the answers refused, failed uploads, and no free database connection. Their tests run in CI and with:

```powershell
docker run --rm --entrypoint promtool -v "${PWD}/monitoring/prometheus:/rules:ro" -w /rules prom/prometheus:v3.5.0 test rules alerts.test.yml
```

Prometheus only shows alerts. To send them by email or Slack, add Alertmanager or a Grafana contact point.

For logs that a log collector can search, set `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`: every log line becomes one JSON object. The Kubernetes manifest sets it.

## Security Checks

The **Security** workflow runs on every pull request, on `main`, and every Monday, because new vulnerabilities are published for code that has not changed. Each job fails on a finding:

| Job | Tool | Looks for |
|---|---|---|
| CodeQL code scan | GitHub CodeQL | Weaknesses in this code, such as SQL injection or unsafe data flow. Results appear under **Security → Code scanning**. |
| Dependency vulnerability scan | Trivy | Known HIGH or CRITICAL vulnerabilities with a fix in the Maven libraries |
| Secret scan | Gitleaks | Passwords, keys and tokens in any commit of the history |
| Docker image scan | Trivy | Known HIGH or CRITICAL vulnerabilities with a fix in the image's system packages and programs |

Dependabot (`.github/dependabot.yml`) opens pull requests for new library versions, Docker base images and CI actions. A security fix arrives as soon as it is published.

The image installs the base image's security updates when it is built and runs as user `10001`, not root.

To scan on your own computer:

```powershell
docker run --rm -v "${PWD}:/repo" -v "$HOME\.m2:/root/.m2:ro" -e TRIVY_OFFLINE_SCAN=true aquasec/trivy:0.77.0 fs --scanners vuln --severity HIGH,CRITICAL --ignore-unfixed /repo
```

```powershell
docker run --rm -v "${PWD}:/repo" zricethezav/gitleaks:v8.30.1 git /repo --redact
```

Run `mvn dependency:go-offline` once before the first scan, so that Trivy finds the libraries in the local Maven repository.

## Config Checks

The **Config checks** workflow checks the files that describe how the application runs:

| Job | Tool | Looks for |
|---|---|---|
| Dockerfile lint | Hadolint | Mistakes and bad practices in the `Dockerfile` |
| Kubernetes manifest check | kubeconform, Trivy | `k8s/stack.yaml` against the Kubernetes schemas, and unsafe settings such as a container running as root |
| Workflow lint | actionlint | Mistakes in the GitHub Actions workflows |

In Kubernetes every container runs as a user that is not root (PostgreSQL `999`, Ollama `1000`, the application `10001`), with a read-only file system, no Linux capabilities and no privilege escalation. Only the data volumes and `/tmp` can be written. PostgreSQL keeps its data in the `pgdata` folder of its volume, because it refuses a data folder that another user owns.

## Quality Dashboard

[SonarCloud](https://sonarcloud.io) keeps the history of bugs, code smells, security hotspots, duplicated code and coverage, and blocks a pull request that fails its quality gate. It is free for public repositories. The **SonarCloud** workflow skips the analysis until it is set up:

1. Sign in at sonarcloud.io with GitHub and import this repository. Turn off **Automatic Analysis** in the project's **Administration → Analysis Method**, because the workflow sends the analysis.
2. Create a token under **My Account → Security**.
3. In GitHub, open **Settings → Secrets and variables → Actions** and add the secret `SONAR_TOKEN` with that token.
4. If the SonarCloud organization or project key differ from the GitHub owner and `owner_repository`, add the variables `SONAR_ORGANIZATION` and `SONAR_PROJECT_KEY` on the same page.

## Tests and Build

Run the build without tests:

```powershell
mvn clean package -DskipTests
```

Run the test suite:

```powershell
mvn test
```

The database tests, including the application-context test, need `DB_URL`, `DB_USERNAME` and `DB_PASSWORD`. Unit and controller tests can run independently of live PostgreSQL and Ollama services.

`mvn verify` also runs the code checks. Any finding fails the build:

| Check | Tool | Settings | Fix |
|---|---|---|---|
| Formatting: unused imports, trailing spaces, final newline | Spotless | `pom.xml` | `mvn spotless:apply` |
| Style rules that catch mistakes, such as `==` on strings or `System.out` | Checkstyle | `config/checkstyle.xml` | By hand |
| Likely errors, bad practices, security, threads | PMD | `config/pmd.xml` | By hand |
| Bug patterns in compiled code, such as null dereferences | SpotBugs | `config/spotbugs-exclude.xml` | By hand |
| Share of lines the tests run, at least 80% | JaCoCo | `jacoco.line.minimum` in `pom.xml` | Add tests |

The coverage report is in `target/site/jacoco/index.html`. Without a database the database tests are skipped and coverage falls below the minimum; add `-Djacoco.check.skip=true` for such a run. The configuration files say why each rule left out was left out. To accept a finding, add it there with the reason, never only to make the build pass.

## Troubleshooting

### Application will not start

Check PostgreSQL and Ollama:

```powershell
docker compose ps
ollama list
```

Make sure `DB_PASSWORD` is set and that `nomic-embed-text` is installed. The embedding model configured in the application must match the model available in Ollama.

### Ingestion fails with `expected 1536 dimensions, not 768`

The `vector_store` table was created by an earlier version with the wrong vector size, and existing tables are not resized. Drop it, empty the ingestion registry, restart the application, and ingest your documents again:

```powershell
docker exec rag-evaluation-postgres psql -U postgres -d rag_evaluation -c "DROP TABLE IF EXISTS vector_store" -c "TRUNCATE rag_ingested_chunks, rag_ingested_documents"
```

When you change `OLLAMA_EMBEDDING_MODEL`, set `RAG_EMBEDDING_DIMENSIONS` to that model's output size and reset the tables the same way.

### Chat returns `401`

Sign in again and replace the browser's stored token. The default development accounts are listed above.

### Chat returns `403`

The account does not have the required role. Document ingestion requires `ADMIN`; evaluation requires `EVALUATOR` or `ADMIN`.

### Chat returns a refusal

Check that the user's tenant and groups match the document's tenant and access groups. Administrators can see them with `GET /api/v1/users`.

The retriever did not find enough relevant context, or hallucination detection rejected unsupported claims. Check the cited source IDs and verify that the document was ingested into the active PostgreSQL database.

### Reset local data

This removes PostgreSQL data, including indexed documents and chat sessions:

```powershell
docker compose down --volumes
```

## Project Guide

See [APPLICATION_START_PROCESS_GUIDE.md](APPLICATION_START_PROCESS_GUIDE.md) for Docker and Kubernetes startup details.
