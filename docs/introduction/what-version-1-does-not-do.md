[Documentation](../README.md) / Introduction

# What version 1 does not do

Read this before you plan with StagePost.

## Test data only

> [!WARNING]
> **Do not put real customer data into version 1.** Records are stored in the database and sent through Kafka without encryption. Nothing is ever deleted: there is no rule yet for how long a finished record is kept.

The login settings and passwords in this repository are public. They are for your own computer only. What else must change is under [Before real use](../operations/security.md#before-real-use).

## Not included

| Missing | What to do instead |
| --- | --- |
| Timers, due dates, escalation | A record waits until a person acts |
| Parallel branches | A record is in one state at a time |
| States that call another service | Do it in your application, before the start or after the delivery |
| Moves made by another system | Only people act |
| Webhooks | Events go through Kafka |
| Moving a running instance to a newer workflow version | It finishes on the version it started with. Or the starter cancels it and it is started again |
| A visual editor | Workflows are written as text |
| Managing people and roles | They stay in your login provider |
| Lists with pages | A list stops at [200 records](../reference/limits.md) |
| Names of people | StagePost shows IDs, because it has no list of names |

## Tested with

| | |
| --- | --- |
| Java | 21 |
| Database, for the server and for your application | PostgreSQL 18 |
| Kafka | 4.4.0 |
| Your application | Spring Boot 4.2. Older versions do not work with the SDK |
| Login provider | Keycloak 26.8.4 is the only product tried so far. The automatic tests use a small provider of their own with three kinds of tokens. Others that follow OpenID Connect should work by [settings alone](../operations/login-provider.md) |

There are no measurements of speed or load, and there is no report of anyone using it for real work.

---

Previous: [Terms](concepts.md) | Next: [Run StagePost](../getting-started/run-stagepost.md)
