# Database design

PostgreSQL tables for `stagepost-server`, plus the one table the SDK keeps in the calling service's database. Based on the "Data model" section of the base design doc. Everything marked **added** is not in the base doc; the reason is next to it.

The SQL here was run on PostgreSQL 18.7 on 2026-12-29, including the refusals listed under "What was tested". `compose.yaml` pins PostgreSQL 18.

## Tables at a glance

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

No table or column belongs to one workflow. State, action and role names appear only as values.

## Conventions

- Names are `snake_case`, singular. Times are `timestamptz`, written in UTC.
- Fixed value lists are `text` with a `CHECK`, not PostgreSQL enum types. A new value is then a small migration.
- IDs that leave the service (`workflow_instance.id`, `outbox.event_id`) are UUIDs created in Java. Internal IDs are `bigint` identity columns.
- Numbers inside record data are read and written as `BigDecimal`, so an amount never passes through a `double`.
- Two database users: the owner runs Flyway, and `stagepost_app` runs the application with fewer rights.

## Schema

These blocks together are migration `V1__schema.sql`.

### client_service

One row per registered team application.

```sql
create table client_service (
  id              bigint generated always as identity primary key,
  client_key      text not null unique check (client_key ~ '^[a-z][a-z0-9-]{1,39}$'),
  oauth_client_id text not null unique,
  owner_role      text not null,
  page_url_host   text,
  created_by      text not null,
  created_at      timestamptz not null default now()
);
```

- `client_key` is part of the Kafka topic names, so only lowercase letters, digits and `-` are allowed.
- `owner_role` is the role that may upload drafts for this client.
- `page_url_host` empty means this client may not send a `pageUrl`.
- **Added:** `created_by`, `created_at`, because registration has no instance and so no audit row.

### workflow_version

Drafts and published workflows. The YAML is stored as uploaded and never changed.

```sql
create table workflow_version (
  id                bigint generated always as identity primary key,
  client_service_id bigint not null references client_service,
  workflow_key      text not null,
  version           int  not null check (version > 0),
  status            text not null check (status in ('DRAFT', 'PUBLISHED', 'RETIRED')),
  yaml              text not null,
  warnings          jsonb not null default '[]',
  warnings_reason   text,
  drafted_by        text not null,
  drafted_at        timestamptz not null default now(),
  published_by      text,
  published_at      timestamptz,
  unique (client_service_id, workflow_key, version),
  check (published_by <> drafted_by),
  check ((status = 'DRAFT') = (published_at is null)),
  check ((published_at is null) = (published_by is null)),
  check (status = 'DRAFT' or warnings = '[]' or warnings_reason is not null)
);

create unique index one_published_version
  on workflow_version (client_service_id, workflow_key)
  where status = 'PUBLISHED';
```

- Publishing changes the old `PUBLISHED` row to `RETIRED` first, then the draft to `PUBLISHED`, in one transaction. `RETIRED` rows stay, because running instances still use them.
- A draft that fails a check is refused and not stored.
- `version` is given when the draft is uploaded ([question 5](open-questions.md)).
- **Added:** `warnings` and `warnings_reason`, because the admin must accept warnings with a reason and the base doc has no place to keep it. Also `drafted_at` and `published_at`.

### workflow_instance

One record moving through one workflow. This is the row that every change locks.

```sql
create table workflow_instance (
  id                  uuid primary key,
  client_service_id   bigint not null references client_service,
  workflow_version_id bigint not null references workflow_version,
  record_type         text not null,
  record_key          text not null check (length(record_key) between 1 and 200),
  one_at_a_time       boolean not null,
  status              text not null check (status in ('RUNNING', 'DELIVERING', 'DELIVERED',
                        'DELIVERY_FAILED', 'CONFLICT', 'CLOSED', 'CANCELLED')),
  revision            int  not null default 1 check (revision > 0),
  attempt             int  not null default 0 check (attempt >= 0),
  starter_id          text not null,
  starter_type        text not null default 'PERSON' check (starter_type in ('PERSON', 'AGENT')),
  on_behalf_of        text,
  base_version        text,
  previous_data       jsonb,
  idempotency_key     text not null check (length(idempotency_key) between 1 and 100),
  request_hash        bytea not null,
  page_url            text,
  delivery_sent_at    timestamptz,
  error_code          text,
  created_at          timestamptz not null default now(),
  updated_at          timestamptz not null default now()
);

create unique index one_open_instance_per_record
  on workflow_instance (client_service_id, record_type, record_key)
  where one_at_a_time and status in ('RUNNING', 'DELIVERING', 'DELIVERY_FAILED');

create unique index one_instance_per_idempotency_key
  on workflow_instance (client_service_id, idempotency_key);

create index instance_by_version_open
  on workflow_instance (workflow_version_id, status)
  where status in ('RUNNING', 'DELIVERY_FAILED');

create index instance_by_starter
  on workflow_instance (starter_id, created_at desc);

create index instance_waiting_for_ack
  on workflow_instance (delivery_sent_at)
  where status = 'DELIVERING';
```

