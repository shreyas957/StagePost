[Documentation](../README.md) / Applications

# Change existing records

Often the workflow is not about a new record but about a change, such as a new account number for a beneficiary. While people are checking it, someone else may change the same beneficiary. The finished change must not overwrite that silently.

## Send the old data at the start

```java
this.workflows.start(WorkflowStart.of("beneficiary-change")
	.recordKey(current.id())
	.changing(current, current.version())
	.data(proposed));
```

`changing` takes the record as it is now, and its version. The version can be a number, a time or anything else that changes with every update. StagePost keeps it as text and gives it back at the end.

- The record page shows **Before** and **After** next to each other and marks what is different.
- [Conditions](../workflows/conditions.md) can read the old values as `previous.<field>`.
- The old data has the same [size limit](../reference/limits.md) as the new data.

`proposed` must be the whole record as it should become, not only the changed fields.

## Check the version when saving

```java
@OnDelivered("beneficiary-change")
public void save(DeliveredRecord<Beneficiary> result) {
	int rows = this.jdbc.sql("""
			update beneficiary set name = ?, iban = ?, version = version + 1
			where id = ? and version = ?""")
		.params(result.data().name(), result.data().iban(), result.recordKey(),
				Integer.valueOf(result.baseVersion()))
		.update();
	if (rows == 0) {
		throw new RecordChangedException();
	}
}
```

The check is part of the `update` itself. Reading the version first and updating afterwards would leave a gap in which someone else can write.

## What happens after a conflict

`RecordChangedException` tells StagePost that the record has changed in the meantime:

- Nothing is saved, and the newer record stays as it is.
- The instance ends with the status `CONFLICT`. It cannot be sent again, because that would overwrite the newer data.
- The record is free for a new workflow. The starter begins again, with the new data in front of them.

StagePost never finds a conflict by itself. Without the check in your method, the last one to save wins.

---

Previous: [Follow the progress](follow-the-progress.md) | Next: [Sign in to StagePost](sign-in.md)
