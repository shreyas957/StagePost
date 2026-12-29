[Documentation](../README.md) / Reference

# Statuses

The status says how an instance is doing. It is the same for every workflow. The [state](../introduction/concepts.md#state-and-status) is something else.

```mermaid
stateDiagram-v2
    [*] --> RUNNING
    RUNNING --> DELIVERING: end with deliver true
    RUNNING --> CLOSED: end with deliver false
    RUNNING --> CANCELLED: starter cancels
    DELIVERING --> DELIVERED: saved
    DELIVERING --> CONFLICT: record had changed
    DELIVERING --> DELIVERY_FAILED: not saved, or no answer
    DELIVERY_FAILED --> DELIVERING: a person sends it again
    DELIVERY_FAILED --> DELIVERED: late answer, saved
    DELIVERY_FAILED --> CONFLICT: late answer, record had changed
    DELIVERY_FAILED --> CANCELLED: a person gives up
    DELIVERED --> [*]
    CONFLICT --> [*]
    CLOSED --> [*]
    CANCELLED --> [*]
```

| Status | Meaning | Ended |
| --- | --- | --- |
| `RUNNING` | The record is on its way through the states | No |
| `DELIVERING` | It is finished, and StagePost waits for the application to save it | No |
| `DELIVERED` | The application saved it | Yes |
| `DELIVERY_FAILED` | The application could not save it or did not answer. A person must [decide](../inbox/failed-deliveries.md) | No |
| `CONFLICT` | The existing record had changed in the meantime. Nothing was saved | Yes |
| `CLOSED` | It reached an end with `deliver: false`, such as "declined" | Yes |
| `CANCELLED` | The starter cancelled it, or a person gave up a failed delivery | Yes |

No other change than those in the picture is possible.

With `oneAtATime: true`, a record can be started again as soon as its last instance has ended.

An instance can skip `RUNNING` if its workflow begins with a condition that leads directly to an end.

---

Previous: [Kafka events](kafka-events.md) | Next: [Limits](limits.md)
