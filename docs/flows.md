# Flows

How the parts in [system-design.md](system-design.md) work together. Each flow names the plan task that builds it.

## 1. Start (tasks 3.5 and 4.4)

```mermaid
sequenceDiagram
    participant T as Team's code
    participant S as SDK
    participant A as StartService
    participant E as Engine
    participant D as PostgreSQL
    T->>S: workflows.start(...)
    S->>S: add starter ID, create idempotency key
    S->>A: POST /api/v1/instances
    A->>A: check client, size, page link
    A->>E: start(definition, data, starter)
    E->>E: check fields, enter first state, run any CHOICE
    E-->>A: MoveOutcome
    rect rgb(235, 243, 252)
    note over A,D: one transaction
    A->>D: insert instance, on conflict do nothing
    alt inserted
        A->>D: revision 1, visits, audit, outbox if needed
    else already there
        A->>D: look up the key, then the open instance
    end
    end
    A-->>S: 201, or 200 for a repeated start, or 409
    S-->>T: instance
```

- After a timeout the SDK repeats the call with the same key, up to 3 tries in total.
- The first state may be a `CHOICE`. If a condition cannot run, nothing is created and the caller gets `CONDITION_FAILED`.
- The start request hash covers workflow, record key, starter, page link, base version, previous data and data, with JSON keys sorted. Otherwise the same request with another key order would look different.

## 2. One move (task 3.7)

```mermaid
sequenceDiagram
    participant P as Person
    participant M as MoveService
    participant E as Engine
    participant D as PostgreSQL
    P->>M: action, visit, changes, comment
    rect rgb(235, 243, 252)
    note over M,D: one transaction
    M->>D: lock the instance row
    M->>D: read data, active visit, earlier actions
    M->>M: may this person see it? is it RUNNING?
    M->>E: act(definition, view, request)
    E->>E: visit, action, role, notBy, edit, requires, comment
    E->>E: enough people? then enter next state, run CHOICEs
    E-->>M: MoveOutcome, or a refusal
    M->>D: new revision, if data changed
    M->>D: the action
    M->>D: close old visit, insert new visits
    M->>D: status, audit, outbox
    end
    M-->>P: new state, or the reason
```

Any refusal or exception rolls everything back. The Kafka send is never part of this transaction, only the outbox row.

Inside the engine:

```mermaid
flowchart TD
    a[Action accepted] --> b{Enough people<br/>for this action?}
    b -- no --> wait[Stay in this state]
    b -- yes --> c[Enter the next state,<br/>new visit]
    c --> d{Type of state}
    d -- TASK --> stop[Wait for a person]
    d -- CHOICE --> e[First true condition,<br/>else otherwise]
    e --> c
    d -- END --> f{deliver?}
    f -- true --> g[DELIVERING]
    f -- false --> h[CLOSED]
```

A draft with a loop made only of choices is refused, so this always stops. The engine still gives up when a move takes more steps than the workflow has states, as a second guard.

### Worked example: a loan of 620,000

| Visit | State | Who and what | Revision |
| --- | --- | --- | --- |
| 1 | `document-check` | Officer B: `accept` | 1 |
| 2 | `credit-review` | Analyst C: `done`, sets `riskScore` 42 | 2 |
| 3 | `size-check` | Condition: 620,000 > 500,000 | 2 |
| 4 | `committee` | D: `approve` (1 of 2), then E: `approve` (2 of 2) | 2 |
| 5 | `approved` | End, `deliver: true` | 2 |

In visit 1 the starter, officer A, gets `NOT_ALLOWED_HERE`. So does analyst C in visit 4.

## 3. Cancel, retry and close (tasks 3.8 and 5.3)

All three lock the instance, check the status, write audit and commit.

| Request | Who | Allowed from | Then |
| --- | --- | --- | --- |
| Cancel | Starter | `RUNNING` | `CANCELLED`, and an `ENDED` event |
| Retry | Role in the workflow, not the starter | `DELIVERY_FAILED` | `DELIVERING`, `attempt` + 1, new `DELIVER` event with the same data |
| Close | Role in the workflow, not the starter | `DELIVERY_FAILED`, unless the code is `NO_ACK` | `CANCELLED`, and an `ENDED` event. The record key is free again |

## 4. Delivery (tasks 4.2 to 4.6)

```mermaid
sequenceDiagram
    participant O as Outbox publisher
    participant K as Kafka
    participant S as SDK
    participant B as Team's database
    participant L as Ack listener
    participant D as PostgreSQL
    O->>K: DELIVER, attempt 1
    O->>D: sent_at, delivery_sent_at
    K->>S: DELIVER
    rect rgb(235, 243, 252)
    note over S,B: one transaction in the team's database
    S->>B: insert workflow_inbox row if missing, then lock it
    S->>S: already SAVED or CONFLICT, or attempt already handled?
    S->>B: team's method saves the record
    S->>B: outcome SAVED
    end
    S->>K: ack SAVED
    S->>K: mark DELIVER as read
    K->>L: ack
    L->>D: lock instance, DELIVERING to DELIVERED, audit
```

