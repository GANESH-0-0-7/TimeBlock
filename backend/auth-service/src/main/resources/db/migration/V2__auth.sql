create table users (id uuid primary key, username varchar(39) not null, email varchar(254) not null,
  password_hash varchar(100), email_verified boolean not null default false, enabled boolean not null default true,
  created_at timestamptz not null default now(), updated_at timestamptz not null default now());
create unique index ux_users_username on users (lower(username));
create unique index ux_users_email on users (lower(email));
create table roles (id smallint primary key, name varchar(20) not null unique);
insert into roles values (1,'USER'), (2,'ADMIN');
create table user_roles (user_id uuid not null references users on delete cascade, role_id smallint not null references roles, primary key (user_id, role_id));
create table refresh_tokens (id uuid primary key, user_id uuid not null references users on delete cascade, family_id uuid not null,
  token_hash char(64) not null unique, expires_at timestamptz not null, revoked_at timestamptz, created_at timestamptz not null default now());
create index ix_refresh_family on refresh_tokens(family_id);
create index ix_refresh_user on refresh_tokens(user_id);
-- one-time tokens: email verification, password reset and OAuth hand-off
create table email_verification_tokens (id uuid primary key, user_id uuid not null references users on delete cascade,
  purpose varchar(10) not null, token_hash char(64) not null unique, expires_at timestamptz not null, used_at timestamptz,
  created_at timestamptz not null default now());
create table personal_access_tokens (id uuid primary key, user_id uuid not null references users on delete cascade,
  name varchar(80) not null, token_hash char(64) not null unique, prefix varchar(12) not null, scopes varchar(100) not null,
  expires_at timestamptz, revoked_at timestamptz, last_used_at timestamptz, created_at timestamptz not null default now());
create index ix_pat_user on personal_access_tokens(user_id);
