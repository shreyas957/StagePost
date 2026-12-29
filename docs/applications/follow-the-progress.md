[Documentation](../README.md) / Applications

# Follow the progress

Your application can hear about a record on its way, and about one that ended without a delivery.

```java
@Component
class LoanProgress {

	private static final Logger log = LoggerFactory.getLogger(LoanProgress.class);

	/** A state with notify: true, such as committee. */
	@OnState("loan-application")
	public void onState(StateEvent event) {
		log.info("Loan {} is now in {}", event.recordKey(), event.state());
	}

	/** Ended without a delivery, for example declined or cancelled. */
	@OnEnded("loan-application")
	public void onEnded(EndedEvent event) {
		log.info("Loan {} ended as {} in {}", event.recordKey(), event.status(), event.endState());
	}

}
```

Both are optional. Import `StateEvent` and `EndedEvent` from `com.stagepost.sdk.receive`, not from `com.stagepost.api.event`.

## @OnState

Called when a record enters a state that has `notify: true` in the workflow file. `StateEvent` has `instanceId`, `workflow`, `state`, `visit` and `recordKey`, but no data.

## @OnEnded

Called when a record ended and will not be delivered:

| `status()` | `endState()` | What happened |
| --- | --- | --- |
| `CLOSED` | The end state, such as `declined` | It reached an end with `deliver: false` |
| `CANCELLED` | `null` | The starter cancelled it |
| `CANCELLED` | The end state, such as `approved` | The delivery failed, and a person [gave it up](../inbox/failed-deliveries.md) |

After a `CONFLICT` there is no event. Your own method caused it, so your application already knows.

## Rules for these methods

- **They can run more than once for the same event.** They must be safe to repeat.
- **They do not run in a transaction.** Add `@Transactional` if you need one.
- **Nothing waits for them.** One that fails is tried again like a save. After the last try it is logged and left behind, and StagePost does not hear about it.
- You can have several methods for one workflow.

> [!WARNING]
> **Give everything in these methods a time limit,** above all calls to other systems. If one event keeps a method busy for more than 5 minutes in all, tries and waits together, Kafka counts the application as gone and sends the event again. If the method then hangs again, this repeats without end. Later events wait behind it, and among them are **deliveries of finished records**.

With the default settings there are 4 tries and 21 seconds of waiting. A limit of 30 seconds per call is then safe: 4 × 30 + 21 is well below 300 seconds. With more retries, choose a shorter one. If you have several methods for the same event, add up their times.

If you really need more time, set `spring.kafka.consumer.properties.max.poll.interval.ms` in your application to a higher value. The SDK uses it if it is above 5 minutes.

---

Previous: [Receive finished records](receive-finished-records.md) | Next: [Change existing records](change-existing-records.md)
