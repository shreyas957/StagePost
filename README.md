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

StagePost is then on http://localhost:8080. Sign in as `admin` with the password `secret`.

Next, [run your first workflow](docs/getting-started/run-your-first-workflow.md): approve a loan with the test people. If something does not start, see [Run StagePost](docs/getting-started/run-stagepost.md).

## Documentation

**[Read the documentation](docs/README.md)**, or go straight to:

- [What StagePost is](docs/introduction/what-is-stagepost.md)
- [Write a workflow](docs/workflows/write-a-workflow.md)
- [Connect an application](docs/getting-started/connect-an-application.md)
- [Server settings](docs/operations/configuration.md)
- [Architecture](docs/architecture/overview.md)
- [Build and test](docs/contributing/build-and-test.md)

## Modules

| Module | Holds |
| --- | --- |
| `stagepost-api` | Classes for REST and Kafka |
| `stagepost-core` | Types and repository interfaces |
| `stagepost-engine` | Reads, checks and runs workflow files. Plain Java |
| `stagepost-server` | The application: REST, pages, SQL, Kafka |
| `stagepost-spring-boot-starter` | The SDK for teams' applications |
