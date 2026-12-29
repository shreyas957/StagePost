-- Table of the StagePost SDK. Copy this into your application's own migrations.
-- It remembers which deliveries were handled, so that a record is saved once. It never holds record data.
create table workflow_inbox (
  instance_id  uuid primary key,
  last_attempt int  not null,
  outcome      text check (outcome in ('SAVED', 'CONFLICT', 'FAILED')),
  error_code   text,
  updated_at   timestamptz not null default now()
);