If the application dies at any point:

| It dies | What happens next |
| --- | --- |
| Before the commit | Nothing was saved. Kafka gives the event again and the save runs again |
| After the commit, before the acknowledgement | Kafka gives the event again. The SDK finds `SAVED` and only sends the acknowledgement |
| After the acknowledgement, before marking as read | The same, and the server ignores the second acknowledgement |

When the team's method fails:

```mermaid
flowchart TD
    a[Team's method throws] --> b{RecordChangedException?}
    b -- yes --> c[Roll back,<br/>save CONFLICT separately]
    b -- no --> d{Retries left?}
    d -- yes --> e[Roll back, wait,<br/>new transaction]
    e --> f[Run the method again]
    d -- no --> g[Roll back,<br/>save FAILED separately]
    c --> h[Send acknowledgement]
    g --> h
```

The waits between tries (1, 5 and 15 seconds) stay well below Kafka's 5 minute limit for handling one batch, because the SDK reads one event at a time (`max.poll.records` 1).

## 5. Outbox publisher

Task 4.2. Every second, on every running server:

1. Start a transaction and try the lock with `pg_try_advisory_xact_lock`. If another server has it, stop.
2. Read up to 100 events with the "next events" query, which gives only the oldest event of each instance.
3. Send them and wait for Kafka's answers.
4. For each success set `sent_at`. For a `DELIVER`, also set `delivery_sent_at` on the instance, if it is still `DELIVERING` with the same attempt.
5. If one failed, skip its topic for the rest of this run, so one broken topic does not hold up other teams. An event that is larger than Kafka allows is logged and skipped alone.
6. Commit. If there was a full batch, go again at once.

The lock belongs to the transaction, so it is freed even if the server crashes. A crash between steps 3 and 6 sends the same events again, which the SDK ignores.

## 6. Acknowledgements (tasks 4.3 and 5.2)

The instance is locked first. Then:

| Status now | `SAVED` | `CONFLICT` | `FAILED`, current attempt | `FAILED`, older attempt |
| --- | --- | --- | --- | --- |
| `DELIVERING` | `DELIVERED` | `CONFLICT` | `DELIVERY_FAILED` | Ignore |
| `DELIVERY_FAILED` | `DELIVERED` | `CONFLICT` | Update `error_code` | Ignore |
| Anything else | Ignore | Ignore | Ignore | Ignore |

"Update `error_code`" is not in the base doc. It matters after `NO_ACK`: a late `FAILED` proves that nothing was saved, so closing becomes safe and possible.

Every minute, `AckTimeoutJob` moves instances from `DELIVERING` to `DELIVERY_FAILED` with `NO_ACK` when `delivery_sent_at` is more than 15 minutes ago. It takes rows with `for update skip locked`, so several servers can run it together.

## 7. Draft and publish (tasks 7.1 and 7.2)

```mermaid
sequenceDiagram
    participant O as Workflow owner
    participant A as Admin
    participant S as DefinitionService
    participant E as Reader and checker
    participant D as PostgreSQL
    O->>S: upload YAML
    S->>E: read and check
    alt problems found
        S-->>O: 422 with every problem and its line
    else fine
        S->>D: save draft with its warnings
        S-->>O: version and warnings
    end
    A->>S: publish, with a reason if there are warnings
    S->>E: check again
    rect rgb(235, 243, 252)
    note over S,D: one transaction
    S->>D: old version to RETIRED
    S->>D: draft to PUBLISHED
    end
```

- The admin must not be the uploader. The database refuses it too.
- The draft is checked again when publishing, because the checks may have become stricter since the upload.
- An older draft than the published version cannot be published. Upload it again.
- Running instances keep their `workflow_version_id`.

## 8. Login (milestone 6)

```mermaid
flowchart LR
    b[Person in a browser] -- "OIDC login, session" --> c1[Pages filter chain]
    t[Person's token on REST] -- bearer --> c2[API filter chain]
    s[SDK, client credentials] -- bearer --> c2
    c1 --> cc[CurrentCaller]
    c2 --> cc
    cc --> r[Same services and rules as before]
```

- `/api/**` accepts bearer tokens only and has no session. Pages use a session and CSRF protection.
- The token's signature, issuer, expiry and audience are all checked. Without the audience check, a token made for another application would work here.
- A token from a calling service becomes a `Caller` of type `CLIENT` with no roles, so it can never take an action.
- A person's roles come from the place in the token named by `stagepost.security.roles-claim` and are used unchanged.
