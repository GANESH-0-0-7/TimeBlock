create table repositories (id uuid primary key, owner_id uuid not null, owner_name varchar(39) not null, name varchar(100) not null,
  description varchar(350), is_private boolean not null default false, default_branch varchar(100) not null default 'main',
  storage_key uuid not null unique, forked_from_id uuid references repositories on delete set null,
  created_at timestamptz not null default now(), updated_at timestamptz not null default now());
create unique index ux_repo_name on repositories (lower(owner_name), lower(name));
create index ix_repo_owner on repositories(owner_id);
create table repository_permissions (repository_id uuid not null references repositories on delete cascade, user_id uuid not null,
  role varchar(10) not null, source varchar(64) not null, primary key (repository_id, user_id, source));
create index ix_perm_user on repository_permissions(user_id);
create table repository_stars (repository_id uuid not null references repositories on delete cascade, user_id uuid not null,
  created_at timestamptz not null default now(), primary key (repository_id, user_id));
create table repository_watchers (repository_id uuid not null references repositories on delete cascade, user_id uuid not null,
  primary key (repository_id, user_id));
create table repository_forks (fork_id uuid primary key references repositories on delete cascade,
  source_id uuid not null references repositories on delete cascade, user_id uuid not null, created_at timestamptz not null default now());
create table branch_protections (repository_id uuid not null references repositories on delete cascade, pattern varchar(100) not null,
  require_pull_request boolean not null, required_approvals int not null check (required_approvals between 0 and 10),
  allow_force_push boolean not null, primary key (repository_id, pattern));
