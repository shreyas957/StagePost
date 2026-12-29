[Documentation](../README.md) / Architecture

# Starts and moves

## Start

```mermaid
sequenceDiagram
    participant S as SDK
    participant A as StartService
    participant E as Engine
    participant D as PostgreSQL
    S->>A: POST /api/v1/instances
    rect rgba(100, 150, 220, 0.15)
    note over A,D: one transaction
    A->>A: known application? sizes, page link
    A->>D: was this idempotency key used before?
    A->>E: start(definition, data, starter)
    E-->>A: MoveOutcome, or a refusal
    A->>D: insert the instance, on conflict do nothing
    alt inserted
        A->>D: revision 1, visits, audit, events
    else another start was first
        A->>D: look for the key, then for the open instance
    end
    end
    A-->>S: 201, or 200 for a repeated start, or an error
```

Two unique indexes decide what happens when two starts arrive at the same moment. The second one waits for the first to commit, inserts nothing, and then looks for the reason:

1. The same key with the same request: the answer is the existing instance.
2. The same key with another request: `IDEMPOTENCY_KEY_REUSED`.
3. Another key: `OPEN_INSTANCE_EXISTS`.

"The same request" is decided by a SHA-256 hash of the whole request, with JSON keys in a fixed order.

## Take an action

```mermaid
sequenceDiagram
    participant P as Person
    participant M as MoveService
    participant E as Engine
    participant D as PostgreSQL
    P->>M: visit, action, comment, changes
    rect rgba(100, 150, 220, 0.15)
    note over M,D: one transaction
    M->>D: lock the instance
    M->>D: read data, visits, earlier actions
    M->>M: may this person see it? is it running?
    M->>E: act(definition, view, request)
    E-->>M: MoveOutcome, or a refusal
    M->>D: new revision, if data changed
    M->>D: the action
    M->>D: close the old visit, insert the new ones
    M->>D: status, audit, events
    end
    M-->>P: where the record is now
```

All of it is saved, or nothing. Nothing is sent to Kafka here. The event is only a row in the table `outbox`, in the same transaction. So a finished record can never be marked as finished without its event, or the other way round.

The lock makes the second of two people wait. Their request is then checked against what is true by that time.

The person's changes are saved as a revision **before** the action. An action points to the revision that includes its own changes, so the history shows exactly what the person agreed to.

## Example: a loan of 620,000

With the workflow [loan-application](../workflows/examples.md#loan-application). Officer A started it.

| Visit | State | Who and what | Revision |
| --- | --- | --- | --- |
| 1 | `document-check` | Officer B: `accept` | 1 |
| 2 | `credit-review` | Analyst C: `done`, sets `riskScore` to 42 | 2 |
| 3 | `size-check` | The condition: 620,000 is more than 500,000 | 2 |
| 4 | `committee` | D: `approve` (1 of 2), then E: `approve` (2 of 2) | 2 |
| 5 | `approved` | End, with `deliver: true` | 2 |

In visit 1, officer A gets `NOT_ALLOWED_HERE`. So does analyst C in visit 4. The test `MoveIT` plays this table.

## Cancel, retry and close

These lock the instance too, check the status, and write the audit entry and the event in the same transaction. `InstanceStatus` knows which changes of the [status](../reference/statuses.md) are allowed, and the update names the old status, so no service can invent another change.

## Reading

`InstanceQueryService` reads with the isolation level *repeatable read*. One answer needs several queries. Without this, a person could get old data together with the number of a new visit, and approve something they have not seen.

---

Previous: [Engine](engine.md) | Next: [Delivery](delivery.md)
