create table contribution_events (id uuid primary key default gen_random_uuid(), user_id uuid, user_name varchar(39),
  repository_id uuid not null, repository_name varchar(140) not null, type varchar(30) not null,
  dedupe_key varchar(120) not null unique, summary varchar(220), occurred_at timestamptz not null);
create index ix_contrib_user on contribution_events(lower(user_name), occurred_at);
create index ix_contrib_repo on contribution_events(repository_id, type, occurred_at);
create table repository_statistics (repository_id uuid primary key, commits bigint not null, pull_requests bigint not null,
  issues bigint not null, contributors bigint not null, last_activity timestamptz);
