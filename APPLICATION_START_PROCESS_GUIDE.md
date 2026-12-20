# Application Start Process Guide

This guide covers every supported way to run the RAG Evaluation application locally: Java with Docker PostgreSQL, containers only, and Docker Desktop Kubernetes.

## Prerequisites

Install and start the following tools:

- JDK 21 or newer (when running Maven locally)
- Docker Desktop, including its Kubernetes feature for the Kubernetes scenario
- Maven (or the included Maven wrapper)
- `kubectl` for Kubernetes

Check them in PowerShell:

```powershell
java -version
docker version
kubectl version --client
```

The project targets Java 21. If Maven selects an older JDK, set it for the current shell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-26.0.2"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
mvn -v
```

## Required environment variables

Choose a strong local PostgreSQL password. Do not commit it to the repository.

```powershell
$env:DB_PASSWORD = "replace-with-a-local-password"
```

Optional model settings:

```powershell
$env:OLLAMA_BASE_URL = "http://localhost:11434"
$env:OLLAMA_CHAT_MODEL = "llama3.2:1b"
$env:OLLAMA_EMBEDDING_MODEL = "nomic-embed-text"
```

## Scenario 1: Local Java application with Docker PostgreSQL

Use this for everyday development. Docker runs PostgreSQL with pgvector; the Spring Boot application runs from your shell.

Start the database:

```powershell
docker compose up -d
docker compose ps
```

Wait until the `postgres` service is healthy, then start the application:

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

The application listens on `http://localhost:8081`.

If Ollama is not already running on the host, start it and download the configured models:

```powershell
ollama serve
ollama pull llama3.2:1b
ollama pull nomic-embed-text
```

Run `ollama serve` in a separate terminal. Stop the Java app with `Ctrl+C`. Stop only the database containers with:

```powershell
docker compose down
```

To also delete the local database volume (all locally indexed documents will be lost):

```powershell
docker compose down --volumes
```

## Scenario 2: Docker containers only

The Compose file supplies PostgreSQL only. Build and run the application image alongside it:

```powershell
docker build --tag rag-evaluation-demo:latest .
docker compose up -d
docker run --rm --name rag-evaluation-app --network rag-evaluation-demo-app_default --publish 8081:8081 `
  --env DB_URL=jdbc:postgresql://postgres:5432/rag_evaluation `
  --env DB_USERNAME=postgres `
  --env DB_PASSWORD=$env:DB_PASSWORD `
  --env APP_AUTH_ADMIN_PASSWORD=$env:APP_AUTH_ADMIN_PASSWORD `
  --env APP_AUTH_EVALUATOR_PASSWORD=$env:APP_AUTH_EVALUATOR_PASSWORD `
  --env APP_AUTH_USER_PASSWORD=$env:APP_AUTH_USER_PASSWORD `
  --env OLLAMA_BASE_URL=http://host.docker.internal:11434 `
  --env OLLAMA_CHAT_MODEL=llama3.2:1b `
  --env OLLAMA_EMBEDDING_MODEL=nomic-embed-text `
  rag-evaluation-demo:latest
```

To debug locally, add these options before the image name. Never enable them on a shared or public host:

```powershell
--publish 127.0.0.1:5005:5005 --env JAVA_TOOL_OPTIONS=-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005
```

This assumes Ollama runs on the host. Start it and pull models as shown in Scenario 1 before starting the application container.

Stop the application container with `Ctrl+C`, then stop Docker Compose services:

```powershell
docker compose down
```

## Scenario 3: Docker Desktop Kubernetes

Use this to run PostgreSQL, Ollama, and the application inside Kubernetes.

Confirm Docker Desktop Kubernetes is selected and ready:

```powershell
kubectl config current-context
kubectl get nodes
```

Build the application image into Docker Desktop's local image store:

```powershell
docker build --tag rag-evaluation-demo:latest .
```

Create the namespace and database secret. Run this before applying the stack. Reuse the same password if an existing PostgreSQL persistent volume is present.

```powershell
kubectl create namespace rag-evaluation --dry-run=client -o yaml | kubectl apply -f -
kubectl create secret generic postgres-secret --namespace rag-evaluation `
  --from-literal=POSTGRES_DB=rag_evaluation `
  --from-literal=POSTGRES_USER=postgres `
  --from-literal=POSTGRES_PASSWORD=$env:DB_PASSWORD `
  --dry-run=client -o yaml | kubectl apply -f -
