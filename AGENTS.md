# StagePost

Workflow service. A team defines a workflow in YAML; StagePost moves one record through its states, then delivers the finished record to the team's app over Kafka. The app connects through an SDK (Spring Boot starter).

Full spec: "Workflow service design doc.md" ("the doc" below), kept in the StagePost project files, not in this folder. Read only the section a task needs.

Documentation in `docs/`, more exact than the doc; start at `docs/README.md` and open only the page you need: `reference/` (API, errors, events, limits), `operations/configuration.md` (settings), `architecture/` (classes, transactions, tables, delivery, SDK). When behaviour changes, change its page in the same commit; each fact has one place. Working files in `docs/project/`: `plan.md` (all tasks in build order, with done marks), `open-questions.md` (Shreyas's decisions on gaps in the doc; ask about new gaps, do not assume).

## Stack

Java 21, Spring Boot 4.2, Maven multi-module, PostgreSQL + Flyway, `JdbcClient` (no JPA), Spring Kafka, JEXL 3.7+, Spring Security (any OpenID Connect provider; Keycloak only for local development), Thymeleaf, JUnit + Testcontainers.

## Modules

The root `stagepost` project has no code: parent POM, Maven wrapper, `compose.yaml`. Group ID `com.stagepost`.

- `stagepost-api` (`com.stagepost.api`): REST and Kafka request, response and event classes, nothing else. Other teams get this jar through the SDK. Depends on no other module
- `stagepost-core` (`com.stagepost.core`): types, enums, entities as plain records, repository interfaces. No logic, SQL or Spring. Depends on no other module
- `stagepost-engine` (`com.stagepost.engine`): YAML reading, checks, moves, conditions. No Spring, database or Kafka. Depends on core
- `stagepost-spring-boot-starter` (`com.stagepost.sdk`): the SDK. Depends on api only, never on core, engine or server, so entities stay out of other teams' apps
- `stagepost-server` (`com.stagepost.server`): the runnable app. Controllers, SQL repositories, migrations; packages `definition`, `instance`, `outbox`, `delivery`, `audit`, `security`, `web`, `page`. Depends on api, core and engine

Sample apps are not part of this project. Where the doc's module layout or samples differ, this file wins.

## Working rules

- Tasks live only in `docs/project/plan.md`. Read just the current milestone. Do the task Shreyas asks for, and mark it `[x]` there when its "Finished when" is true.
- Every new Java file starts its main type (or `package-info.java`) with Javadoc in this form. Never put record data or secrets in it. Do not change the author or date when editing later.

```java
/**
 * One or two sentences on what this type is for.
 *
 * <p>Created: YYYY-MM-DD
 *
 * @author name from `git config user.name` (never an AI tool)
 * @since current project version, without -SNAPSHOT
 */
```

- Commits and pushes: never add a `Co-Authored-By` line to a commit message.

## Rules that must hold

- A new workflow is a new file. Never put a workflow's state, action or role names in service code or tables.
- State types in v1: `TASK`, `CHOICE`, `END`. A new type is a new `StateHandler`.
- One move is one transaction with the instance row locked: move, revision, history, audit and outbox commit together or not at all.
- The current state is the active `state_visit` row, not an instance column. Actions carry `visit`; an old visit gets `STALE_VIEW`. Approvals never carry over to a new visit.
- Status is separate from state: `RUNNING`, `DELIVERING`, `DELIVERED`, `DELIVERY_FAILED`, `CONFLICT`, `CLOSED`, `CANCELLED`. The doc's transition table is the full list.
- Only fields in a state's `edit` can change. `notBy` is always enforced.
- Running instances stay on the workflow version they started with.
- JEXL: allowlist from `JexlPermissions.NONE`, `createExpression` only, plain maps only. A missing value is an error, not false.
- Delivery may repeat; the save must not. The SDK writes `workflow_inbox` in the same transaction as the team's save.
- People act with their own login; a calling service cannot act for them. Admins never see record data.
- Record data never goes in logs, errors or the audit log. `audit_log` is insert-only and hash-chained.
- REST and pages call the same service classes. Errors are `application/problem+json` with a `code`.
- Keep `starter_type`, `actor_type` and `on_behalf_of` from the first migration (for v2 agents).
- Test data only in v1: nothing is encrypted at rest.

Not in v1: AI agents, timers, webhooks, parallel branches, service calls, moving instances between versions, visual editor.
