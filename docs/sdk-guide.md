# Using the SDK

How to connect a Spring Boot application to StagePost. The examples are a small lending application on http://localhost:8081 that uses the `loan-application` workflow and the development login from [login-setup.md](login-setup.md).

With the SDK, an application starts workflows and receives the finished records. It keeps its own database, and a record reaches its tables only when the workflow has finished.

Needed: Java 21, Spring Boot 4.2 or newer, a PostgreSQL database of its own, and Kafka.

## 1. Get the library

The SDK is not on Maven Central. Install it into the local Maven repository (`~/.m2`), from the `stagepost` folder:

```powershell
.\mvnw.cmd -pl stagepost-spring-boot-starter -am install -DskipTests -DskipITs
```

This also installs `stagepost-api` and the parent POM, which it needs. Repeat it after every change in StagePost.

Then, in the application's `pom.xml`:

```xml
<dependency>
	<groupId>com.stagepost</groupId>
	<artifactId>stagepost-spring-boot-starter</artifactId>
	<version>0.0.1-SNAPSHOT</version>
</dependency>
<!-- signs in to StagePost, and signs people in to this application -->
<dependency>
	<groupId>org.springframework.boot</groupId>
	<artifactId>spring-boot-starter-security-oauth2-client</artifactId>
</dependency>
<dependency>
	<groupId>org.springframework.boot</groupId>
	<artifactId>spring-boot-starter-webmvc</artifactId>
</dependency>
<dependency>
	<groupId>org.springframework.boot</groupId>
	<artifactId>spring-boot-starter-flyway</artifactId>
</dependency>
<dependency>
	<groupId>org.flywaydb</groupId>
	<artifactId>flyway-database-postgresql</artifactId>
</dependency>
<dependency>
	<groupId>org.postgresql</groupId>
	<artifactId>postgresql</artifactId>
	<scope>runtime</scope>
</dependency>
```

The SDK brings Spring JDBC, Spring Kafka and the REST client with it. JPA works too: add `spring-boot-starter-data-jpa`.

## 2. Settings

```properties
server.port=8081

# this application's own database, not StagePost's
spring.datasource.url=jdbc:postgresql://localhost:5433/lending
spring.datasource.username=stagepost
spring.datasource.password=secret

spring.kafka.bootstrap-servers=localhost:9092

stagepost.url=http://localhost:8080
stagepost.client-key=lending

# the application itself, when it calls StagePost
spring.security.oauth2.client.registration.stagepost.client-id=lending-service
spring.security.oauth2.client.registration.stagepost.client-secret=lending-service-dev-secret
spring.security.oauth2.client.registration.stagepost.authorization-grant-type=client_credentials
spring.security.oauth2.client.provider.stagepost.token-uri=http://localhost:8180/realms/stagepost/protocol/openid-connect/token

# people signing in to this application
spring.security.oauth2.client.registration.lending-web.provider=company-login
spring.security.oauth2.client.registration.lending-web.client-id=lending-web
spring.security.oauth2.client.registration.lending-web.client-secret=lending-web-dev-secret
spring.security.oauth2.client.registration.lending-web.scope=openid
spring.security.oauth2.client.provider.company-login.issuer-uri=http://localhost:8180/realms/stagepost
```

The registration for StagePost must be named `stagepost`. The `lending` database does not exist yet; create it once, with StagePost's containers running:

```powershell
docker compose exec postgres createdb -U stagepost lending
```

All settings of the SDK:

| Setting | Default | Meaning |
| --- | --- | --- |
| `stagepost.url` | Must be set | Address of the StagePost server |
| `stagepost.client-key` | Must be set | The key this application is registered under. It is part of the Kafka topic names |
| `stagepost.person-id-claim` | `sub` | The login claim with a person's ID. Must be the same as `stagepost.security.person-id-claim` in the server |
| `stagepost.token-parameters.<name>` | None | One more field for the token request, for login providers that need it, such as `stagepost.token-parameters.audience=stagepost` |
| `stagepost.save-retries` | `3` | How often a failed method is tried again, 0 to 10. The waits are 1, 5 and then 15 seconds |
| `stagepost.connect-timeout` | `2s` | Limit for connecting to StagePost |
| `stagepost.read-timeout` | `10s` | Limit for StagePost's answer, for each of 3 tries |
| `stagepost.listener-enabled` | `true` | `false` receives nothing. Kafka and `workflow_inbox` are then not used, which helps in the application's own tests |
| `stagepost.enabled` | `true` | `false` switches the whole SDK off |

## 3. The tables

The SDK needs one small table in the application's database. It remembers which deliveries were handled, so a record is saved once. It never holds the record.

`src/main/resources/db/migration/V1__tables.sql`:

```sql
-- from stagepost/workflow_inbox.sql in the SDK's jar
create table workflow_inbox (
  instance_id  uuid primary key,
  last_attempt int  not null,
  outcome      text check (outcome in ('SAVED', 'CONFLICT', 'FAILED')),
  error_code   text,
  updated_at   timestamptz not null default now()
);

-- this application's own table
create table loan (
  reference  text primary key,
  amount     numeric not null,
  country    text not null,
  product    text not null,
  risk_score int,
  version    int not null default 1
);
```

Without `workflow_inbox`, the application does not start and says so.

## 4. Before the first start

In StagePost, once:

