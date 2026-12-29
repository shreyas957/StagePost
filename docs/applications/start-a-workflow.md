[Documentation](../README.md) / Applications

# Start a workflow

```java
InstanceAnswer instance = this.workflows.start(WorkflowStart.of("loan-application")
	.recordKey(loan.reference())
	.data(loan));
```

`Workflows` is a Spring bean from the SDK. The call returns when StagePost has created the instance. Do not save the record in your own table yet: you get it back when it is finished.

`InstanceAnswer` has `instanceId`, `status`, `state`, `visit` and `revision`.

## What to give

| Method | Needed | Meaning |
| --- | --- | --- |
| `WorkflowStart.of(name)` | Yes | The workflow, as in its file |
| `recordKey(...)` | Yes | What the record is about, such as a loan reference. At most 200 characters |
| `data(...)` | Yes | The record: any object or `Map` that becomes a JSON object |
| `starterId(...)` | Only if nobody is signed in | See [The starter](#the-starter) |
| `pageUrl(...)` | No | A link to your own page for this record. StagePost shows it on the record page |
| `changing(old, version)` | No | The old data and its version, when the record [changes something that exists](change-existing-records.md) |
| `idempotencyKey(...)` | No | See [Starting twice](#starting-twice) |

- **Data** is written with your application's own Jackson settings. The JSON names must be the same as under `fields` in the workflow file.
- **Record key:** lists and the pages show it, so do not use anything secret.
- **Page link:** it must start with `https` and use exactly the host that was given when your application was [registered](../operations/register-an-application.md), with the port if there is one. At most 2000 characters.

## The starter

The starter is the person who starts the workflow. The SDK takes their ID from the current login of your application.

If nobody is signed in, for example in a scheduled job, the call fails with a clear message. Set the starter yourself then:

```java
WorkflowStart.of("loan-application")
	.starterId(personId)
	.recordKey(loan.reference())
	.data(loan)
```

> [!IMPORTANT]
> The ID must be the one that StagePost sees when the same person signs in there. A user name or an email is usually something else. If the IDs differ, the rule that starters cannot approve their own records **silently stops working**. How to check it is under [Login provider](../operations/login-provider.md#3-check-one-persons-id).

StagePost has to trust your application here. It cannot find out whether the starter is really the person you name.

## When it does not work

`start` throws a `StartFailedException`:

```java
try {
	this.workflows.start(start);
}
catch (StartFailedException ex) {
	if (ex.code() == ErrorCode.OPEN_INSTANCE_EXISTS) {
		// this record is already in a workflow: ex.openInstanceId()
	}
	else if (ex.code() == null || ex.code() == ErrorCode.INTERNAL_ERROR) {
		// not certain: the instance may or may not exist
	}
	else {
		// refused, and nothing was started
	}
}
```

| `code()` | Reason |
| --- | --- |
| `OPEN_INSTANCE_EXISTS` | The record is already in a workflow |
| `INVALID_DATA` | A field is missing or has the wrong type, or the page link is not allowed |
| `CONDITION_FAILED` | The workflow begins with a condition that could not run |
| `DATA_TOO_LARGE` | The record is over the [size limit](../reference/limits.md) |
| `WORKFLOW_NOT_FOUND` | Your application has no published workflow with this name |
| `BAD_REQUEST` | For example, a record key with more than 200 characters |
| `IDEMPOTENCY_KEY_REUSED` | You used the same key for something else |
| `NOT_SIGNED_IN`, `NOT_PERMITTED` | The login of your application. See [Troubleshooting](troubleshooting.md) |
| `INTERNAL_ERROR` | A fault in StagePost. The instance may exist |
| `null` | No usable answer, or your application could not sign in. The instance may exist |

If nobody is signed in, or the record cannot be written as a JSON object, you get an `IllegalStateException` or `IllegalArgumentException` instead. These are mistakes in the code.

## Starting twice

If StagePost does not answer, or something in front of it answers 502, 503 or 504, the SDK sends the same request again. It tries 3 times in total. Each try has the same *idempotency key*, so StagePost recognises it and does not start a second instance.

If all three fail, the instance may exist. You can simply call `start` again:

- Normally the second call gets `OPEN_INSTANCE_EXISTS` if the first one did arrive, and you know the ID from `openInstanceId()`.
- For workflows with `oneAtATime: false`, set the same `idempotencyKey(...)` on both calls. Then the second call returns the first instance. A key has 1 to 100 ASCII characters, and belongs to one start only.

## From a web form

With Spring Security's normal browser login, a `POST` to your own application needs a CSRF token. Thymeleaf forms send it by themselves. A script or a REST client gets 403 without it. This has nothing to do with StagePost, but it is often the first thing that goes wrong.

---

Previous: [Install the SDK](install-the-sdk.md) | Next: [Receive finished records](receive-finished-records.md)
