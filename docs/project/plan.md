# V1 plan

The task list for StagePost, in build order. Take the first task without a mark. `[ ]` is not done, `[x]` is done. Mark a task only when everything after "Finished when" is true. A milestone is done when its last line is true.

Code comes first, login later. Until milestone 6 the caller comes from test headers ([why this is safe](../architecture/login-and-access.md#who-is-calling)).

The week numbers spread the base doc's rough estimate (20 weeks at 5 to 10 hours a week) over this order. Check them against the real pace after milestone 2.

```mermaid
flowchart LR
    m1[1 Skeleton<br/>week 1] --> m2[2 Engine<br/>2 to 4]
    m2 --> m3[3 Instances<br/>5 to 7]
    m3 --> m4[4 Delivery and SDK<br/>8 to 10]
    m4 --> m5[5 Failures<br/>11 to 12]
    m5 --> m6[6 Login<br/>13 to 14]
    m6 --> m7[7 Publishing<br/>15 to 16]
    m7 --> m8[8 Inbox pages<br/>17 to 18]
    m8 --> m9[9 Release<br/>19 to 20]
```

If time runs short, stop after milestone 6. The base doc says 5, but without login the rules on who may act protect nothing.

## 1. Skeleton

- [x] **1.0 Git repository.** `main` on GitHub, `shreyas957/StagePost`.
- [x] **1.1 Parent POM and Maven modules.**
- [x] **1.2 `compose.yaml`** with PostgreSQL 18 (port 5433) and Kafka 4.4.0 (port 9092).
- [x] **1.3 Database connection.** Flyway runs as the owner and the application as `stagepost_app`, which has fewer rights. An init script creates that user for Compose and for the tests.
  Finished when: the server starts against Compose, with Flyway and the application connected as different users. The startup test was removed at Shreyas's request; ask before adding it back.
- [x] **1.4 Error answers.** `ErrorCode` in `stagepost-api`, `ProblemHandler` in the server.
  Finished when: an unknown path and a broken body both answer `application/problem+json` with a `code`.
- [x] **1.5 Who is calling.** `Caller`, `CallerType` and `CurrentCaller`. In `src/test` only: a filter that reads `X-Dev-User`, `X-Dev-Roles` and `X-Dev-Client`, used by `TestStagePostServerApplication`.
  Finished when: a test shows the right `Caller` with headers and `NOT_SIGNED_IN` without them, and the built jar does not contain the filter.

**Milestone done when:** a caller with test headers reaches a protected endpoint, and one without gets 401.

## 2. Engine

Plain Java. No database, Spring or Kafka in this milestone.

- [x] **2.1 The first example file.** `beneficiary-change.yaml` from the base doc, a simple maker-checker, as a test resource of `stagepost-engine`. Shreyas chose it as the test workflow for now; the loan file is task 2.7. What maker-checker does not use is tested with a small file, `purchase-request.yaml`.
- [x] **2.2 Read a workflow file.** Definition records and `WorkflowReader` on SnakeYAML's node tree. It knows every setting from the start, also `notify`, `masked` and `oneAtATime`, which are used later.
  Finished when: both test files are read, and each of these is refused with its line number: repeated name, unknown setting, too large, alias. An action named `no` keeps its name.
- [x] **2.3 Conditions.** `ConditionEvaluator` with the [tested settings](../architecture/engine.md#conditions) and `ConditionArithmetic`.
  Finished when: every condition in the system design's problem table is refused or gives the right answer. Also refused: `getClass`, `new(...)`, assignment, loops, a result that is not true or false, 501 characters.
- [x] **2.4 Move a record.** `WorkflowEngine`, the handlers for `TASK`, `CHOICE` and `END`, `MoveOutcome`. Starting also checks required fields and field types.
  Finished when: `check` plus `approve` leads to `approved` with `deliver: true`, and a `CHOICE` picks the right branch for a large and a small amount.
- [x] **2.5 Rules of a task.** `role`, `notBy`, `edit`, `requires`, `comment` and `people`, in the [order of checks](../workflows/who-may-act.md#the-order-of-the-checks).
  Finished when: there is one test per refusal, plus: 2 approvals needed, one decline ends it, a loop back needs fresh approvals, `notBy` works across several visits.
- [x] **2.6 Check a draft.** `WorkflowChecker` with all refusals and both warnings. It comes after 2.3 because it tries conditions on sample data.
  Finished when: there is one broken file per refusal, refused for that reason only, and one file per warning. The two test files give no warnings.
- [x] **2.7 The loan example.** `loan-application.yaml` from the base doc as a second example file, with its tests.
  Finished when: the loan file is read without refusals or warnings, and tests move a loan through `ask` and resubmit to the committee.

**Milestone done when:** tests move a beneficiary change to `approved` and, with 2.7, a loan through `ask` and resubmit to the committee, all in memory.

## 3. Instances

- [x] **3.1 Tables.** `V1__schema.sql` from the [database design](../architecture/database.md).
  Finished when: tests show each unique index refusing, and `stagepost_app` failing to update or delete audit rows.
- [x] **3.2 Records and repositories.** One record per table and the repository interfaces in `stagepost-core`, the SQL in `stagepost-server`.
  Finished when: every repository method has a test on real PostgreSQL. Amounts come back exactly as saved.
- [x] **3.3 Calling services.** `POST /api/v1/clients` for admins, `DefinitionCache`. The tests publish the example files through 7.1, so no separate loader was needed.
  Finished when: a client can be registered, a second one with the same key is refused, and a person who is not an admin is refused.
- [x] **3.4 Audit log and outbox rows.** `AuditWriter` with a check that walks a chain, `OutboxWriter`, and the `DELIVER` and `ENDED` event records in `stagepost-api`. Nothing is sent yet. Starting and moving write both, so this comes first.
  Finished when: changing one stored audit row by hand makes the check fail at that row.
- [x] **3.5 Start.** `StartService` and `POST /api/v1/instances`.
  Finished when: tests cover a missing field, a wrong type, over 256 KB, a wrong page link, a repeated key, the same key with other data, an open instance for the same record, and two starts at the same moment.
- [x] **3.6 Read one instance.** `AccessRules` and `GET /api/v1/instances/{id}` with the actions the caller can take.
  Finished when: each row of "Who may see what" has a test, and a person without a role gets `NOT_FOUND`.
- [x] **3.7 Take an action.** `MoveService` and `POST /api/v1/instances/{id}/actions`.
  Finished when: the [worked example](../architecture/starts-and-moves.md#example-a-loan-of-620000) passes on the real database and ends with one unsent `DELIVER` row.
- [x] **3.8 Lists, history and cancel.** Inbox, history, `InstanceQueryService` for "my records", cancel.
  Finished when: the inbox hides records the person may not act on or already acted on. Only the starter can cancel, and only while running.
- [x] **3.9 Two people at once, and failures in the middle.**
  Finished when: of two people acting at the same moment, one moves the record and the other gets a clear answer. A failing condition leaves every table unchanged. Every error code used so far has a test.

**Milestone done when:** different test users move a loan to `DELIVERING` through the REST API.

## 4. Delivery and SDK

- [x] **4.1 Topics.** Two topics per client, created at registration, and at startup for clients that have none yet.
  Finished when: registering a client creates both, and starting again changes nothing.
- [x] **4.2 Send events.** `OutboxPublisher`, every second, one at a time by advisory lock.
  Finished when: two publishers run together, and each event arrives once, in order per instance, on the right team's topic.
- [x] **4.3 Receive acknowledgements.** `AckListener` and `DeliveryService`.
  Finished when: every cell of the [acknowledgement table](../architecture/delivery.md#acknowledgements) has a test, and an acknowledgement from another team's topic is ignored.
- [x] **4.4 SDK: start.** `Workflows.start`, the starter's ID, the idempotency key, and a place for the login header.
  Finished when: a start that times out is repeated with the same key.
- [x] **4.5 SDK: receive.** `@OnDelivered`, `@OnEnded`, `workflow_inbox` with its shipped SQL file and startup check, acknowledgement after the commit.
  Finished when: the save and the `workflow_inbox` row commit or roll back together, and the same delivery sent twice is saved once.
- [x] **4.6 Server and SDK together.** A small lending application with its own database, in the server's tests. The server uses the SDK there as a test-only dependency, so the SDK still depends on `stagepost-api` alone.

**Milestone done when:** an approved loan is a row in the test lending database, and the instance is `DELIVERED`.

## 5. Failures

- [x] **5.1 SDK: failed saves.** Save retries, `RecordChangedException`, `NO_HANDLER`, `BAD_DATA`.
  Finished when: a method that fails twice and then works gives `SAVED`, one that always fails gives `FAILED` after 4 tries, and a changed record gives `CONFLICT` without a retry.
- [x] **5.2 No acknowledgement.** `AckTimeoutJob` and late acknowledgements.
  Finished when: with a short limit in tests, `NO_ACK` and then a late `SAVED` gives `DELIVERED`. While Kafka is down, no timeout happens.
- [x] **5.3 Retry and close.**
  Finished when: the starter and the admin are refused, `NO_ACK` cannot be closed, and closing sends `ENDED`.
- [x] **5.4 Break things on purpose.** Kafka stopped at the last approval, the application killed after its commit, the same delivery sent 10 times.
  Finished when: there is exactly one saved row each time.

**Milestone done when:** every "Safe delivery" test in the base doc passes.

## 6. Login

This is where real login comes in: OpenID Connect for people, OAuth2 client credentials for calling services. Keycloak is only the provider for development. Any provider that issues standard signed tokens (JWT) should work by changing settings, so no code may be specific to Keycloak. Roles already exist in the provider; StagePost reads them from the token and never creates or changes them ([details](../architecture/login-and-access.md)).

- [x] **6.1 Keycloak in Compose.** A development realm as an importable file: test people, roles, two calling services.
  Finished when: `docker compose up` gives a working realm without clicking.
- [x] **6.2 Tokens on the API.** Bearer tokens on `/api/**`: signature, issuer, expiry, audience, and roles from the place named in the settings.
  Finished when: a wrong signature, an expired token, a wrong audience and a wrong issuer all give 401, and roles are read correctly from a plain top-level list, from a nested claim and from a claim named like a web address, by changing only settings.
- [x] **6.3 SDK login.** Client credentials, and the starter's ID (`sub`) from the current login.
  Finished when: the test lending application starts a workflow with real tokens.
- [x] **6.4 Browser login for pages,** with session and CSRF protection.
  Finished when: a person signs in and reaches a protected test page.
- [x] **6.5 Test the rules again with real tokens.**
  Finished when: the starter is refused in `document-check` with real signed tokens.

**Milestone done when:** people signed in through a login provider finish a loan, and nobody can act where `notBy` stops them.

## 7. Publishing

- [x] **7.1 Upload and publish.** `DefinitionService` and both endpoints. Replaces the loader from 3.3.
  Finished when: the uploader cannot publish, and all problems in a file come back in one answer.
- [x] **7.2 Warnings accepted with a reason.**
  Finished when: publishing without a reason is refused.
- [x] **7.3 Events for chosen states.** `notify: true` sends `STATE_ENTERED`; SDK `@OnState`.
  Finished when: the test lending application hears about `committee`.
- [x] **7.4 Running instances keep their version.**
  Finished when: a loan started on version 1 finishes by version 1's rules after version 2 is published.

**Milestone done when:** a third workflow goes live without a restart, and every "Any workflow" test in the base doc passes.

## 8. Inbox pages

Pages call the same services as REST and contain no rules.

- [x] **8.1 My inbox and My records.**
  Finished when: failed deliveries appear only for people who may retry them, and lists contain no record data.
- [x] **8.2 Record page.** Buttons, inputs by field type, history, old and new side by side, masked fields, checked page link.
  Finished when: a workflow the pages have never seen shows the right buttons and inputs.
- [x] **8.3 Workflows page.** Upload, see the problems, accept warnings, publish.
- [x] **8.4 Admin status page.**
  Finished when: the page's HTML contains no record data.

**Milestone done when:** the base doc's demo runs without calling the API by hand, with the lending application from 4.6 as the team's system.

## 9. Release

- [x] **9.1 Beneficiary change end to end,** including a version conflict.
  Finished when: the instance ends as `CONFLICT` and the newer record is untouched.
- [ ] **9.2 README and demo video.** The README is written. The video is Shreyas's.

**Milestone done when:** someone who has never seen the project runs the service from the README.
