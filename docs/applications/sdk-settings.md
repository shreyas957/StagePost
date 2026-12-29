[Documentation](../README.md) / Applications

# SDK settings

Settings of your application, for example in its `application.properties`. The settings of the StagePost server are under [Server settings](../operations/configuration.md).

| Setting | Default | Meaning |
| --- | --- | --- |
| `stagepost.url` | Must be set | Address of the StagePost server, such as `https://stagepost.example.com` |
| `stagepost.client-key` | Must be set | The key your application is registered under. It is part of the names of the Kafka topics |
| `stagepost.person-id-claim` | `sub` | The claim with a person's ID in your login. Must be equal to `stagepost.security.person-id-claim` in the server |
| `stagepost.token-parameters.<name>` | None | One more field in the token request, such as `stagepost.token-parameters.audience=stagepost` |
| `stagepost.save-retries` | `3` | How often a failed method is tried again, from 0 to 10. The waits are 1, 5 and 15 seconds, and then 15 seconds each |
| `stagepost.connect-timeout` | `2s` | Longest wait for a connection to StagePost |
| `stagepost.read-timeout` | `10s` | Longest wait for an answer from StagePost, for each of the 3 tries of a start |
| `stagepost.listener-enabled` | `true` | `false`: receive nothing. The application then needs neither Kafka nor `workflow_inbox` |
| `stagepost.enabled` | `true` | `false`: the whole SDK is off, and there is no `Workflows` bean |

The two time limits also apply when the SDK gets its token from the login provider.

## Settings of Spring that the SDK uses

| Setting | For |
| --- | --- |
| `spring.kafka.*` | The connection to Kafka, including its login and encryption |
| `spring.datasource.*` | The database that holds `workflow_inbox` |
| `spring.security.oauth2.client.registration.stagepost.*` | [Signing in to StagePost](sign-in.md#the-application) |
| `spring.jackson.*` | How your record becomes JSON and back |

For receiving, the SDK sets a few Kafka options itself, whatever yours are: it reads one event at a time, begins with the oldest one, and marks an event as read only when it is handled. Its consumer group is `stagepost-sdk-<client key>`. For all other listeners in your application, your settings stay.

## In your tests

Most of your tests need neither Kafka nor StagePost:

```properties
stagepost.listener-enabled=false
```

`Workflows` still exists, so replace it with a mock where your code starts something. Your `@OnDelivered` method is an ordinary method. Call it with a `DeliveredRecord` that you create yourself.

---

Previous: [Sign in to StagePost](sign-in.md) | Next: [Troubleshooting an application](troubleshooting.md)
