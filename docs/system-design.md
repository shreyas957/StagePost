# System design

What StagePost is made of, and which part does what. Read [flows.md](flows.md) for how the parts work together over time, and [database-design.md](database-design.md) for the tables.

It is based on the base design doc, with Shreyas's later decisions applied: five modules, the SDK never depends on core, and no sample apps in this project. The gaps found in the base doc, and what Shreyas decided, are in [open-questions.md](open-questions.md).

## The system from outside

```mermaid
flowchart LR
    person([Person])
    subgraph team[Team's application]
        code[Team's own code]
        sdk[StagePost SDK]
        teamdb[(Team's database<br/>business tables + workflow_inbox)]
    end
    subgraph service[stagepost-server]
        rest[REST API]
        pages[Inbox pages]
        svc[Services]
        engine[Engine]
        pub[Outbox publisher]
        ack[Ack listener]
    end
    db[(PostgreSQL)]
    kafka[[Kafka]]
    idp[Login provider, OpenID Connect<br/>added in milestone 6]

    code --> sdk
    sdk -- "start (REST)" --> rest
    person --> pages
    person -- "action (REST)" --> rest
    rest --> svc
    pages --> svc
    svc --> engine
    svc --> db
    db --> pub
    pub -- events --> kafka
    kafka -- events --> sdk
    sdk -- "save, same transaction" --> teamdb
    sdk -- acks --> kafka
    kafka -- acks --> ack
    ack --> svc
    idp -. tokens .- rest
```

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
| `stagepost-api` | REST and Kafka request, response and event records, `ErrorCode` | Anything else; it ships inside other teams' apps |
| `stagepost-core` | Table records, enums, repository interfaces | Logic, SQL, Spring |
| `stagepost-engine` | YAML reading, checks, moves, conditions | Spring, database, Kafka |
| `stagepost-server` | Controllers, services, SQL, migrations, Kafka, pages | Workflow rules, which belong in the engine |
| `stagepost-spring-boot-starter` | The SDK | `core`, `engine` or `server` |

New libraries: the engine needs `org.yaml:snakeyaml` (version managed by Spring Boot, currently 2.7) and `org.apache.commons:commons-jexl3` 3.7.1, which Spring Boot does not manage. The SDK needs `spring-boot-starter-kafka`, `spring-boot-starter-jdbc` and the REST client starter.

## stagepost-core

| Type | What it is |
| --- | --- |
| `ClientService`, `WorkflowVersion`, `WorkflowInstance`, `InstanceRevision`, `StateVisit`, `StateAction`, `AuditEntry`, `OutboxEvent` | One record per table |
| `InstanceStatus`, `VersionStatus`, `ActorType`, `AuditEvent` | Enums |
| `ClientServiceRepository`, `WorkflowVersionRepository`, `InstanceRepository`, `AuditRepository`, `OutboxRepository` | Interfaces; the SQL is in the server |

`InstanceRepository` covers the instance with its revisions, visits and actions, because they always change together.

