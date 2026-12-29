[Documentation](../README.md) / Operations

# Troubleshooting the server

For problems in a team's application, see [Troubleshooting an application](../applications/troubleshooting.md).

## It does not start

| Message | What to do |
| --- | --- |
| `stagepost.security.rolesClaim` ... `must not be blank` | The login is not configured. On your computer, start the server in the project's folder. If `SPRING_PROFILES_ACTIVE` is set, check that the file of [that environment](configuration.md#environments) exists. Elsewhere, set the [five values](configuration.md#what-you-must-set) |
| `Set spring.security.oauth2.resourceserver.jwt.issuer-uri ...` | The same |
| `password authentication failed for user "stagepost_app"` | Wrong password, or the user does not exist. See [Database](database.md#set-it-up). In the development setup, the volume can be older than the user: `docker compose down -v` deletes it, with all data |
| `role "stagepost_app" does not exist` | Create it before the first start |
| `Port 8080 was already in use` | Stop the other program, or set `server.port`. With another port, the redirect address in the login provider must change too |

## Signing in

| What you see | Reason |
| --- | --- |
| "Signing in did not work" | The log says `Login failed:` with a short code. `person_id_missing` means that the token has no claim with the name in `stagepost.security.person-id-claim` |
| The provider refuses the redirect address | It must be exactly `https://<stagepost>/login/oauth2/code/stagepost`. Behind a proxy, see [Before real use](security.md#before-real-use) |
| You are signed in, but the inbox stays empty and **Workflows** is missing | Your roles did not arrive. The pages read them from the ID token or the user info, not from the access token. Check `stagepost.security.roles-claim` |
| The roles work on the API but not on the pages, or the other way round | The provider puts them in only one of the two tokens |

## The API answers 401

The header `WWW-Authenticate` of the answer says why. The usual reasons:

- the token has expired
- the audience is missing or different
- the issuer is not exactly the one in the settings, for example `localhost` instead of the real name
- the token does not name its client in `stagepost.security.client-id-claim`

## Records do not arrive

Look at the status:

| Status | Meaning |
| --- | --- |
| `DELIVERING` for some seconds | Normal |
| `DELIVERING` for longer than 15 minutes | The event is not in Kafka yet. The log says `Could not send events to ...; trying again`. Is Kafka running and reachable? |
| `DELIVERY_FAILED` with `NO_ACK` | The application did not answer. Is it running, with the right client key? |
| `DELIVERY_FAILED` with another code | The application could not save the record. See [Failed deliveries](../inbox/failed-deliveries.md) |

## What the log tells you

| Message | Meaning |
| --- | --- |
| `Could not send events to [...]; trying again` | Kafka did not take events for these topics |
| `Could not create the topics of ...; trying again in a minute` | Kafka cannot be reached, or StagePost may not create topics |
| `Event ... is larger than Kafka allows and cannot be sent` | See [Large records](kafka.md#large-records) |
| `Skipped an unreadable acknowledgement at ...` | Something that is not an answer was written to an application's `workflow.acks` topic |
| `Request failed` or `Page failed` | A fault in StagePost, with the place in the code. Messages of exceptions are left out, because they can contain data |

## Watching the server

Version 1 has no address for health checks or measurements. `/signed-out` is a page that needs no login. You can use it to see whether the server answers, but it says nothing about the database or Kafka.

These two queries show what may need attention:

```sql
-- deliveries that failed
select id, error_code, attempt, updated_at from workflow_instance where status = 'DELIVERY_FAILED';

-- events that wait for Kafka
select topic, count(*), min(created_at) from outbox where sent_at is null group by topic;
```

---

Previous: [Security](security.md) | Next: [REST API](../reference/rest-api.md)