$bytes = New-Object byte[] 48
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
# Set the three APP_AUTH_..._PASSWORD variables to strong passwords first
kubectl create secret generic app-auth-secret --namespace rag-evaluation `
  --from-literal=JWT_SECRET=$([Convert]::ToBase64String($bytes)) `
  --from-literal=ADMIN_PASSWORD=$env:APP_AUTH_ADMIN_PASSWORD `
  --from-literal=EVALUATOR_PASSWORD=$env:APP_AUTH_EVALUATOR_PASSWORD `
  --from-literal=USER_PASSWORD=$env:APP_AUTH_USER_PASSWORD
kubectl apply -f k8s/stack.yaml
```

Wait for all deployments:

```powershell
kubectl rollout status deployment/postgres --namespace rag-evaluation --timeout=120s
kubectl rollout status deployment/ollama --namespace rag-evaluation --timeout=10m
kubectl rollout status deployment/rag-evaluation-app --namespace rag-evaluation --timeout=120s
kubectl get pods,services --namespace rag-evaluation -o wide
```

Ollama downloads its models during its initial start. The first Kubernetes run can therefore take several minutes.

Expose the app locally:

```powershell
kubectl port-forward service/rag-evaluation-app 8081:8081 --namespace rag-evaluation
```

Keep that terminal open, then access the application at `http://localhost:8081`.

Stop the port-forward with `Ctrl+C`. To remove the Kubernetes deployment and its data:

```powershell
kubectl delete namespace rag-evaluation
```

## Port 8081 is already in use

Find the process currently listening on port 8081:

```powershell
Get-NetTCPConnection -LocalPort 8081 -State Listen | Select-Object LocalAddress, LocalPort, OwningProcess
Get-Process -Id <OwningProcess>
```

Only after confirming it is a process you intend to stop:

```powershell
Stop-Process -Id <OwningProcess>
```

Then restart the selected scenario. For Kubernetes, rerun the `kubectl port-forward` command.

## Verification

The application uses POST endpoints. A `405 Method Not Allowed` response confirms that the server is reachable at this route:

```powershell
curl.exe -i http://localhost:8081/api/v1/evaluations/run
```

Check Kubernetes status and logs:

```powershell
kubectl get pods --namespace rag-evaluation
kubectl logs deployment/rag-evaluation-app --namespace rag-evaluation --tail=100
kubectl logs deployment/ollama --namespace rag-evaluation --tail=100
kubectl logs deployment/postgres --namespace rag-evaluation --tail=100
```

Check Docker logs:

```powershell
docker compose logs --tail=100 postgres
docker logs rag-evaluation-app
```

## Common issues

### Maven reports `release version 21 not supported`

Maven is using an older JDK. Set `JAVA_HOME` and `Path` to JDK 21 or newer as shown in the prerequisites, then rerun Maven.

### Kubernetes app fails with PostgreSQL password authentication

PostgreSQL keeps its original password in the persistent volume. The Kubernetes secret must use that same password. Either restore the original `DB_PASSWORD` and recreate `postgres-secret`, or delete the namespace and create a fresh deployment only when its data may be discarded.

### Kubernetes uses an older local `latest` image

Rebuild the image, then restart the application deployment:

```powershell
docker build --tag rag-evaluation-demo:latest .
kubectl rollout restart deployment/rag-evaluation-app --namespace rag-evaluation
kubectl rollout status deployment/rag-evaluation-app --namespace rag-evaluation --timeout=120s
```

If Docker Desktop still retains a stale image, remove the Kubernetes namespace and redeploy it only if deleting the local Kubernetes data is acceptable.
