[Documentation](../README.md) / Applications

# Receive finished records

One method per workflow saves the finished records:

```java
@Component
class LoanWorkflow {

	private final JdbcClient jdbc;

	LoanWorkflow(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@OnDelivered("loan-application")
	public void save(DeliveredRecord<Loan> result) {
		Loan loan = result.data();
		this.jdbc.sql("insert into loan (reference, amount, country, product, risk_score) values (?, ?, ?, ?, ?)")
			.params(result.recordKey(), loan.amount(), loan.country(), loan.product(), loan.riskScore())
			.update();
	}

}
```

The method belongs to a Spring bean and takes exactly one `DeliveredRecord`.

| `DeliveredRecord` | |
| --- | --- |
| `data()` | The record, as your class. Fields that your class does not have are ignored by Spring Boot's normal Jackson settings |
| `recordKey()` | The key from the start |
| `endState()` | The end that was reached, such as `approved` |
| `baseVersion()` | The version from [`changing(...)`](change-existing-records.md), or `null` |
| `instanceId()`, `workflow()` | Where it comes from |

`Loan` can also be a `Map<String, Object>`.

## One transaction

The SDK runs your method in a database transaction, together with its own row in `workflow_inbox`. Both are saved, or neither is. If the same delivery arrives again, the SDK finds the row and does not call your method.

```mermaid
sequenceDiagram
    participant K as Kafka
    participant S as SDK
    participant M as Your method
    participant D as Your database
    participant P as StagePost
    K->>S: finished record
    rect rgba(100, 150, 220, 0.15)
    note over S,D: one transaction
    S->>D: was this delivery handled before?
    S->>M: save(record)
    M->>D: your insert or update
    S->>D: outcome SAVED
    end
    S->>P: acknowledgement SAVED, through Kafka
```

This gives you three rules:

- **Do not open your own transaction.** `@Transactional` is not needed. With `REQUIRES_NEW`, or with `@Async`, a record could be saved twice.
- **Use your main database.** The transaction covers only that one.
- **Anything else can happen twice.** If the method also sends an email or calls another system, that part is not protected. Let the receiver recognise repeats by `instanceId()`, or write a row and do it later.

## What StagePost is told

| Your method | Then | Status in StagePost |
| --- | --- | --- |
| returns | The transaction is committed | `DELIVERED` |
| throws `RecordChangedException` | Nothing is saved, and there is no second try | `CONFLICT` |
| throws anything else, also after the last retry | Nothing is saved | `DELIVERY_FAILED` |

## When your method fails

The SDK tries again after 1, 5 and 15 seconds, each time in a new transaction. That makes 4 tries. The number of retries is a [setting](sdk-settings.md).

If the last try fails too, StagePost is told that the delivery failed, with a short code that is made from the type of the exception. `DataIntegrityViolationException` becomes `DATA_INTEGRITY_VIOLATION`. The message of the exception is never sent, because it can contain customer data.

The record stays safe in StagePost. A person with a role in the workflow can [send it again](../inbox/failed-deliveries.md), for example after you have fixed the cause.

Two codes come from the SDK itself. They are not tried again:

| Code | Reason |
| --- | --- |
| `NO_HANDLER` | There is no `@OnDelivered` method for this workflow |
| `BAD_DATA` | The record does not fit into your class |

If the database or Kafka is down, the event is not lost and not counted as failed. The SDK keeps trying until it works.

## Several ends

A workflow can have more than one end with `deliver: true`. They all call the same method. Look at `endState()`:

```java
boolean withLimits = result.endState().equals("approved-with-limits");
```

## Several copies of your application

You can run several copies. They share the work, and each record is handled by one of them. A Kafka topic from StagePost has [3 parts](../operations/configuration.md) by default, so more than 3 copies do not make it faster.

## What is logged

The log shows the type of an exception and where it happened, but not its message. If you need more, log it in your own method, and keep customer data out of it.

---

Previous: [Start a workflow](start-a-workflow.md) | Next: [Follow the progress](follow-the-progress.md)
