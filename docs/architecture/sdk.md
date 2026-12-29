[Documentation](../README.md) / Architecture

# Inside the SDK

`stagepost-spring-boot-starter` runs inside other teams' applications. The first rule is to leave their application alone. How to use it is under [Install the SDK](../applications/install-the-sdk.md).

| Package in `com.stagepost.sdk` | Holds | Used by teams |
| --- | --- | --- |
| `start` | `Workflows`, `WorkflowStart`, `StartFailedException` | Yes |
| `receive` | The annotations and what the methods get | Yes |
| `login` | `ServiceLogin`, `StarterIdProvider` and their defaults | Yes |
| `handler` | Finding and calling the team's methods | No |
| `delivery` | One delivery, `workflow_inbox`, the check at the start | No |
| `listener` | Reading from Kafka, sending acknowledgements | No |
| `retry` | Waiting and trying again, logging without data | No |
| `json`, `config` | JSON rules, settings and auto-configuration | No |

## Handling a delivery

```mermaid
flowchart TD
    a[DELIVER arrives] --> b[Start a transaction,<br/>lock the row in workflow_inbox]
    b --> c{Handled before?}
    c -- "SAVED or CONFLICT, or this attempt" --> ack[Send the stored outcome again]
    c -- no --> m[Call the team's method]
    m -- returns --> s[Store SAVED and commit]
    s --> ack2[Send the acknowledgement]
    m -- "RecordChangedException" --> r1[Roll back, then store CONFLICT<br/>in a new transaction]
    r1 --> ack2
    m -- "any other exception" --> l{Tries left?}
    l -- yes --> w[Roll back and wait] --> b
    l -- no --> r2[Roll back, then store FAILED<br/>in a new transaction]
    r2 --> ack2
```

- The row is inserted first if it is missing, and then locked. If two copies of the application get the same delivery, the second waits and finds the outcome of the first.
- A `FAILED` counts only for its own attempt. The next attempt, after a person chose "Send again", calls the method again. `SAVED` and `CONFLICT` count for ever.
- The acknowledgement is sent after the commit. If that fails, the event stays unread and comes again.

## Reading from Kafka

- One event per poll. Kafka's limit of 5 minutes is per poll, so the waits between tries must fit into it with a single event.
- An event that cannot be handled now, for example because the database is down, stays unread and is tried again without end.
- An event that cannot be read at all is logged by its position and skipped. If it was a delivery, it ends as `NO_ACK`, and a person can send it again.
- Topics are not created by the SDK. That is the server's job.

An `@OnState` or `@OnEnded` method has no stored outcome. If it takes longer than the limit, Kafka gives the event again, and nothing remembers that it was tried. This is the reason for the [warning](../applications/follow-the-progress.md#rules-for-these-methods) about time limits.

## Leaving the application alone

- The SDK's Kafka, transaction and JSON helpers are **not** Spring beans. If they were, Spring Boot would see, for example, a `KafkaTemplate` and not create the application's own.
- The SDK copies the application's `RestClient.Builder` and `JsonMapper` before it changes them.
- It has its own store for tokens, so the application's logins are not touched.
- StagePost's own messages always have the same JSON form. Only the record inside follows the application's Jackson settings.
- A producer setting that would make repeats unsafe is replaced for the SDK's own producer only.

## Logging

Messages of exceptions can contain customer data. `SafeCopy` keeps only their types and stack traces. Error codes for StagePost are made from the type, never from the message.

---

Previous: [Login and access](login-and-access.md) | Next: [Build and test](../contributing/build-and-test.md)
