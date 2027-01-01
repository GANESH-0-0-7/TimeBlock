create table outbox_events (id uuid primary key, type varchar(60) not null, payload text not null,
  created_at timestamptz not null default now(), published_at timestamptz);
create index ix_outbox_pending on outbox_events(created_at) where published_at is null;
create table processed_events (event_id uuid primary key, processed_at timestamptz not null default now());
