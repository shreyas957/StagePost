[Documentation](../README.md) / Applications

# Install the SDK

The SDK is a Spring Boot starter. It starts workflows in StagePost, receives the finished records and makes sure that each one is saved once.

For a complete small application to copy, see [Connect an application](../getting-started/connect-an-application.md). This page explains what the SDK needs and why.

## What your application needs

| | |
| --- | --- |
| Java | 21 |
| Spring Boot | 4.2 or newer. The SDK does not start on 4.0 and 4.1 |
| A database | PostgreSQL, used through Spring's `DataSource`. JDBC and JPA both work |
| Kafka | The same Kafka as StagePost |
| A login provider | The same one as StagePost |

## The dependency

The SDK is not on Maven Central. [Install it](../getting-started/connect-an-application.md#1-install-the-sdk) into your Maven repository first, then add:

```xml
<dependency>
	<groupId>com.stagepost</groupId>
	<artifactId>stagepost-spring-boot-starter</artifactId>
	<version>0.0.1-SNAPSHOT</version>
</dependency>
<dependency>
	<groupId>org.springframework.boot</groupId>
	<artifactId>spring-boot-starter-security-oauth2-client</artifactId>
</dependency>
```

The starter brings Spring JDBC, Spring Kafka and the REST client. The second dependency is for [signing in to StagePost](sign-in.md). Leave it out only if you sign in another way.

The SDK brings no classes of StagePost's own database into your application, only the requests and answers.

## The table

The SDK needs one small table in your application's database, `workflow_inbox`. Its SQL is in the SDK's jar, in the file `stagepost/workflow_inbox.sql`. Copy it into your own migrations. The SDK does not create it for you, because nobody likes a library that changes their database.

| Column | Holds |
| --- | --- |
| `instance_id` | The instance in StagePost |
| `last_attempt` | The last delivery that was handled |
| `outcome` | `SAVED`, `CONFLICT` or `FAILED` |
| `error_code` | Why it failed |
| `updated_at` | When |

It never holds the record. Do not delete rows of deliveries that could still arrive again.

## What is checked at the start

The application does not start, and says why, if:

- `stagepost.url` or `stagepost.client-key` is missing
- the table `workflow_inbox` or one of its columns is missing
- the main transaction manager does not work on the main `DataSource`. The SDK could then save a record twice. This can happen with several databases. Mark the pair that belongs together as `@Primary`
- two `@OnDelivered` methods are for the same workflow, or an annotated method has the wrong parameter

It does start if StagePost or Kafka cannot be reached. They are only needed later. The login provider must be reachable at the start if you name it with an `issuer-uri`, because Spring Boot then asks it for its addresses.

## What the SDK leaves alone

The SDK uses your `spring.kafka` connection, your main database and your Jackson settings. It does not replace your own `KafkaTemplate`, listeners, `RestClient` or OAuth2 logins.

All settings are under [SDK settings](sdk-settings.md).

---

Previous: [Example workflows](../workflows/examples.md) | Next: [Start a workflow](start-a-workflow.md)
