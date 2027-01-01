create table issues (id uuid primary key, repository_id uuid not null, repository_name varchar(140) not null, number int not null,
  title varchar(200) not null, body text, author_id uuid not null, author_name varchar(39) not null,
  status varchar(10) not null default 'OPEN', priority varchar(10) not null default 'MEDIUM',
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(), unique (repository_id, number));
create table issue_comments (id uuid primary key, issue_id uuid not null references issues on delete cascade,
  author_id uuid not null, author_name varchar(39) not null, body text not null, created_at timestamptz not null default now());
create index ix_issue_comments on issue_comments(issue_id);
create table issue_labels (issue_id uuid not null references issues on delete cascade, label varchar(40) not null, primary key (issue_id, label));
create table issue_assignments (issue_id uuid not null references issues on delete cascade, user_id uuid not null,
  username varchar(39) not null, primary key (issue_id, user_id));
create index ix_assign_user on issue_assignments(user_id);
