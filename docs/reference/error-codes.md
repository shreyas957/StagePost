[Documentation](../README.md) / Reference

# Error codes

Every error of the [REST API](rest-api.md) has a `code`. In the SDK the same codes are in the enum `ErrorCode`.

| Status | Code | When |
| --- | --- | --- |
| 400 | `BAD_REQUEST` | Broken JSON, a missing header or field, or a value that is too long. Also other requests that the server cannot handle, such as a wrong method (405) or content type (415), which keep their own status |
| 401 | `NOT_SIGNED_IN` | No valid login |
| 403 | `NOT_PERMITTED` | The caller may not do this at all: for example, publish without the admin role, publish their own upload, or cancel a record of someone else |
| 403 | `ROLE_MISSING` | The person does not have the role of this state |
| 403 | `NOT_ALLOWED_HERE` | `notBy` stops this person. Also when the starter tries to retry or close a failed delivery |
| 404 | `NOT_FOUND` | Unknown, or the caller may not see it. The two look the same on purpose |
| 404 | `WORKFLOW_NOT_FOUND` | This application has no published workflow with this name |
| 409 | `OPEN_INSTANCE_EXISTS` | The record is already in a workflow. `instanceId` names it |
| 409 | `STALE_VIEW` | The record has moved since the person looked at it |
| 409 | `ALREADY_ACTED` | The person has already acted in this visit |
| 409 | `INVALID_STATUS` | Not possible in this status. Also for publishing a version that is not a draft or is older than the published one |
| 409 | `IDEMPOTENCY_KEY_REUSED` | The same key was sent with other content |
| 413 | `DATA_TOO_LARGE` | The record is over the [limit](limits.md) |
| 422 | `UNKNOWN_ACTION` | This state has no such action |
| 422 | `INVALID_DATA` | A value is missing, has the wrong type, cannot be changed here or cannot be stored |
| 422 | `CONDITION_FAILED` | A [condition](../workflows/conditions.md#fields-without-a-value) could not run |
| 422 | `INVALID_WORKFLOW` | The workflow file has problems. `problems` lists them |
| 422 | `WARNINGS_NOT_ACCEPTED` | The version has warnings and needs a reason. `problems` lists them |
| 500 | `INTERNAL_ERROR` | A fault in the server |

## More fields

| Field | With | Holds |
| --- | --- | --- |
| `fields` | `INVALID_DATA`, if it is about fields | The names of the fields |
| `instanceId` | `OPEN_INSTANCE_EXISTS` | The open instance |
| `problems` | `INVALID_WORKFLOW`, `WARNINGS_NOT_ACCEPTED` | `line` and `message` of each problem |

Errors name fields, but never show their values.

## Error codes of deliveries

A failed delivery has an `errorCode` too, such as `NO_ACK` or `QUERY_TIMEOUT`. These are different codes. They are listed under [Failed deliveries](../inbox/failed-deliveries.md#what-the-codes-mean).

---

Previous: [REST API](rest-api.md) | Next: [Kafka events](kafka-events.md)
