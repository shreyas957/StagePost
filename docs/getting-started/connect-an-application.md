[Documentation](../README.md) / Getting started

# Connect an application

You build a small lending application that starts loans in StagePost and saves the approved ones in its own database. It has two Java classes and one record.

Before you begin, do [Run your first workflow](run-your-first-workflow.md). It registers the application `lending` and publishes the workflow that is used here.

## 1. Install the SDK

The SDK is not on Maven Central. Install it into your local Maven repository, from StagePost's folder:

```powershell
.\mvnw.cmd -pl stagepost-spring-boot-starter -am install -DskipTests -DskipITs
```

On Linux or macOS, use `./mvnw` instead of `.\mvnw.cmd`. Repeat this after every change in StagePost.

## 2. Create the project

A new folder next to StagePost, with this `pom.xml`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
	<modelVersion>4.0.0</modelVersion>
	<parent>
		<groupId>org.springframework.boot</groupId>
		<artifactId>spring-boot-starter-parent</artifactId>
		<version>4.2.1</version>
	</parent>
	<groupId>com.example</groupId>
	<artifactId>lending</artifactId>
	<version>0.0.1-SNAPSHOT</version>
	<properties>
		<java.version>21</java.version>
	</properties>
	<dependencies>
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
	</dependencies>
	<build>
		<plugins>
			<plugin>
				<groupId>org.springframework.boot</groupId>
				<artifactId>spring-boot-maven-plugin</artifactId>
			</plugin>
		</plugins>
	</build>
</project>
```

## 3. Create its database

The application has its own database. For this example it can be in the same PostgreSQL container. In StagePost's folder:

```powershell
docker compose exec postgres createdb -U stagepost lending
```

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
  risk_score int
);
```

`workflow_inbox` belongs to the SDK. It remembers which deliveries were handled, so that a record is saved once. It never holds the record itself.

## 4. Settings

`src/main/resources/application.properties`:

```properties
server.port=8081
# browsers share cookies between ports, so without this you would lose your login in StagePost
server.servlet.session.cookie.name=LENDING_SESSION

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

There are two logins, and they are different things. One is the application signing in to StagePost. The other is a person signing in to the application. [Sign in to StagePost](../applications/sign-in.md) explains both.

## 5. The code

All three files are in `src/main/java/com/example/lending`.

`Loan.java`, the record:

```java
package com.example.lending;

import java.math.BigDecimal;

public record Loan(String reference, BigDecimal amount, String country, String product, Integer riskScore) {
}
```

`LendingApplication.java`, which also starts loans:

```java
package com.example.lending;

import com.stagepost.api.instance.InstanceAnswer;
import com.stagepost.sdk.start.WorkflowStart;
import com.stagepost.sdk.start.Workflows;
import java.math.BigDecimal;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.web.csrf.CsrfToken;

@SpringBootApplication
@RestController
public class LendingApplication {

	private final Workflows workflows;

	LendingApplication(Workflows workflows) {
		this.workflows = workflows;
	}

	public static void main(String[] args) {
		SpringApplication.run(LendingApplication.class, args);
	}

	@GetMapping(path = "/", produces = "text/html")
	String form(CsrfToken csrf) {
		return """
				<form method="post" action="/loans">
					<input type="hidden" name="%s" value="%s">
					<input name="reference" value="LOAN-2"> <input name="amount" value="30000">
					<button>Apply</button>
				</form>""".formatted(csrf.getParameterName(), csrf.getToken());
	}

	@PostMapping("/loans")
	InstanceAnswer apply(@RequestParam String reference, @RequestParam BigDecimal amount) {
		Loan loan = new Loan(reference, amount, "SG", "HOME", null);
		return this.workflows.start(WorkflowStart.of("loan-application")
			.recordKey(loan.reference())
			.data(loan));
	}

}
```

`LoanWorkflow.java`, which saves the finished ones:

```java
package com.example.lending;

import com.stagepost.sdk.receive.DeliveredRecord;
import com.stagepost.sdk.receive.OnDelivered;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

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

## 6. Run it

Build and start it in its own folder, with StagePost still running. StagePost's Maven works for this project too:

```powershell
..\stagepost\mvnw.cmd spring-boot:run
```

If you did [Run your first workflow](run-your-first-workflow.md), the loan `LOAN-1` has been waiting in Kafka. The application saves it at once, and its status in StagePost becomes `DELIVERED`. Look at the table, from StagePost's folder:

```powershell
docker compose exec postgres psql -U stagepost -d lending -c 'select * from loan'
```

Now start one from the application:

1. Open <http://localhost:8081> and sign in as `officer1`.
2. Choose **Apply**. The answer shows the new instance in `document-check`.
3. In StagePost, accept it as `officer2`, enter a risk score of 70 or less as `analyst`, and approve it as `manager`. A loan of 30,000 does not go to the committee.
4. Look at the table again. `LOAN-2` is there.

You did not tell the application who the starter is. The SDK took that from the login of `officer1`.

## Where to go from here

- [Start a workflow](../applications/start-a-workflow.md) with errors, links and retries
- [Receive finished records](../applications/receive-finished-records.md): what happens when your method fails
- [Change existing records](../applications/change-existing-records.md) without overwriting newer data
- [Write your own workflow](../workflows/write-a-workflow.md)

---

Previous: [Run your first workflow](run-your-first-workflow.md) | Next: [Write a workflow](../workflows/write-a-workflow.md)