| Column | Notes |
| --- | --- |
| `revision` | The current data is the `instance_revision` row with this number |
| `attempt` | 0 until the first delivery, then 1, 2 and so on |
| `delivery_sent_at` | Set by the outbox publisher once Kafka has the message, not when the record reaches its end. While Kafka is down it stays empty, so the 15 minutes do not start. Emptied again on retry |
| `base_version` | Text, because one team may use a number and another a timestamp |
| `request_hash` | **Added.** SHA-256 of the start request. Without it, `IDEMPOTENCY_KEY_REUSED` (same key, different content) cannot be detected |
| `created_at`, `updated_at` | **Added** for "waiting since" and the lists |

### instance_revision

Every version of the record's data. Rows are only inserted.

```sql
create table instance_revision (
  instance_id uuid not null references workflow_instance,
  revision    int  not null check (revision > 0),
  data        jsonb not null check (jsonb_typeof(data) = 'object'),
  state       text not null,
  changed_by  text not null,
  changed_at  timestamptz not null default now(),
  primary key (instance_id, revision)
);
```

- Revision 1 is the data sent at start; its `state` is the workflow's first state.
- An action without field changes adds no revision.
- `jsonb` keeps numbers exactly but does not keep key order, and it refuses the character `\u0000`. The service must answer `INVALID_DATA` for that, not a 500.

### state_visit

Every time a record enters a state.

```sql
create table state_visit (
  instance_id uuid not null references workflow_instance,
  visit       int  not null check (visit > 0),
  state       text not null,
  active      boolean not null,
  entered_at  timestamptz not null default now(),
  left_at     timestamptz,
  primary key (instance_id, visit),
  check (active = (left_at is null))
);

create unique index one_active_state
  on state_visit (instance_id) where active;
```

- `visit` counts up per instance across all states, as in the base doc's example (`credit-review` is visit 2).
- A `CHOICE` also gets a row, entered and left at once, so the history shows how the decision was made.
- The visit to an `END` state stays active. After a cancel, the last visit stays active too, which shows where the record stopped. "Waiting for someone" is therefore always `active` **and** `status = 'RUNNING'`.
- In a move, close the old row before inserting the new one, or `one_active_state` refuses it.

### state_action

Every action a person takes. Rows are only inserted.

```sql
create table state_action (
  id           bigint generated always as identity primary key,
  instance_id  uuid not null,
  visit        int  not null,
  actor_id     text not null,
  actor_type   text not null default 'PERSON' check (actor_type in ('PERSON', 'AGENT')),
  on_behalf_of text,
  action       text not null,
  comment      text check (length(comment) <= 2000),
  revision     int  not null,
  acted_at     timestamptz not null default now(),
  foreign key (instance_id, visit) references state_visit,
  foreign key (instance_id, revision) references instance_revision
);

create unique index one_action_per_person
  on state_action (instance_id, visit, actor_id);
```

- `revision` is the data after this action's own changes, so it shows exactly what the person agreed to.
- The people already counted for an action are `count(*) where instance_id = ? and visit = ? and action = ?`. An older visit never counts.
- `notBy: [credit-review]` looks at this table joined to `state_visit`, across all visits to `credit-review`.
- **Added:** `acted_at` and the 2,000 character limit on comments.

### audit_log

Every change, in order. The application can insert and read, and nothing else.

```sql
create table audit_log (
  instance_id uuid not null references workflow_instance,
  seq         bigint not null check (seq > 0),
  at          timestamptz not null,
  actor       text not null,
  actor_type  text not null check (actor_type in ('PERSON', 'AGENT', 'CLIENT', 'SYSTEM')),
  event       text not null,
  details     text not null,
  prev_hash   bytea,
  hash        bytea not null,
  primary key (instance_id, seq),
  check ((seq = 1) = (prev_hash is null))
);
```

- One chain per instance. The instance row is locked during every change, so `seq` has no gaps and no races. One chain for the whole service would make all teams wait for each other.
- `hash = sha256(prev_hash || utf8(JSON array of instance_id, seq, at, actor, actor_type, event, details))`.
- `details` is JSON stored as `text`, because `jsonb` can reorder keys and the hash would no longer match.
- Cut `at` to microseconds in Java before hashing. Java can hold nanoseconds and PostgreSQL cannot.
- `details` holds state, action, visit, revision, attempt, error code and the **names** of changed fields. Never values, and never the comment, which can contain customer data.
- **Added:** `actor_type`, because clients (start) and the service itself (no acknowledgement) also cause events.
- Limit of this design: a chain per instance does not reveal that the last rows, or a whole instance, were deleted.

Events: `STARTED`, `ACTED`, `MOVED`, `CANCELLED`, `DELIVERY_REQUESTED`, `DELIVERED`, `CONFLICT`, `DELIVERY_FAILED`, `RETRIED`, `CLOSED_BY_PERSON`.

### outbox

Events waiting to be sent.

