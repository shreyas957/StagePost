[Documentation](../README.md) / Operations

# Server settings

All settings of the StagePost server. Those of the SDK are under [SDK settings](../applications/sdk-settings.md).

The server is a Spring Boot application, so there are several ways to set them:

- **Environment variables.** Best for a server. Write the name in capital letters, turn `.` into `_`, and leave out `-`: `stagepost.security.roles-claim` becomes `STAGEPOST_SECURITY_ROLESCLAIM`.
- **A file** `config/application.properties` in the folder where the server is started. If you have several environments, use [one folder for each](#environments).
- **On the command line:** `java -jar stagepost-server-0.0.1-SNAPSHOT.jar --server.port=9000`.

The command line wins over environment variables, and those win over the files.

## Environments

The project's `config` folder has one folder for each environment. Only `dev` exists so far:

```text
config
├── db/migration                    the tables, the same everywhere
└── dev
    ├── application-dev.properties  the settings of the server
    └── keycloak                    the development login
```

The name of the environment is a Spring profile. The server reads only the file that ends in that name. Without a choice, it is `dev`.

To add `sit`:

1. Create `config/sit/application-sit.properties` with the [settings you must set](#what-you-must-set), the database and Kafka.
2. Start the server in the folder that contains `config`, with `SPRING_PROFILES_ACTIVE=sit`. In PowerShell:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'sit'
java -jar stagepost-server\target\stagepost-server-0.0.1-SNAPSHOT.jar
```

> [!IMPORTANT]
> Always put the environment into the file name. Spring Boot reads a plain `application.properties` from every folder in `config`, whatever the environment is.

Keep passwords and secrets out of these files if they are in Git. Set them as environment variables. The secrets in `config/dev` are public: do not use them on a server.

## What you must set

Without these five the server does not start, or nobody can sign in:

| Setting | Environment variable | Value |
| --- | --- | --- |
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` | `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUERURI` | The login provider's issuer, exactly as in the claim `iss` of its tokens |
| `spring.security.oauth2.client.provider.stagepost.issuer-uri` | `SPRING_SECURITY_OAUTH2_CLIENT_PROVIDER_STAGEPOST_ISSUERURI` | The same issuer |
| `spring.security.oauth2.client.registration.stagepost.client-id` | `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_STAGEPOST_CLIENTID` | The OAuth client for StagePost's pages |
| `spring.security.oauth2.client.registration.stagepost.client-secret` | `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_STAGEPOST_CLIENTSECRET` | Its secret |
| `stagepost.security.roles-claim` | `STAGEPOST_SECURITY_ROLESCLAIM` | Where the roles are in a token |

[Login provider](login-provider.md) explains how to find these values.

On anything other than your own computer, also set the [database](#database) and [Kafka](#kafka).

## Login

| Setting | Default | Meaning |
| --- | --- | --- |
| `stagepost.security.roles-claim` | Must be set | The path of the role list in a token, such as `roles`, `groups` or `realm_access.roles` |
| `stagepost.security.admin-role` | `STAGEPOST_ADMIN` | The role of the people who register applications and publish workflows |
| `stagepost.security.person-id-claim` | `sub` | The claim with a person's ID. The SDK needs the same value |
| `stagepost.security.client-id-claim` | `azp` | The claim in an access token that names the OAuth client. Some providers use `client_id` or `cid` |
| `stagepost.security.id-token-algorithm` | `RS256` | How the provider signs ID tokens. The others are `RS384`, `RS512`, `ES256`, `ES384`, `ES512`, `PS256`, `PS384` and `PS512` |
| `spring.security.oauth2.resourceserver.jwt.audiences` | `stagepost` | Only access tokens with this audience are accepted. It must not be empty |
| `spring.security.oauth2.client.registration.stagepost.scope` | `openid,profile` | What the pages ask the provider for. Add a scope if your provider needs one to include the roles. Keep `openid` |

## Records

| Setting | Default | Meaning |
| --- | --- | --- |
| `stagepost.record.max-size` | `256KB` | Largest record, as JSON |

If you raise it, Kafka must allow messages of that size. See [Kafka](kafka.md#large-records). A request to the API can be 4 times as large as this value.

## Delivery

| Setting | Default | Meaning |
| --- | --- | --- |
| `stagepost.delivery.ack-timeout` | `15m` | How long an application may take to answer before the delivery counts as failed. The time starts when Kafka has the record |
| `stagepost.delivery.ack-check-interval` | `1m` | How often the server looks for missing answers |
| `stagepost.outbox.publish-interval` | `1s` | How often the server looks for events to send |
| `stagepost.outbox.topic-partitions` | `3` | Parts of each new Kafka topic. More parts let an application handle more records at the same time. Topics that exist are not changed |

Times are written like `30s`, `15m` or `2h`.

## Database

| Setting | Default | Meaning |
| --- | --- | --- |
| `spring.datasource.url` | `jdbc:postgresql://localhost:5433/stagepost` | Address of the database |
| `spring.datasource.username` | `stagepost_app` | The user that the server works with |
| `spring.datasource.password` | `secret` | Its password |
| `spring.flyway.user` | `stagepost` | The user that owns the tables, for migrations |
| `spring.flyway.password` | `secret` | Its password |

Why there are two users is under [Database](database.md).

## Kafka

| Setting | Default | Meaning |
| --- | --- | --- |
| `spring.kafka.bootstrap-servers` | `localhost:9092` | Address of Kafka |

For a login to Kafka or encryption, use Spring Boot's own `spring.kafka.*` settings.

The server also sets several Kafka options that belong to safe delivery, such as `acks=all`. Leave them as they are.

## Web

These are Spring Boot's own settings. The first three are the ones you probably need.

| Setting | Default | Meaning |
| --- | --- | --- |
| `server.port` | `8080` | The port |
| `server.servlet.session.cookie.secure` | Not set | Set it to `true` when the pages use HTTPS |
| `server.forward-headers-strategy` | `none` | Set it to `framework` behind a [reverse proxy](security.md#before-real-use) |
| `server.servlet.session.timeout` | `30m` | How long a login on the pages lasts without a click |

---

Previous: [Failed deliveries](../inbox/failed-deliveries.md) | Next: [Database](database.md)
