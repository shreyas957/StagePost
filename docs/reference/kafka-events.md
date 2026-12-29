[Documentation](../README.md) / Reference

# Kafka events

The messages between StagePost and an application. The [SDK](../applications/receive-finished-records.md) handles all of this for you. You need this page if you want to look into a topic, or connect an application that does not use Spring Boot.

| Topic | From | Messages |
| --- | --- | --- |
| `workflow.events.<client key>` | StagePost | `DELIVER`, `ENDED`, `STATE_ENTERED` |
| `workflow.acks.<client key>` | The application | Acknowledgements |

- The value of each message is one JSON object as text. There are no special headers.
- The key is the `instanceId`, so the events of one instance stay in order.
- **Every event can arrive more than once.**
- New fields can be added later. Ignore those that you do not know.

## DELIVER

The record reached an end with `deliver: true`. This is the only event with data, and the only one that must be acknowledged.

```json
{
  "eventId": "59043730-f9dd-4269-af19-82bd667a9ee0",
  "type": "DELIVER",
  "instanceId": "816f1563-f3a8-4750-8e9a-71eb4298cc42",
  "attempt": 1,
  "workflow": "loan-application",
  "endState": "approved",
  "recordKey": "LOAN-1",
  "baseVersion": null,
  "data": { "amount": 620000, "country": "SG", "product": "HOME", "riskScore": 42 }
}
```

`attempt` is 1 for the first delivery and goes up by one when a person sends it again. The data is then the same, and the `eventId` is new.

## ENDED

The instance ended and nothing will be delivered.

```json
{
  "eventId": "50682d2d-998d-4855-aca7-4dabc40ebc9b",
  "type": "ENDED",
  "instanceId": "8d1890a1-a255-4bba-bf71-052659f8dde6",
  "workflow": "refund",
  "status": "CANCELLED",
  "endState": null,
  "recordKey": "R-2"
}
```

| `status` | `endState` | What happened |
| --- | --- | --- |
| `CLOSED` | The end that was reached | An end with `deliver: false` |
| `CANCELLED` | `null` | The starter cancelled it |
| `CANCELLED` | The end that was reached | The delivery failed, and a person gave it up |

## STATE_ENTERED

The record entered a state with `notify: true`.

```json
{
  "eventId": "007e205c-d025-4dd1-8bea-a2cb8926b9ed",
  "type": "STATE_ENTERED",
  "instanceId": "816f1563-f3a8-4750-8e9a-71eb4298cc42",
  "workflow": "loan-application",
  "state": "committee",
  "visit": 4,
  "recordKey": "LOAN-1"
}
```

## Acknowledgement

The application's answer to a `DELIVER`:

```json
{
  "instanceId": "816f1563-f3a8-4750-8e9a-71eb4298cc42",
  "attempt": 1,
  "outcome": "FAILED",
  "errorCode": "QUERY_TIMEOUT"
}
```

| `outcome` | Meaning |
| --- | --- |
| `SAVED` | The record is saved |
| `CONFLICT` | The existing record had changed. Nothing was saved |
| `FAILED` | The record could not be saved |

- `attempt` is the one from the `DELIVER`. A `FAILED` for an older attempt is ignored.
- `errorCode` is only for `FAILED`: capital letters, digits and `_`, at most 64. Anything else, and `NO_ACK`, is stored as `UNKNOWN`. Never send the message of an error, because it can contain customer data.
- An acknowledgement counts only for instances of the application that the topic belongs to.
- StagePost skips messages that it cannot read.

## Without the SDK

An application in another language can use the [REST API](rest-api.md) and these messages directly. It must then do what the SDK does:

1. Send an acknowledgement only after the record is really saved.
2. Recognise a delivery that arrives again, and send the earlier answer instead of saving twice. The safe way is a row per `instanceId`, saved in the same transaction as the record.
3. Mark a message as read only after the acknowledgement was sent.
4. Read each topic from the beginning when it sees it for the first time.

Only the SDK has been tested against StagePost.

---

Previous: [Error codes](error-codes.md) | Next: [Statuses](statuses.md)
