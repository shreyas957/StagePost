-- The tables are explained in docs/database-design.md. The role stagepost_app must already exist.

create table client_service (
  id              bigint generated always as identity primary key,
  client_key      text not null unique check (client_key ~ '^[a-z][a-z0-9-]{1,39}$'),
  oauth_client_id text not null unique,
  owner_role      text not null,
  page_url_host   text,
  created_by      text not null,
  created_at      timestamptz not null default now()
);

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

create table instance_revision (
  instance_id uuid not null references workflow_instance,
  revision    int  not null check (revision > 0),
  data        jsonb not null check (jsonb_typeof(data) = 'object'),
  state       text not null,
  changed_by  text not null,
  changed_at  timestamptz not null default now(),
  primary key (instance_id, revision)
);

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

grant select, insert, update on
  client_service, workflow_version, workflow_instance, state_visit, outbox to stagepost_app;
grant select, insert on
  instance_revision, state_action, audit_log to stagepost_app;
