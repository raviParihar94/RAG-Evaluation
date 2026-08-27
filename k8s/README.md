# Kubernetes deployment

Create the database secret outside version control before applying the stack:

```powershell
kubectl create namespace rag-evaluation
kubectl create secret generic postgres-secret -n rag-evaluation `
  --from-literal=POSTGRES_DB=rag_evaluation `
  --from-literal=POSTGRES_USER=postgres `
  --from-literal=POSTGRES_PASSWORD=$env:DB_PASSWORD
kubectl apply -f k8s/stack.yaml
```

Set the password first in the current shell:

```powershell
$env:DB_PASSWORD = "your-local-password"
```

For Docker Compose, set `DB_PASSWORD` before starting:

```powershell
$env:DB_PASSWORD = "your-local-password"
docker compose up -d
```
