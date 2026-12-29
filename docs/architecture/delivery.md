[Documentation](../README.md) / Architecture

# Delivery

A finished record must reach the team's database once: not zero times, and not twice. No message system can promise that alone. StagePost sends a record **at least once**, and the SDK makes sure that it is **saved only once**.

```mermaid
sequenceDiagram
    participant D as StagePost's database
    participant O as OutboxPublisher
    participant K as Kafka
    participant S as SDK
    participant B as Team's database
    participant L as AckListener
    O->>D: next unsent events
    O->>K: DELIVER, attempt 1
    O->>D: mark as sent
    K->>S: DELIVER
    rect rgba(100, 150, 220, 0.15)
    note over S,B: one transaction in the team's database
    S->>B: insert the workflow_inbox row, or lock it
    S->>B: the team's method saves the record
    S->>B: outcome SAVED
    end
    S->>K: acknowledgement SAVED
    S->>K: mark DELIVER as read
    K->>L: acknowledgement
    L->>D: DELIVERING becomes DELIVERED
```

## If something stops in the middle

| It stops | What happens next |
| --- | --- |
| The server, after sending but before marking as sent | The event is sent again. The SDK recognises it |
| The application, before its commit | Nothing was saved. Kafka gives the event again |
| The application, after its commit but before the acknowledgement | Kafka gives the event again. The SDK finds `SAVED` and only sends the acknowledgement |
| The application, after the acknowledgement but before marking as read | The same. The server ignores the second acknowledgement |

## Sending: the outbox

`OutboxPublisher` runs every second on every server:

1. Start a transaction and try to get a lock in PostgreSQL (`pg_try_advisory_xact_lock`). If another server has it, stop. The lock ends with the transaction, also if the server crashes.
2. Read up to 100 events, but only the oldest unsent one of each instance. So an event can never overtake an earlier one of the same instance.
3. Send them and wait for Kafka's answers.
4. Mark the ones that arrived. For a `DELIVER`, also set `delivery_sent_at` on the instance. The time for the answer begins here.
5. If a topic failed, skip it for the rest of this run, so that it does not hold up other teams. An event that is larger than Kafka allows is logged and skipped alone.
6. Commit. If there may be more, begin again at once.

Kafka's own time limits are minutes long, which would keep the transaction open too long while Kafka is down. The server sets them to 10 seconds or less.

`TopicCreator` creates the topics of new applications. It never adds partitions to a topic that exists: later events of a running instance could then land in another partition and overtake earlier ones.

## Receiving: the inbox table

What the SDK does with a `DELIVER` is under [Inside the SDK](sdk.md#handling-a-delivery).

## Acknowledgements

`AckListener` reads the `workflow.acks` topics of all applications. New ones are found within 30 seconds. An acknowledgement counts only if its topic belongs to the application that owns the instance. Then, with the instance locked:

| Status now | `SAVED` | `CONFLICT` | `FAILED`, current attempt | `FAILED`, older attempt |
| --- | --- | --- | --- | --- |
| `DELIVERING` | `DELIVERED` | `CONFLICT` | `DELIVERY_FAILED` | Ignored |
| `DELIVERY_FAILED` | `DELIVERED` | `CONFLICT` | Only the error code changes | Ignored |
| Any other | Ignored | Ignored | Ignored | Ignored |

- `SAVED` and `CONFLICT` count for any attempt. A record that was saved in attempt 1 is saved, even if attempt 2 is on its way.
- A late `FAILED` after `NO_ACK` changes only the error code. It proves that nothing was saved, so a person may now give up the delivery.
- If the database is down, the listener keeps trying. A lost acknowledgement would leave a saved record marked as failed.

`AckTimeoutJob` looks every minute for deliveries without an answer and sets them to `DELIVERY_FAILED` with `NO_ACK`. It takes rows with `for update skip locked`, so several servers can do this at the same time.

## Order

Events of one instance have the same key, so they land in one partition and stay in order. Between different instances there is no order.

---

Previous: [Starts and moves](starts-and-moves.md) | Next: [Tables](database.md)
