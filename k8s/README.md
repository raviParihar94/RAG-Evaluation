# Kubernetes deployment

Create the database secret outside version control before applying the stack:

```powershell
kubectl create namespace rag-evaluation
kubectl create secret generic postgres-secret -n rag-evaluation `
  --from-literal=POSTGRES_DB=rag_evaluation `
  --from-literal=POSTGRES_USER=postgres `
  --from-literal=POSTGRES_PASSWORD=$env:DB_PASSWORD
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

Set the password first in the current shell:

```powershell
$env:DB_PASSWORD = "your-local-password"
```

For Docker Compose, set `DB_PASSWORD` before starting:

```powershell
$env:DB_PASSWORD = "your-local-password"
docker compose up -d
```
