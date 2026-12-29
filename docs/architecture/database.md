[Documentation](../README.md) / Architecture

# Tables

StagePost's own tables in PostgreSQL. The exact definition is the migration [V1__schema.sql](../../stagepost-server/src/main/resources/db/migration/V1__schema.sql). This page explains it. How to set up the database is under [Database](../operations/database.md).

```mermaid
erDiagram
    client_service ||--o{ workflow_version : owns
    client_service ||--o{ workflow_instance : starts
    workflow_version ||--o{ workflow_instance : "is followed by"
    workflow_instance ||--|{ instance_revision : "has data in"
    workflow_instance ||--|{ state_visit : "passes through"
    state_visit ||--o{ state_action : receives
    workflow_instance ||--|{ audit_log : "is logged in"
    workflow_instance ||--o{ outbox : "sends events through"

    client_service {
        bigint id PK
        text client_key UK
        text oauth_client_id UK
        text owner_role
        text page_url_host
    }
    workflow_version {
        bigint id PK
        bigint client_service_id FK
        text workflow_key
        int version
        text status
        text yaml
    }
    workflow_instance {
        uuid id PK
        bigint client_service_id FK
        bigint workflow_version_id FK
        text record_type
        text record_key
        text status
        int revision
        int attempt
        text starter_id
    }
    instance_revision {
        uuid instance_id PK, FK
        int revision PK
        jsonb data
        text changed_by
    }
    state_visit {
        uuid instance_id PK, FK
        int visit PK
        text state
        boolean active
    }
    state_action {
        bigint id PK
        uuid instance_id FK
        int visit FK
        text actor_id
        text action
        int revision
    }
    audit_log {
        uuid instance_id PK, FK
        bigint seq PK
        text event
        text details
        bytea hash
    }
    outbox {
        bigint id PK
        uuid event_id UK
        uuid instance_id FK
        text topic
        jsonb payload
        timestamptz sent_at
    }
```

No table or column belongs to one workflow. Names of states, actions and roles appear only as values.

## Conventions

- Names are `snake_case` and singular. Times are `timestamptz`.
- Fixed lists of values are `text` with a `check`, not PostgreSQL enum types. A new value is then a small migration.
- IDs that leave the service are UUIDs made in Java. Internal IDs are `bigint` identity columns.
- Record data is `jsonb`. Numbers in it are read and written as `BigDecimal`.

## client_service

One row per registered application.

| Column | Notes |
| --- | --- |
| `client_key` | Part of the Kafka topic names, so only lowercase letters, digits and `-` |
| `oauth_client_id` | A token from this OAuth client belongs to the application |
| `owner_role` | The role that may upload workflow files for it |
| `page_url_host` | Empty: the application may not send a page link |
| `created_by`, `created_at` | Who registered it. There is no audit entry, because the audit log belongs to instances |

## workflow_version

Drafts and published workflows. The YAML is stored as it was uploaded.

| Column | Notes |
| --- | --- |
| `workflow_key`, `version` | Unique together for each application |
| `status` | `DRAFT`, `PUBLISHED` or `RETIRED` |
| `warnings`, `warnings_reason` | What the checks found, and why the admin accepted it |
| `drafted_by`, `published_by` | The database refuses the same person in both |

- The index `one_published_version` allows one published version per workflow. Publishing first retires the old one, in the same transaction.
- A file that fails its checks is not stored.

## workflow_instance

One record that moves through one workflow. Every change locks this row first.

| Column | Notes |
| --- | --- |
| `workflow_version_id` | Never changes, so a running instance keeps its version |
| `status` | See [Statuses](../reference/statuses.md). The state is not here, but in `state_visit` |
| `revision` | The current data is the row in `instance_revision` with this number |
| `attempt` | 0 before the first delivery, then 1, 2 and so on |
| `delivery_sent_at` | Set when Kafka has the event, not when the record is finished. While Kafka is down it stays empty, and so the time for the answer does not start |
| `previous_data`, `base_version` | Only if the record changes something that exists |
| `idempotency_key`, `request_hash` | Recognise a repeated start, and the same key with another request |
| `error_code` | Why the last delivery failed |

Two unique indexes carry the most important promises:

```sql
create unique index one_open_instance_per_record
  on workflow_instance (client_service_id, record_type, record_key)
  where one_at_a_time and status in ('RUNNING', 'DELIVERING', 'DELIVERY_FAILED');

create unique index one_instance_per_idempotency_key
  on workflow_instance (client_service_id, idempotency_key);
```

## instance_revision

Every version of the record's data. Rows are only added.

- Revision 1 is the data from the start.
- `state` is where the change was made, `changed_by` the person.
- `jsonb` keeps numbers exactly but not the order of keys. It refuses the character `\u0000`, so the server checks for it first.

## state_visit

Every stay in a state.

- `visit` counts over the whole instance, not per state.
- A `CHOICE` gets a row too, entered and left at once. So the history shows how a decision was made.
- The index `one_active_state` allows one active row per instance. The old row must be closed before the new one is inserted.
- The last visit stays active after the end or after a cancel. It shows where the record stopped. "Waiting for someone" is therefore always `active` **and** the status `RUNNING`.

## state_action

Every action of a person. Rows are only added.

- The index `one_action_per_person` allows one action per person and visit.
- `revision` is the data that includes the changes of this action.
- `notBy` with the name of a state looks here, over all visits to that state.

## audit_log

Every change of an instance, in order. The server can add and read rows, and nothing else. See [Audit log](login-and-access.md#audit-log).

## outbox

Events for Kafka. A row without `sent_at` waits to be sent. `delivery_attempt` is filled only for a `DELIVER`. How rows are read is under [Sending: the outbox](delivery.md#sending-the-outbox).

## Rights

```sql
grant select, insert, update on
  client_service, workflow_version, workflow_instance, state_visit, outbox to stagepost_app;
grant select, insert on
  instance_revision, state_action, audit_log to stagepost_app;
```

Nobody gets `delete`. If old records must be deleted one day, that needs a user of its own.

## Changing the tables

Add a new migration, such as `V2__something.sql`. Never edit `V1__schema.sql`, not even a comment. Flyway compares each file with what it ran before, and would refuse to start on existing databases. That is why the first line of that file still names an older page of this documentation.

## The table in the team's database

`workflow_inbox` belongs to the SDK and is not part of this database. See [Install the SDK](../applications/install-the-sdk.md#the-table).

---

Previous: [Delivery](delivery.md) | Next: [Login and access](login-and-access.md)
