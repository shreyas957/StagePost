[Documentation](../README.md) / Getting started

# Run your first workflow

You take a loan of 620,000 from the start to its last approval. You play all the people yourself.

StagePost must be [running](run-stagepost.md). Everyone's password is `secret`. To be several people at the same time, use one private browser window for each, or sign out in between.

```mermaid
flowchart LR
    a[admin<br/>registers the application] --> b[lending-owner<br/>uploads the workflow]
    b --> c[admin<br/>publishes it]
    c --> d[the lending application<br/>starts a loan]
    d --> e[officer2<br/>accepts]
    e --> f[analyst<br/>adds a risk score]
    f --> g[committee1 and committee2<br/>approve]
```

## 1. Register an application

StagePost only takes records from applications it knows.

1. Sign in at <http://localhost:8080> as **`admin`** and open **Workflows**.
2. Under **Register an application**, enter:

   | Field | Value |
   | --- | --- |
   | Key, such as lending | `lending` |
   | Client ID that the application signs in with | `lending-service` |
   | Role of the people who may upload its workflows | `LENDING_OWNER` |
   | Host of the application's own pages, if records link to them | leave it empty |

3. Choose **Register**.

## 2. Upload a workflow

1. Sign in as **`lending-owner`** and open **Workflows**.
2. Under `lending`, choose **Upload a workflow**.
3. Enter the name `loan-application`.
4. Paste the whole content of [loan-application.yaml](../../stagepost-engine/src/test/resources/workflows/loan-application.yaml).
5. Choose **Check and save**.

StagePost checks the file and keeps it as a *draft*. If something were wrong, you would see each problem with its line.

## 3. Publish it

1. As **`admin`**, open **Workflows** and choose `loan-application`.
2. Choose **Publish**.

The one who uploads a file can never publish it. That is why this takes two people.

## 4. Start a loan

Normally the lending application does this. Here you do it by hand, in the application's name and for the loan officer `officer1`.

On Windows, in PowerShell:

```powershell
$login = @{ grant_type = 'client_credentials'; client_id = 'lending-service'; client_secret = 'lending-service-dev-secret' }
$token = (Invoke-RestMethod -Method Post -Body $login `
  http://localhost:8180/realms/stagepost/protocol/openid-connect/token).access_token

$loan = @{
  workflow  = 'loan-application'
  recordKey = 'LOAN-1'
  starterId = '00000000-0000-4000-8000-000000000001'
  data      = @{ amount = 620000; country = 'SG'; product = 'HOME' }
}
Invoke-RestMethod -Method Post -ContentType 'application/json' -Body ($loan | ConvertTo-Json) `
  -Headers @{ Authorization = "Bearer $token"; 'Idempotency-Key' = [guid]::NewGuid().ToString() } `
  http://localhost:8080/api/v1/instances
```

On Linux or macOS, with `curl` and `jq`:

```bash
token=$(curl -s http://localhost:8180/realms/stagepost/protocol/openid-connect/token \
  -d grant_type=client_credentials -d client_id=lending-service \
  -d client_secret=lending-service-dev-secret | jq -r .access_token)

curl -s http://localhost:8080/api/v1/instances \
  -H "Authorization: Bearer $token" -H "Idempotency-Key: loan-1-first-start" \
  -H "Content-Type: application/json" -d '{
    "workflow": "loan-application",
    "recordKey": "LOAN-1",
    "starterId": "00000000-0000-4000-8000-000000000001",
    "data": { "amount": 620000, "country": "SG", "product": "HOME" }
  }'
```

The answer says where the loan is now:

```json
{
  "instanceId": "816f1563-f3a8-4750-8e9a-71eb4298cc42",
  "status": "RUNNING",
  "state": "document-check",
  "visit": 1,
  "revision": 1
}
```

`starterId` is the ID of `officer1` in the login provider, not the user name.

## 5. Take it to the end

| Sign in as | Do this | The loan is then in |
| --- | --- | --- |
| `officer1` | Look in **My inbox**. The loan is not there, because you started it. It is under **My records** | `document-check` |
| `officer2` | Open it from **My inbox** and choose **accept** | `credit-review` |
| `analyst` | Enter a `riskScore`, such as `42`, and choose **done** | `committee` |
| `committee1` | Choose **approve**. Two people are needed, so the loan stays | `committee` |
| `committee2` | The button now says "1 of 2 people so far". Choose **approve** | `approved` |

Between `credit-review` and `committee` the loan went through `size-check`. That state is a condition: loans over 500,000 go to the committee. The history on the record's page shows it.

`analyst` also has the committee's role, but cannot approve this loan. The file says `notBy: [STARTER, credit-review]`: nobody may approve what they reviewed themselves.

## 6. What happens now

The status is `DELIVERING`. StagePost has sent the loan to the lending application and waits for an answer. There is no lending application yet, so after 15 minutes the status becomes `DELIVERY_FAILED`, with the code `NO_ACK`. Nothing is lost.

Next: [connect an application](connect-an-application.md). It receives this loan as soon as it starts.

---

Previous: [Run StagePost](run-stagepost.md) | Next: [Connect an application](connect-an-application.md)
