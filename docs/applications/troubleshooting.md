[Documentation](../README.md) / Applications

# Troubleshooting an application

## When starting a workflow

| What you see | Reason |
| --- | --- |
| `NOT_SIGNED_IN` | StagePost does not accept the token. Check the audience and the issuer, and that the server names the client in the [expected claim](../operations/configuration.md#login) |
| `NOT_PERMITTED` | The OAuth client of your application is not [registered](../operations/register-an-application.md) |
| `WORKFLOW_NOT_FOUND` | No version is published under this name for your application. A draft does not count |
| `no person is signed in` | Nobody is signed in to your application. See [The starter](start-a-workflow.md#the-starter) |
| `The StagePost SDK cannot sign in` | The OAuth2 client library or its settings are missing. See [Sign in to StagePost](sign-in.md#the-application) |
| `Could not sign in to StagePost` | The login provider refused your application or cannot be reached. Check the client ID, the secret and the token address |
| 403 on your own page or API | Your application needs a CSRF token for a `POST`. See [From a web form](start-a-workflow.md#from-a-web-form) |

## When receiving

| What you see | Reason |
| --- | --- |
| The application does not start | Read the message. It names the missing [setting or table](install-the-sdk.md#what-is-checked-at-the-start) |
| Nothing arrives | Is `stagepost.client-key` exactly the registered key? Is it the same Kafka? New topics are found within 30 seconds |
| Warnings about `UNKNOWN_TOPIC_OR_PARTITION` | The topics do not exist yet. StagePost creates them when the application is registered |
| Status `DELIVERY_FAILED`, code `NO_HANDLER` | There is no `@OnDelivered` method for this workflow, or its class is not a Spring bean |
| Code `BAD_DATA` | The record does not fit your class. The log names the type and the place |
| Another code, such as `DATA_INTEGRITY_VIOLATION` | Your method threw this exception, here `DataIntegrityViolationException` |
| Code `NO_ACK` | Your application did not answer in time. If it was only stopped, start it. It catches up by itself |
| The same event comes again and again | An `@OnState` or `@OnEnded` method takes [more than 5 minutes](follow-the-progress.md#rules-for-these-methods) |
| `Skipped an event that this SDK cannot read` | The event does not come from StagePost, or the versions of SDK and server do not fit together |

## The starter can approve their own record

Then the person has two different IDs. Stop using the workflow and follow [Check one person's ID](../operations/login-provider.md#3-check-one-persons-id).

## You get signed out of StagePost during development

Browsers share cookies between ports of `localhost`. If your application runs on `localhost` too, give its session cookie another name:

```properties
server.servlet.session.cookie.name=LENDING_SESSION
```

---

Previous: [SDK settings](sdk-settings.md) | Next: [Use the pages](../inbox/use-the-pages.md)
