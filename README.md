# StagePost

StagePost moves a record through a workflow and gives it back when it is finished.

A team describes its workflow in a YAML file: the states, who may act in each one, and what they may change. People approve, ask or decline on StagePost's pages. When the workflow ends well, StagePost sends the finished record over Kafka, and the team's application saves it in its own database, once. A new workflow is a new file, not new code.

```mermaid
flowchart LR
    app[Team's application<br/>with the SDK] -- starts a workflow, REST --> sp[StagePost]
    people[People in a browser] -- approve, ask, decline --> sp
    sp -- finished record, Kafka --> app
    app -- saved, Kafka --> sp
```

**V1 is for test data only.** Nothing is encrypted in the database or in Kafka, and the login settings in this repository are public.

## Run it

You need Java 21 and Docker. In the project's folder, in PowerShell:

```powershell
docker compose up -d --wait
.\mvnw.cmd package
java -jar stagepost-server\target\stagepost-server-0.0.1-SNAPSHOT.jar
```

On Linux or macOS, use `./mvnw package` and `/` in the path.

Compose starts PostgreSQL (port 5433), Kafka (9092) and Keycloak (8180) with test people. StagePost itself is on http://localhost:8080. Everyone's password is `secret`.

If PostgreSQL refuses the user `stagepost_app`, its volume is older than that user. `docker compose down -v` deletes the local database, and the next start creates it again.

## Try it

Use one private window per person, or sign out in between.

1. **`admin`** opens *Workflows* and registers an application: key `lending`, client ID `lending-service`, role `LENDING_OWNER`.
2. **`lending-owner`** opens *Workflows*, chooses *Upload a workflow*, and pastes [loan-application.yaml](stagepost-engine/src/test/resources/workflows/loan-application.yaml) under the name `loan-application`.
3. **`admin`** opens that version and publishes it.
4. Start a loan. Normally the team's application does this through the SDK. By hand, for `officer1`:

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

5. **`officer2`** finds it in *My inbox* and accepts it. `officer1` cannot, because they started it.
6. **`analyst`** enters a risk score and chooses *done*. Loans over 500,000 then go to the committee.
7. **`committee1`** and **`committee2`** both approve. The loan is now `DELIVERING`: it waits for the lending application to save it. Without one, it becomes `DELIVERY_FAILED` after 15 minutes, and a person can send it again.

To build the application that receives it, follow [Using the SDK](docs/sdk-guide.md).

## Build and test

| Command | Does | Needs Docker |
| --- | --- | --- |
| `.\mvnw.cmd package` | Builds everything and runs the fast tests | No |
| `.\mvnw.cmd verify` | Also runs the tests with a real PostgreSQL, Kafka and Keycloak | Yes |
| `.\mvnw.cmd package -DskipTests` | Only builds | No |

## Modules

| Module | Holds |
| --- | --- |
| `stagepost-api` | Classes for REST and Kafka |
| `stagepost-core` | Types and repository interfaces |
| `stagepost-engine` | Reads, checks and runs workflow files. Plain Java |
| `stagepost-server` | The application: REST, pages, SQL, Kafka |
| `stagepost-spring-boot-starter` | The SDK for teams' applications |

## Read more

- [Using the SDK](docs/sdk-guide.md): connect an application
- [Login setup](docs/login-setup.md): the test people, and how to connect your own login provider
- [System design](docs/system-design.md), [flows](docs/flows.md) and [database design](docs/database-design.md)
- [Decisions](docs/open-questions.md) and [plan](docs/plan.md)