`InstanceStatus` knows its own allowed changes (the base doc's transition table), so no service can invent another one.

## stagepost-engine

The engine never saves anything. It receives what is known and returns what should happen.

```mermaid
flowchart LR
    yaml[YAML text] --> reader[WorkflowReader]
    reader --> def[WorkflowDefinition]
    def --> checker[WorkflowChecker]
    checker --> result[CheckResult<br/>refusals and warnings]
    def --> we[WorkflowEngine]
    view[InstanceView] --> we
    req[ActionRequest] --> we
    we --> task[TaskHandler]
    we --> choice[ChoiceHandler]
    we --> endh[EndHandler]
    choice --> cond[ConditionEvaluator]
    we --> outcome[MoveOutcome]
```

Packages under `com.stagepost.engine`. Each uses only those above it:

| Package | Holds |
| --- | --- |
| `definition` | A workflow file as Java records |
| `reader` | YAML text to a definition |
| `move` | What goes into a move and what comes out, including refusals |
| `condition` | Conditions; the only place that uses JEXL |
| `checker` | Refusals and warnings for a draft |
| `handler` | The behaviour of `TASK`, `CHOICE` and `END` |
| `com.stagepost.engine` itself | Only `WorkflowEngine`, which the server calls |

| Class | Job |
| --- | --- |
| `WorkflowDefinition`, `StateDefinition`, `ActionDefinition`, `ChoiceBranch`, `FieldDefinition` | The parsed file, unchangeable |
| `StateType` | `TASK`, `CHOICE`, `END` |
| `WorkflowReader` | YAML to definition. Reports every problem with its line number |
| `WorkflowChecker` | The refusals and warnings for a draft |
| `WorkflowEngine` | `start(definition, data, previousData, starter)` and `act(definition, view, request)` |
| `StateHandler` | One per state type, as in the base doc |
| `ConditionEvaluator` | The only class that touches JEXL |
| `InstanceView` | What the engine may know: data, previous data, starter, current visit, actions so far |
| `RefusalReason` | The engine's own list of reasons, with the same names as the API codes, because the engine does not depend on `stagepost-api` |
| `MoveOutcome` | What the server must save: new data if changed, visits entered, final state, whether it ended and whether to deliver |
| `MoveRefusedException` | A refusal with a reason such as `ROLE_MISSING` |

### Reading YAML

- Read SnakeYAML's node tree (`Yaml.compose`), not plain maps. In YAML 1.1 an action named `yes`, `no` or `on` turns into `true` or `false` in a map. In the node tree the name stays as written, and every node has its line number.
- Refuse repeated keys. By default SnakeYAML only logs a warning and keeps the last one, which would silently drop a state. With plain nodes, the reader must check this itself.
- Limits: 64 KB per file, no YAML aliases, nesting at most 10 levels.
- Unknown settings are errors, so a typing mistake such as `notby` cannot switch a rule off. So are settings of another state type, such as `deliver` on a `TASK`.
- `deliver` must be written on every `END`. It has no default, because forgetting it would silently lose the record or deliver it.
- Yes-or-no settings accept only `true` and `false`.

### Checking a draft

All refusals from the base doc, plus these, which it does not list but which would leave a workflow broken:

- `edit`, `requires` or a condition names a field that is not under `fields`
- `notBy` names something that is not a `TASK` state or `STARTER`
- a state's `role` is the admin role (`stagepost.security.admin-role`), because admins never see record data
- a state is named `STARTER`, which would be confused with the reserved word
- `role: STARTER` together with `notBy: [STARTER]`, or with `people` above 1, because nobody could finish it
- `people` below 1
- the `workflow` name in the file differs from the one in the address
- the `workflow` name cannot be part of an address: over 200 characters, a space at either end, `/`, `\`, `;` or `%`
- `recordType` is over 200 characters, or a name has a character that PostgreSQL cannot store

How the two warnings are worked out:

- **Only the starter acted:** there is a path from the start to a delivering end without any state that another person must act in. A state guarantees another person if `notBy` has `STARTER`, or if the action taken needs 2 or more people.
- **Edited and nobody else looked:** from a state with `edit`, there is a path to a delivering end without a later state whose `notBy` names that state. If the editing state has `role: STARTER`, `notBy: [STARTER]` counts too.

By these rules, neither of the base doc's two workflows gets a warning.

### Conditions

The base doc says its JEXL snippet was never run. I ran it with JEXL 3.7.1 on Java 21. It has two real problems and two traps:

| Condition | With the base doc's settings |
| --- | --- |
| `record.clear()` | **Runs, and empties the record** |
| `record.country.repeat(1000000000)` | **Runs, and uses up the memory of the whole service** |
| `record.missing != 5` | `true`, although the field has no value (the base doc expected this one) |
| `record.level =~ [1, 2, 5]` with level 5 | `false`, because the types differ inside the list |

A regular expression such as `record.name =~ '(a|aa)+\\1b'` was also still running after 3 seconds on 61 characters. It would hold the instance lock and a database connection.

These settings fix all of them:

```java
JexlFeatures features = new JexlFeatures()
    .script(false).loops(false).lambda(false).localVar(false)
    .sideEffect(false).sideEffectGlobal(false)
    .newInstance(false).methodCall(false)
    .annotation(false).pragma(false);

JexlEngine engine = new JexlBuilder()
    .features(features)
    .permissions(JexlPermissions.NONE.compose("java.util { +LinkedHashMap{} }"))
    .arithmetic(new ConditionArithmetic(true))   // =~ works on lists only, and compares by value
    .strict(true).silent(false).safe(false)
    .create();
```

- `String` and `BigDecimal` are not needed in the allowlist. Comparing and calculating still work.
- `ConditionArithmetic` overrides `contains` so that `=~` accepts only a list and compares each item with JEXL's own `equals`. That blocks regular expressions and makes `5 =~ [1, 2, 5]` true.
- Refuse numbers with more than two digits after `e`, such as `1e999999999`. JEXL writes them out in full for an error message, which took 28 seconds and a gigabyte.
- Before running, read the expression's variables (`getVariables`) and refuse if any has no value. Blank text counts as no value. This looks at the whole expression, so in `a || b` both fields need a value even when `a` alone would decide.
- Numbers are given to JEXL as `BigDecimal`, so amounts stay exact and `record.level / 2` is 2.5 for 5.
- JEXL has no switch for some syntax, so `ConditionEvaluator` refuses it before parsing: `? :`, `??`, text templates, comments, and regular expressions. `ConditionArithmetic` refuses ranges and operators on bits or text parts.
- `&&`, `||` and `!` accept only real true or false values. JEXL would otherwise turn text and numbers into one.
- The result must be a `Boolean`. A condition like `record.amount` returns a number and must be an error.
- Give JEXL a copy of the data, never the original map.
- Names available: `record`, `previous`, `starter.id`, `starter.type`.

## stagepost-server

| Package | Class | Job |
| --- | --- | --- |
| `definition` | `ClientRegistrationService` | Registers a calling service and creates its two topics |
| | `DefinitionService` | Drafts, publishing, warnings |
| | `DefinitionCache` | Parsed workflow per version ID. A version never changes, so entries never expire |
| `instance` | `StartService` | Starts an instance |
| | `MoveService` | The seven-step move; cancel |
| | `InstanceQueryService` | One instance, history, inbox, my records, the status list |
| `outbox` | `OutboxWriter` | Adds an event inside the current transaction |
| | `OutboxPublisher` | Sends events every second |
| | `TopicCreator` | Creates each client's two topics |
| `delivery` | `AckListener` | Reads acknowledgements |
| | `DeliveryService` | Status changes from acknowledgements, retry, close, no acknowledgement |
| | `AckTimeoutJob` | Finds deliveries without an acknowledgement, every minute |
| `audit` | `AuditWriter` | Adds one row to the instance's chain |
| `security` | `Caller`, `CurrentCaller`, `AccessRules` | Who is calling, and what they may see |
| | `SecurityConfiguration`, `LoginConfiguration` | Login for the API and for the pages |
| | `BearerTokenReader`, `ClaimsReader` | A token to a `Caller` |
| `web` | `InstanceController`, `InboxController`, `WorkflowController`, `ClientController` | REST |
| | `ProblemHandler` | Exceptions to `application/problem+json` |
| | `BodyLimitFilter` | Stops reading an API request at 4 times `stagepost.record.max-size` |
| `page` | `ListController`, `RecordController`, `WorkflowPageController` | The pages. They call the same services and contain no rules |
| | `PageErrors` | Exceptions to an error page |
| `error`, `json`, `sql` | `RequestRefusedException`, `Json`, `Times` | Shared by the packages above |

Repository classes (`JdbcInstanceRepository` and so on) sit in the package that uses them. Services own the transaction; controllers and repositories never start one.

### Who is calling

Everything that needs to know the caller asks one small interface, so no rule depends on how people log in.

```java
public record Caller(String id, CallerType type, Set<String> roles, String oauthClientId) {}
// CallerType: PERSON, CLIENT

public interface CurrentCaller {
    Caller get();
}
```

| | Until milestone 6 | From milestone 6 |
| --- | --- | --- |
| Person on REST | Headers `X-Dev-User` and `X-Dev-Roles` | Bearer token |
| Calling service | Header `X-Dev-Client` | Client credentials token |
| Person on pages | Not needed yet | Browser login (OIDC) |

- The header login is **test code only**: it lives in `src/test` and is started through the existing `TestStagePostServerApplication` (`spring-boot:test-run`). It can never be part of the released jar.
- Until real login exists, the normal application refuses every request with 401.
- Rules such as role, `notBy` and "admin sees no data" are written and tested from milestone 3. Milestone 6 only changes where `Caller` comes from. Nobody should use the service with real people before that.

From milestone 6, a person's ID is the token's `sub` claim (or the one in `stagepost.security.person-id-claim`), everywhere: in the login, in `starterId` and in `actor_id`. If the calling service sends anything else, such as an email, `notBy: [STARTER]` silently stops working.

### Login from milestone 6

- **Standards only.** People sign in with OpenID Connect, calling services use OAuth2 client credentials, and the server checks signed tokens (JWT). Providers need different settings but no different code. The tests use a small provider of their own with three different kinds of tokens. Keycloak is only used for local development.
- **Roles are used as they are.** They already exist in the provider. StagePost never creates, renames or stores a person's roles. It compares the names in the token with `role` in the workflow file exactly, including capital letters.
- **The place of the roles is a setting,** because every provider puts them somewhere else in the token. Keycloak uses `realm_access.roles` by default, others often a top-level `roles` or `groups`.
- **On pages, roles come from the ID token or the provider's user info,** because those are meant for the application a person signs in to. The access token is only for the API.
- **A calling service is recognised by its OAuth client ID.** If the client that asked for the token is registered in StagePost, the caller is that service. Otherwise it is a person.
- **The provider may be down when the server starts.** Its addresses and keys are read when they are first needed. The server does not start without the settings that name the provider.
- What to configure, in the provider and in StagePost, is in [login-setup.md](login-setup.md).

### Who may see what

| Caller | May read |
| --- | --- |
| Calling service | Its own instances |
| Starter | Instances they started |
| Person with any role in the instance's workflow version | Data and history |
| Admin, workflow owner | ID, workflow, state, status and error code on the status page, never the data |
| Anyone else | `NOT_FOUND`, the same as for an unknown ID |

## REST API

The endpoints and errors are those of the base doc. This section adds what it leaves out.

**Changed addresses**, because workflow names are unique per team only:

- `POST /api/v1/clients/{clientKey}/workflows/{key}/drafts`
- `POST /api/v1/clients/{clientKey}/workflows/{key}/versions/{version}/publish`

**Answer to start and to an action** (same shape):

```json
{
  "instanceId": "0c9a7c1e-52b4-4f0e-8c55-3f7d6a1b9e24",
  "status": "RUNNING",
  "state": "committee",
  "visit": 4,
  "revision": 2
}
```

If more people are still needed, `state` and `visit` are unchanged.

**One instance** also has `data`, `previousData`, `pageUrl`, `starterId`, `errorCode` and the actions this caller can take now:

```json
"availableActions": [
  { "name": "approve", "commentRequired": false, "requires": [], "people": 2, "peopleSoFar": 1 }
],
"editableFields": ["riskScore"]
```

**Order of checks for an action.** The first failure is the answer:

1. `NOT_FOUND`: unknown, or the caller may not see it
2. `INVALID_STATUS`: not `RUNNING`
3. `STALE_VIEW`: not the latest visit. This comes before the action name, because an old page would otherwise get the misleading `UNKNOWN_ACTION`
4. `UNKNOWN_ACTION`
5. `ROLE_MISSING`, then `NOT_ALLOWED_HERE`, then `ALREADY_ACTED`
6. `INVALID_DATA`: a field that cannot be edited, a wrong type, a missing `requires` field or a missing comment
7. `CONDITION_FAILED`

**Codes added** to the base doc's list:

| Status | Code | When |
| --- | --- | --- |
| 400 | `BAD_REQUEST` | Broken JSON or a missing header such as `Idempotency-Key`. Also other caller mistakes without their own code, such as 405 and 415, which keep their status |
| 401 | `NOT_SIGNED_IN` | No valid login |
| 403 | `NOT_PERMITTED` | For example, a person without the admin role publishes, or an admin publishes their own draft |
| 404 | `WORKFLOW_NOT_FOUND` | No published workflow with that name for this client |
| 422 | `INVALID_WORKFLOW` | A draft failed its checks; the answer lists every problem with its line |
| 422 | `WARNINGS_NOT_ACCEPTED` | Publishing without a reason although there are warnings |
| 500 | `INTERNAL_ERROR` | A fault in the server |

Error answers name fields but never show their values.

The 256 KB limit is measured on the UTF-8 JSON of `data` with numbers written out in full, and separately on `previousData`. A number can have at most 1000 digits written out, because JSON readers stop there. It is checked again after an action changes data.

## Kafka

| Setting | Value | Why |
| --- | --- | --- |
| Topics | `workflow.events.<client>`, `workflow.acks.<client>` | From the base doc |
| Key | `instanceId` | Keeps one instance's events in order |
| Value | JSON as a plain string | The outbox already holds JSON, so no Spring type headers reach other teams |
| Producer | `acks=all`, idempotence on, `delivery.timeout.ms` 10 seconds | The default of 2 minutes would hold the publisher's transaction too long when Kafka is down |
| Ack listener | `topicPattern`, `metadata.max.age.ms` 30 seconds | A new client's topic is found without a restart. The default is 5 minutes |
| Consumers, both sides | `auto.offset.reset=earliest` | The default skips messages written before a consumer first saw the topic |

- An acknowledgement counts only if its topic belongs to the client that owns the instance. Otherwise one team could confirm another team's delivery.
- An unreadable acknowledgement is logged by topic and position, without its content, and skipped. It must not block the topic.
- `ENDED` carries `status` (`CLOSED` or `CANCELLED`) and `endState`, which is empty after a cancel. `STATE_ENTERED` carries `state` and `visit`.
- How long Kafka keeps events must be longer than a team's application may be down. Kafka's default is 7 days.

## SDK

How a team uses it is in [sdk-guide.md](sdk-guide.md). Packages under `com.stagepost.sdk`; a team uses the first three:

| Package | Holds |
| --- | --- |
| `start` | Starting a workflow |
| `receive` | The annotations and what the team's methods get |
| `login` | How the application signs in, and who the current person is |
| `handler`, `delivery`, `listener`, `retry`, `json`, `config` | Internal |

| Class | Job |
| --- | --- |
| `Workflows` | `start(WorkflowStart)` |
| `WorkflowStart`, `DeliveredRecord<T>`, `StateEvent`, `EndedEvent` | What the team's code sees |
| `@OnDelivered`, `@OnState`, `@OnEnded` | Mark the team's methods |
| `HandlerRegistry` | Finds those methods at startup. Two `@OnDelivered` methods for one workflow stop the application from starting |
| `EventContainer`, `EventListener` | Read events, one at a time per partition |
| `DeliveryHandler` | `workflow_inbox`, the team's method and the outcome, in one transaction |
| `AckSender` | Sends the acknowledgement after the commit |
| `StartFailedException` | A start that was refused, with its `ErrorCode`, or that got no answer |
| `StartupCheck` | Stops the application if `workflow_inbox` is missing or its transactions do not cover it |
| `StarterIdProvider` | Reads the person's ID from the current login; the team can replace it |
| `ServiceLogin` | Adds the application's own login to each call; the team can replace it. The default uses OAuth2 client credentials with Spring's own settings, under the registration name `stagepost` |
| `StagePostProperties` | The `stagepost.*` settings |

Cases the base doc does not cover:

| Case | What the SDK does |
| --- | --- |
| `DELIVER` arrives and there is no method for that workflow | Reports `FAILED` with `NO_HANDLER` |
| The data does not fit the team's class | Reports `FAILED` with `BAD_DATA`, without retrying |
| `@OnState` or `@OnEnded` keeps failing | Retries like a save, then logs it and moves on. Nothing waits for these |
| `start` is called with no person signed in | Fails with a clear message, unless the code sets the starter itself |
| An event cannot be read | Logs its position and skips it, so it does not block the topic. A delivery then ends as `NO_ACK` and can be retried |
| The database or Kafka is down | The event stays unread and is handled again until it works |

`errorCode` is always a short code made of capital letters, digits and `_`, at most 64 characters. For a failed method it is made from the exception's type, such as `QUERY_TIMEOUT`. The exception's message is never sent or logged.

## Settings

Limits are defaults and can be changed in `application.properties`.

| Setting | Default | Where |
| --- | --- | --- |
| `stagepost.record.max-size` | `256KB` | Server. Must stay well below Kafka's message limit (1 MB by default) |
| `stagepost.delivery.ack-timeout` | `15m` | Server |
| `stagepost.delivery.ack-check-interval` | `1m` | Server. How often it looks for missing acknowledgements |
| `stagepost.outbox.publish-interval` | `1s` | Server |
| `stagepost.outbox.topic-partitions` | `3` | Server. For new topics |
| `stagepost.security.roles-claim` | None, must be set | Server, from milestone 6. Path of the role list in the token, such as `roles` or `access.roles` |
| `stagepost.security.admin-role` | `STAGEPOST_ADMIN` | Server. The provider's role for StagePost's admins |
| `stagepost.security.person-id-claim` | `sub` | Server. For providers whose `sub` differs per application. The SDK needs the same value |
| `stagepost.security.client-id-claim` | `azp` | Server. Where an access token names the OAuth client |
| `stagepost.security.id-token-algorithm` | `RS256` | Server. How the provider signs ID tokens |
| `stagepost.save-retries` | `3` | SDK, so in the team's application |

## Choices made in these docs

The base doc is silent on these. I picked the simplest answer; each is easy to change before its milestone.

- Published versions that are replaced become `RETIRED`.
- One audit chain per instance. Client registration and publishing are recorded in their own tables, not in the audit chain.
- `CHOICE` states and `END` states appear in the history as visits.
- Header login only in test code.
- The extra draft checks and extra error codes above.
- Kafka topics are created when a client is registered.
- A repeated start answers 200 instead of 201.
