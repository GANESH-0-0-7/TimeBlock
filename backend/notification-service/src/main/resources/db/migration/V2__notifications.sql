create table notifications (id uuid primary key, user_id uuid not null, type varchar(40) not null, title varchar(400) not null,
  link varchar(300) not null, is_read boolean not null default false, created_at timestamptz not null default now());
create index ix_notifications_user on notifications(user_id, created_at desc);
create table notification_preferences (user_id uuid primary key, pull_requests boolean not null default true,
  issues boolean not null default true, repository_activity boolean not null default true, email boolean not null default false);
