# StagePost

Workflow service. A team defines a workflow in YAML; StagePost moves one record through its states, then delivers the finished record to the team's app over Kafka. The app connects through an SDK (Spring Boot starter).

Full spec: "Workflow service design doc.md" ("the doc" below), kept in the StagePost project files, not in this folder. Read only the section a task needs.

## Stack

Java 21, Spring Boot 4.2, Maven multi-module, PostgreSQL + Flyway, `JdbcClient` (no JPA), Spring Kafka, JEXL 3.7+, Spring Security + Keycloak (OIDC), Thymeleaf, JUnit + Testcontainers.

## Modules

The root `stagepost` project has no code: parent POM, Maven wrapper, `compose.yaml`. Group ID `com.stagepost`.

- `stagepost-api` (`com.stagepost.api`): REST and Kafka request, response and event classes, nothing else. Other teams get this jar through the SDK. Depends on no other module
- `stagepost-core` (`com.stagepost.core`): types, enums, entities as plain records, repository interfaces. No logic, SQL or Spring. Depends on no other module
- `stagepost-engine` (`com.stagepost.engine`): YAML reading, checks, moves, conditions. No Spring, database or Kafka. Depends on core
- `stagepost-spring-boot-starter` (`com.stagepost.sdk`): the SDK. Depends on api only, never on core, engine or server, so entities stay out of other teams' apps
- `stagepost-server` (`com.stagepost.server`): the runnable app. Controllers, SQL repositories, migrations; packages `definition`, `instance`, `delivery`, `audit`, `security`, `web`. Depends on api, core and engine

Sample apps are not part of this project. Where the doc's module layout or samples differ, this file wins.

## Working rules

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

## V1 plan

`[ ]` not done, `[x]` done. Tick a task only when its tests pass. Work in order; a milestone is done when its "Done when" is true.

### 1. Skeleton
- [ ] 1.0 Git repository
- [x] 1.1 Parent POM and Maven modules
- [ ] 1.2 `compose.yaml` with PostgreSQL, Kafka, Keycloak (has only PostgreSQL now). Pin image versions here and in `TestcontainersConfiguration`: `latest` gives PostgreSQL 19, Flyway is verified up to 18
- [ ] 1.3 Keycloak dev realm: test users, roles, two test calling services
- [ ] 1.4 Server starts with Flyway connected to PostgreSQL (startup test removed for now at Shreyas's request; ask before adding it back)
- [ ] 1.5 OIDC login for people, client credentials for services, roles read from the token
- [ ] Done when: a signed-in user reaches a protected endpoint

### 2. Engine
- [ ] 2.1 Both workflow files from the doc as engine test resources
- [ ] 2.2 Definition classes and YAML reader
- [ ] 2.3 Draft checks: all refusals and warnings in "Draft and publish"
- [ ] 2.4 `StateHandler` for `TASK`, `CHOICE`, `END`; first test: `check` + `approve` leads to `approved`
- [ ] 2.5 Task rules: `role`, `notBy`, `edit`, `requires`, `comment`, `people`, fresh visits in loops
- [ ] 2.6 `ConditionEvaluator` with locked-down JEXL, plus tests that try to escape it
- [ ] Done when: tests move a record through the loan and beneficiary files in memory

### 3. Instances
- [ ] 3.1 Migrations: all tables, the doc's unique indexes, insert-only rights on `audit_log`
- [ ] 3.2 Register calling services (`POST /api/v1/clients`); load the doc's two workflows as published until 6.1 exists
- [ ] 3.3 Start: field checks, 256 KB limit, idempotency key, one open instance per record
- [ ] 3.4 Take an action: the seven-step move, with row lock and revisions
- [ ] 3.5 Read instance, history and inbox; cancel
- [ ] 3.6 Hash-chained audit log
- [ ] 3.7 Access rules and all error codes
- [ ] 3.8 Tests: two people acting at once, stale visit, failed condition leaves the record unmoved
- [ ] Done when: different users move a real record through the API

### 4. Delivery and SDK
- [ ] 4.1 Outbox publisher: every second, single publisher by advisory lock
- [ ] 4.2 Event and ack topics per client, keyed by `instanceId`; `DELIVER` and `ENDED` events
- [ ] 4.3 Acknowledgement listener and status changes
- [ ] 4.4 SDK start: `workflows.start`, service login, starter ID, idempotent retry
- [ ] 4.5 SDK receive: `@OnDelivered`, `@OnEnded`, `workflow_inbox`, acknowledgement after commit
- [ ] 4.6 Test calling service inside the SDK's tests, with its own database
- [ ] Done when: an approved loan is saved in the test calling service's database

### 5. Failures
- [ ] 5.1 SDK: 3 save retries, then `FAILED`; `RecordChangedException` gives `CONFLICT`
- [ ] 5.2 15 minutes without an acknowledgement gives `DELIVERY_FAILED` / `NO_ACK`; late acknowledgements
- [ ] 5.3 Retry and close endpoints, with their limits (not the starter; no close on `NO_ACK`)
- [ ] 5.4 Tests: Kafka down, app killed before its acknowledgement, same delivery sent 10 times
- [ ] Done when: every "Safe delivery" test in the doc passes

### 6. Publishing
- [ ] 6.1 Upload a draft and publish a version; the publisher is not the uploader
- [ ] 6.2 Warnings accepted with a reason
- [ ] 6.3 `notify: true` sends `STATE_ENTERED`; SDK `@OnState`
- [ ] 6.4 Test: running instances finish on their old version
- [ ] Done when: a new workflow goes live without a restart, and every "Any workflow" test in the doc passes

### 7. Inbox pages
- [ ] 7.1 My inbox and My records
- [ ] 7.2 Record page: action buttons, `edit` inputs, history, old/new comparison, masked fields, checked page link
- [ ] 7.3 Workflows page: upload, check results, publish
- [ ] 7.4 Admin status page, without record data
- [ ] Done when: the doc's demo runs without calling the API by hand, with the test calling service from 4.6 as the lending system

### 8. Release
- [ ] 8.1 Test the beneficiary-change workflow end to end, including a version conflict
- [ ] 8.2 README and demo video
- [ ] Done when: a stranger can run the service from the README

### To confirm with Shreyas (the doc's assumptions)
- [ ] Everyone with a role in a workflow can see its records (before 3.5)
- [ ] One action per person per visit (before 3.1)
- [ ] The starter can cancel at any time while running (before 3.5)
- [ ] Limits: 3 save retries, 15 minutes, 256 KB (before 3.3)
