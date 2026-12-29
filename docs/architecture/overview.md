[Documentation](../README.md) / Architecture

# Architecture overview

This section is for people who read or change StagePost's code. It explains how the parts are built and why.

| Page | About |
| --- | --- |
| This page | Modules, packages, the rules that hold everywhere |
| [Engine](engine.md) | Reading and checking workflow files, moves, conditions |
| [Starts and moves](starts-and-moves.md) | What happens in one transaction |
| [Delivery](delivery.md) | From the last approval to the acknowledgement |
| [Tables](database.md) | The database |
| [Login and access](login-and-access.md) | Who is calling, what they may see, the audit log |
| [Inside the SDK](sdk.md) | The starter |

## Modules

```mermaid
flowchart TD
    server[stagepost-server] --> api[stagepost-api]
    server --> core[stagepost-core]
    server --> engine[stagepost-engine]
    engine --> core
    sdk[stagepost-spring-boot-starter] --> api
```

| Module | Holds | Must not hold |
| --- | --- | --- |
| `stagepost-api` | The requests, answers and events of REST and Kafka, and `ErrorCode` | Anything else. It is part of every team's application |
| `stagepost-core` | One record per table, enums, repository interfaces | Logic, SQL, Spring |
| `stagepost-engine` | Reading, checking and running workflow files | Spring, database, Kafka |
| `stagepost-server` | The application: REST, pages, services, SQL, Kafka. The migrations are in `config/db/migration` and become part of its jar | Rules of workflows. They belong in the engine |
| `stagepost-spring-boot-starter` | The SDK | `core`, `engine` or `server` |

The SDK does not depend on `stagepost-core`, so StagePost's tables never become part of another team's application. The engine has no Spring, so its tests need no container.

## Packages of the server

Below `com.stagepost.server`:

| Package | Job |
| --- | --- |
| `definition` | Registering applications, uploading and publishing workflows, a cache of parsed files |
| `instance` | Starting, moving, cancelling and reading instances |
| `outbox` | Writing events, sending them, creating topics |
| `delivery` | Acknowledgements, missing answers, retry and close |
| `audit` | The audit log |
| `security` | Login, `Caller`, `AccessRules` |
| `web` | REST controllers, `ProblemHandler` for errors, `BodyLimitFilter` for the size of requests |
| `page` | The pages, with Thymeleaf |
| `error`, `json`, `sql` | Small helpers for the others |

- Services own the transactions. Controllers and repositories never start one.
- REST controllers and pages call the same services. Neither contains rules.
- SQL is written by hand with `JdbcClient`. There is no JPA, because the locks matter and should be easy to see.

## Rules that hold everywhere

- A new workflow is a new file. No state, action or role of a workflow appears in the code or in the tables.
- One move is one transaction, with the instance locked.
- Delivery may repeat. The save must not.
- Record data never goes into logs, errors or the audit log. Classes that hold data leave it out of `toString()`.
- A published version of a workflow never changes, so a parsed file can stay in memory for ever.

## Prepared for later

`starter_type`, `actor_type` and `on_behalf_of` are in the tables, but version 1 always writes `PERSON` for a person and leaves `on_behalf_of` empty. They are meant for software agents that act for a person, in a later version. The current state is a row of its own instead of a column, so that parallel branches can be added.

---

Previous: [Limits](../reference/limits.md) | Next: [Engine](engine.md)