```sql
create table outbox (
  id               bigint generated always as identity primary key,
  event_id         uuid not null unique,
  instance_id      uuid not null references workflow_instance,
  topic            text not null,
  delivery_attempt int,
  payload          jsonb not null,
  created_at       timestamptz not null default now(),
  sent_at          timestamptz
);

create index outbox_unsent on outbox (id) where sent_at is null;
create index outbox_unsent_per_instance on outbox (instance_id, id) where sent_at is null;
```

- **Added:** `instance_id`, because it is the Kafka message key, and `delivery_attempt` (only on `DELIVER`), so the publisher knows when to set `delivery_sent_at`.
- Each retry adds a new row with a new `event_id` and the next attempt.
- Events of one instance get rising IDs, because each is written while the instance is locked.

### Rights

```sql
grant select, insert, update on
  client_service, workflow_version, workflow_instance, state_visit, outbox to stagepost_app;
grant select, insert on
  instance_revision, state_action, audit_log to stagepost_app;
```

- The role `stagepost_app` must exist before the migration runs. Its password does not belong in a migration, so a small init script creates it for Docker Compose and for the tests (task 1.3).
- Nothing is granted `delete`. Deleting old records later (open question 12) will need its own user.
- Spring Boot can run Flyway as another user on the same database with `spring.flyway.user` and `spring.flyway.password`.

## The SDK's table

This one lives in the calling service's database, not here. The SDK ships this SQL, the team adds it to its own migrations, and the SDK refuses to start without the table.

```sql
create table workflow_inbox (
  instance_id  uuid primary key,
  last_attempt int  not null,
  outcome      text check (outcome in ('SAVED', 'CONFLICT', 'FAILED')),
  error_code   text,
  updated_at   timestamptz not null default now()
);
```

`outcome` is empty only inside the open transaction that is handling the first delivery. **Added:** `error_code`, so that a repeated acknowledgement is the same as the first one.

## Important statements

### Start, safely repeated

```sql
insert into workflow_instance (id, client_service_id, workflow_version_id, record_type, record_key,
    one_at_a_time, status, starter_id, idempotency_key, request_hash)
values (:id, :client, :version, :type, :key, :oneAtATime, 'RUNNING', :starter, :idemKey, :hash)
on conflict do nothing
returning id;
```

If no row comes back, one of the two unique indexes refused it. Look up the idempotency key first:

1. Found with the same `request_hash`: return that instance.
2. Found with another hash: `IDEMPOTENCY_KEY_REUSED`.
3. Not found: `OPEN_INSTANCE_EXISTS`, with the ID of the open instance.

With two starts at the same time, the second waits for the first to commit and then takes this path.

### Lock before every change

```sql
select * from workflow_instance where id = :id for update;
```

Actions, cancel, retry, close, acknowledgements and the no-acknowledgement check all start with this lock.

### Inbox

The service knows the caller's roles and has every workflow version parsed in memory. It turns them into a list of "version + state + who is stopped" and gives that to one query:

```sql
select i.id, i.record_type, i.record_key, v.state, v.visit, v.entered_at
from jsonb_to_recordset(cast(:places as jsonb))
       as p(version_id bigint, state text, starter_only boolean, not_starter boolean, not_states jsonb)
join workflow_instance i on i.workflow_version_id = p.version_id and i.status = 'RUNNING'
join state_visit v on v.instance_id = i.id and v.active and v.state = p.state
where (not p.starter_only or i.starter_id = :me)
  and (not p.not_starter or i.starter_id <> :me)
  and not exists (
    select 1 from state_action a
    join state_visit av on av.instance_id = a.instance_id and av.visit = a.visit
    where a.instance_id = i.id and a.actor_id = :me
      and (a.visit = v.visit or p.not_states ? av.state))
order by v.entered_at
limit :limit;
```

This leaves out records the person may not act on and ones they already acted on in this visit. In JDBC, write the `?` operator as `??`, or use `jsonb_exists(p.not_states, av.state)`.

### Next events to send

```sql
select o.* from outbox o
where o.sent_at is null
  and o.topic <> all (:skippedTopics)
  and not exists (select 1 from outbox e
                  where e.instance_id = o.instance_id and e.sent_at is null and e.id < o.id)
order by o.id
limit 100;
```

Only the oldest unsent event of each instance is taken, so a failed send can never be overtaken by the next event of the same instance. The [outbox flow](flows.md#5-outbox-publisher) shows how it is used.

## What was tested

Run on PostgreSQL 18.7 with the SQL above:

- Refused as expected: a second active state, a second action by the same person in one visit, two published versions, publishing your own draft, and `\u0000` in record data.
- `stagepost_app` could not update or delete in `audit_log`, change `instance_revision`, or delete from `outbox`.
- A repeated idempotency key and a second open instance for the same record inserted nothing. Two starts at the same moment created one instance.
- The inbox query returned the right records for a role, for `STARTER`, and with `notBy`.
- The outbox query returned only the oldest unsent event of an instance.
