[Documentation](../README.md) / Reference

# REST API

The address begins with `/api/v1`. Requests and answers are JSON, except for the upload of a workflow file.

Your application does not need this API if it uses the [SDK](../applications/start-a-workflow.md). People can use the pages instead.

| Method and path | Who | What it does |
| --- | --- | --- |
| [`POST /instances`](#start-a-workflow) | Application | Start a workflow with a record |
| [`GET /instances/{id}`](#read-an-instance) | Those who may see it | State, data and the actions I can take now |
| [`GET /instances/{id}/history`](#read-the-history) | Those who may see it | Every visit, action and version of the data |
| [`POST /instances/{id}/actions`](#take-an-action) | Person | Take an action |
| [`POST /instances/{id}/cancel`](#cancel-retry-and-close) | Starter | Stop a running instance |
| [`POST /instances/{id}/retry`](#cancel-retry-and-close) | Person with a role in the workflow, not the starter | Deliver again after a failure |
| [`POST /instances/{id}/close`](#cancel-retry-and-close) | The same | Give up on a failed delivery |
| [`GET /inbox`](#read-the-inbox) | Person | Records waiting for me |
| [`POST /clients`](#register-an-application) | Admin | Register an application |
| [`POST /clients/{clientKey}/workflows/{workflow}/drafts`](#upload-a-workflow) | Workflow owner | Upload and check a file |
| [`POST /clients/{clientKey}/workflows/{workflow}/versions/{version}/publish`](#publish-a-version) | Admin, not the uploader | Publish a draft |

"Those who may see it" are the application that started it, the starter, and people with a role in the workflow.

There is no request for reading a list of workflows, versions or applications. The pages show them.

## Login

Every request needs an access token:

```text
Authorization: Bearer <token>
```

Applications get one with their own client ID and secret (client credentials). People use a token of their own login. An application cannot act for a person. How StagePost tells them apart is under [Login provider](../operations/login-provider.md#how-stagepost-tells-people-and-applications-apart).

There is no session and no cookie on the API.

## Errors

Every error is `application/problem+json` with a `code`. All codes are under [Error codes](error-codes.md).

```json
{
  "title": "Conflict",
  "status": 409,
  "detail": "The record has moved since the page was opened",
  "code": "STALE_VIEW"
}
```

Use `code` in programs. `detail` is for people and can change.

## Start a workflow

`POST /api/v1/instances`, with the header `Idempotency-Key`.

```json
{
  "workflow": "loan-application",
  "recordKey": "LOAN-1",
  "starterId": "00000000-0000-4000-8000-000000000001",
  "pageUrl": "https://lending.example.com/loans/LOAN-1",
  "data": { "amount": 620000, "country": "SG", "product": "HOME" }
}
```

| Field | Needed | Meaning |
| --- | --- | --- |
| `workflow` | Yes | Name of a published workflow of this application |
| `recordKey` | Yes | What the record is about. At most 200 characters |
| `starterId` | Yes | The person's ID in the login provider. At most 200 characters |
| `data` | Yes | The record, a JSON object |
| `pageUrl` | No | Link to the application's own page: `https`, and exactly the registered host. At most 2000 characters |
| `previousData` | No | The record as it is now, if it is being changed |
| `baseVersion` | No | Its version, as text. At most 200 characters |

The answer is `201 Created`:

```json
{
  "instanceId": "816f1563-f3a8-4750-8e9a-71eb4298cc42",
  "status": "RUNNING",
  "state": "document-check",
  "visit": 1,
  "revision": 1
}
```

**`Idempotency-Key`** has 1 to 100 characters. Choose a new one for each start, and send the same one if you repeat a request that got no answer. The same key with the same content gives `200 OK` and the instance as it is now. The same key with other content gives `IDEMPOTENCY_KEY_REUSED`.

If the record is already in an open instance, the answer is `OPEN_INSTANCE_EXISTS`, with the `instanceId` of that one.

## Read an instance

`GET /api/v1/instances/{id}`

```json
{
  "instanceId": "816f1563-f3a8-4750-8e9a-71eb4298cc42",
  "workflow": "loan-application",
  "recordKey": "LOAN-1",
  "status": "RUNNING",
  "state": "committee",
  "visit": 4,
  "revision": 2,
  "starterId": "00000000-0000-4000-8000-000000000001",
  "pageUrl": "https://lending.example.com/loans/LOAN-1",
  "errorCode": null,
  "baseVersion": null,
  "data": { "amount": 620000, "country": "SG", "product": "HOME", "riskScore": 42 },
  "previousData": null,
  "availableActions": [
    { "name": "approve", "commentRequired": false, "requires": [], "people": 2, "peopleSoFar": 1 },
    { "name": "decline", "commentRequired": true, "requires": [], "people": 1, "peopleSoFar": 0 }
  ],
  "editableFields": []
}
```

`availableActions` and `editableFields` are what **this caller** can do now. They are empty for an application, and for a person who may not act. `errorCode` is the reason of a failed delivery.

## Read the history

`GET /api/v1/instances/{id}/history`

```json
{
  "instanceId": "816f1563-f3a8-4750-8e9a-71eb4298cc42",
  "visits": [
    {
      "visit": 2,
      "state": "credit-review",
      "enteredAt": "2026-12-29T11:58:17.664142Z",
      "leftAt": "2026-12-29T11:58:17.741230Z",
      "actions": [
        {
          "actorId": "00000000-0000-4000-8000-000000000003",
          "action": "done",
          "comment": "Income checked",
          "revision": 2,
          "actedAt": "2026-12-29T11:58:17.737508Z"
        }
      ]
    }
  ],
  "revisions": [
    {
      "revision": 2,
      "state": "credit-review",
      "changedBy": "00000000-0000-4000-8000-000000000003",
      "changedAt": "2026-12-29T11:58:17.735375Z",
      "data": { "amount": 620000, "country": "SG", "product": "HOME", "riskScore": 42 }
    }
  ]
}
```

This example is shortened. The real answer has every visit and every revision, oldest first. The `revision` of an action is the data that the person agreed to, with their own changes. `leftAt` is `null` for the visit where the record is now.

## Take an action

`POST /api/v1/instances/{id}/actions`

```json
{
  "visit": 2,
  "action": "done",
  "comment": "Income checked",
  "changes": { "riskScore": 42 }
}
```

| Field | Needed | Meaning |
| --- | --- | --- |
| `visit` | Yes | The visit that the person was looking at |
| `action` | Yes | Name of the action |
| `comment` | If the action requires it | At most 2000 characters |
| `changes` | No | New values, only for fields in `editableFields` |

The answer has the same form as for a start, and says where the record is now. If more people must choose this action, `state` and `visit` are unchanged.

What is checked, and in which order, is under [Who may act](../workflows/who-may-act.md#the-order-of-the-checks).

## Cancel, retry and close

These three have no body. The answer has the same form as for a start.

| Request | Possible in status | Then |
| --- | --- | --- |
| `POST /api/v1/instances/{id}/cancel` | `RUNNING` | `CANCELLED` |
| `POST /api/v1/instances/{id}/retry` | `DELIVERY_FAILED` | `DELIVERING` |
| `POST /api/v1/instances/{id}/close` | `DELIVERY_FAILED`, unless the error code is `NO_ACK` | `CANCELLED` |

In any other status the answer is `INVALID_STATUS`.

## Read the inbox

`GET /api/v1/inbox`

```json
[
  {
    "instanceId": "816f1563-f3a8-4750-8e9a-71eb4298cc42",
    "workflow": "loan-application",
    "recordType": "loan",
    "recordKey": "LOAN-1",
    "status": "RUNNING",
    "state": "document-check",
    "visit": 1,
    "starterId": "00000000-0000-4000-8000-000000000001",
    "waitingSince": "2026-12-29T11:58:17.419830Z"
  }
]
```

First the records that the person can act on, the longest wait first, then failed deliveries that they can retry. At most 200 of each. There are no pages.

## Register an application

`POST /api/v1/clients`

```json
{
  "clientKey": "lending",
  "oauthClientId": "lending-service",
  "ownerRole": "LENDING_OWNER",
  "pageUrlHost": "lending.example.com"
}
```

`pageUrlHost` can be left out. The answer is `201 Created` with the same fields. What they mean is under [Register an application](../operations/register-an-application.md#2-register-it-in-stagepost).

## Upload a workflow

`POST /api/v1/clients/{clientKey}/workflows/{workflow}/drafts`

The body is the workflow file itself, not JSON. The `Content-Type` is `application/yaml`, `application/x-yaml`, `text/yaml`, `text/x-yaml` or `text/plain`.

`201 Created`:

```json
{
  "workflow": "note",
  "version": 1,
  "status": "DRAFT",
  "warnings": [
    { "line": 3, "message": "a record can be delivered without anyone except the starter acting on it" }
  ]
}
```

A file with problems is not saved. The answer lists them:

```json
{
  "title": "Unprocessable Content",
  "status": 422,
  "detail": "The workflow file has problems",
  "code": "INVALID_WORKFLOW",
  "problems": [
    { "line": 8, "message": "state check (TASK): unknown setting 'notby'" },
    { "line": 11, "message": "state approved (END): 'deliver' is missing" }
  ]
}
```

## Publish a version

`POST /api/v1/clients/{clientKey}/workflows/{workflow}/versions/{version}/publish`

Without warnings, no body is needed. PowerShell sends a content type even without a body, and gets a 415. There, send `{}` as JSON. With warnings, give a reason of at most 2000 characters:

```json
{ "warningsReason": "Notes need no second person" }
```

The answer is the version, now with the status `PUBLISHED`. Without a reason, the answer to a version with warnings is `WARNINGS_NOT_ACCEPTED`, with the warnings under `problems`.

---

Previous: [Troubleshooting the server](../operations/troubleshooting.md) | Next: [Error codes](error-codes.md)