1. An admin registers the application with `POST /api/v1/clients`, with the client key `lending` and the OAuth client `lending-service`. See [login-setup.md](login-setup.md#development).
2. The workflow is uploaded by the role given as `ownerRole` and published by an admin.

## 5. Start a workflow

```java
public record Loan(String reference, BigDecimal amount, String country, String product, Integer riskScore) {
}
```

```java
@RestController
class LoanController {

	private final Workflows workflows;

	LoanController(Workflows workflows) {
		this.workflows = workflows;
	}

	@PostMapping("/loans")
	InstanceAnswer apply(@RequestBody Loan loan) {
		return this.workflows.start(WorkflowStart.of("loan-application")
			.recordKey(loan.reference())
			.data(loan));
	}

}
```

- **The starter** is the person signed in to this application. If nobody is signed in, for example in a scheduled job, set `.starterId(...)`. It must be the ID that person has in the login provider, or the rule that starters cannot approve their own records does not work.
- **A `POST` needs a CSRF token** with Spring Security's normal browser login. Thymeleaf forms send it by themselves; a script or REST client gets 403 without it.
- **`.data(...)`** takes any object or `Map` that becomes a JSON object, with the application's own Jackson settings. The JSON names must match `fields` in the workflow file.
- **`.pageUrl(...)`** is optional and links to this application's page for the record. It must use `https` and the host registered for this application.
- **After a timeout** the SDK sends the same request again with the same key, 3 tries in total, so it cannot start twice.

When it does not work, `start` throws `StartFailedException`:

```java
try {
	this.workflows.start(start);
}
catch (StartFailedException ex) {
	if (ex.code() == ErrorCode.OPEN_INSTANCE_EXISTS) {
		// this record is already in a workflow: ex.openInstanceId()
	}
	else if (ex.code() == null) {
		// no usable answer: the instance may or may not exist
	}
}
```

With a code, nothing was started, except with `INTERNAL_ERROR`: then the instance may or may not exist. Then, and without a code, starting again is safe: if the first start did arrive, the second gets `OPEN_INSTANCE_EXISTS`. For workflows with `oneAtATime: false`, set the same `.idempotencyKey(...)` on both instead.

## 6. Save the finished record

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
			.params(loan.reference(), loan.amount(), loan.country(), loan.product(), loan.riskScore())
			.update();
	}

}
```

The method runs in a database transaction together with the SDK's row in `workflow_inbox`. Both are saved or neither, so a delivery that arrives again is not saved again.

| The method | Then |
| --- | --- |
| Returns | The transaction commits, and the instance becomes `DELIVERED` |
| Throws `RecordChangedException` | Nothing is saved, no retry, and the instance becomes `CONFLICT` |
| Throws anything else | Nothing is saved. After 4 tries the instance becomes `DELIVERY_FAILED`, with a code made from the exception's type, such as `DATA_INTEGRITY_VIOLATION`. A person can then retry it in StagePost |

- **There is one such method per workflow,** or the application does not start. `result.endState()` tells which end was reached.
- **No own transaction.** `@Transactional` is not needed. With `REQUIRES_NEW` or `@Async`, a record could be saved twice.
- **Only this application's database is protected.** An email or a call to another system from this method can happen twice.
- **The data comes back as `Loan`.** Fields the class does not have are ignored. If the data does not fit, the code is `BAD_DATA`. Without a method for the workflow, it is `NO_HANDLER`.
- **The log shows only the exception's type and place,** not its message, because that can contain customer data.

## 7. Hear about states and endings

```java
	/** A state with notify: true, such as committee. */
	@OnState("loan-application")
	public void onState(StateEvent event) {
		log.info("Loan {} is now in {}", event.recordKey(), event.state());
	}

	/** Ended without a delivery: CLOSED, for example declined, or CANCELLED. */
	@OnEnded("loan-application")
	public void onEnded(EndedEvent event) {
		log.info("Loan {} ended as {} in {}", event.recordKey(), event.status(), event.endState());
	}
```

Both are optional. They can run more than once for the same event, so they must be safe to repeat. They run outside a transaction, and one that keeps failing is logged and left behind. `endState` is null after a cancel.

Import `StateEvent` and `EndedEvent` from `com.stagepost.sdk.receive`, not from `com.stagepost.api.event`.

## 8. Change something that already exists

Give the old record and its version when starting. StagePost then shows old and new side by side.

```java
this.workflows.start(WorkflowStart.of("beneficiary-change")
	.recordKey(current.id())
	.changing(current, current.version())
	.data(proposed));
```

At the end, check the version in the write itself:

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

`baseVersion` is text, because one team may use a number and another a time. After a conflict the newer record stays as it is, and the starter begins again.

## Other logins

- **A token on this application's own API** (`spring-boot-starter-security-oauth2-resource-server`) also works: the starter is read from the bearer token.
- **Another way of knowing the person:** a bean of type `StarterIdProvider`, for example `() -> session.userId()`.
- **Another way of signing in to StagePost:** a bean of type `ServiceLogin`, which adds the headers.

## When something does not work

| What you see | Reason |
| --- | --- |
| `NOT_SIGNED_IN` on start | StagePost does not accept the token: check the audience and the issuer |
| `NOT_PERMITTED` on start | This OAuth client is not registered in StagePost |
| `WORKFLOW_NOT_FOUND` | Nothing is published under that name for this client key |
| `no person is signed in` | See "The starter" in step 5 |
| Nothing arrives | Is `stagepost.client-key` exactly the registered key? New topics are found within 30 seconds |
| Warnings about `UNKNOWN_TOPIC_OR_PARTITION` | The topics do not exist until the application is registered in StagePost |
| `DELIVERY_FAILED` with `NO_ACK` | This application did not answer for 15 minutes. If it was only stopped, start it: it catches up by itself |
