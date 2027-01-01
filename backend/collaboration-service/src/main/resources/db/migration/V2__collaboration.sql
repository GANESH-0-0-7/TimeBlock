create table pull_requests (id uuid primary key, repository_id uuid not null, repository_name varchar(140) not null, number int not null,
  title varchar(200) not null, description text, author_id uuid not null, author_name varchar(39) not null,
  base_branch varchar(100) not null, head_branch varchar(100) not null, status varchar(10) not null default 'OPEN',
  merge_sha varchar(40), merged_by varchar(39), created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  unique (repository_id, number));
create unique index ux_pr_open on pull_requests(repository_id, base_branch, head_branch) where status = 'OPEN';
create table pull_request_reviews (id uuid primary key, pull_request_id uuid not null references pull_requests on delete cascade,
  reviewer_id uuid not null, reviewer_name varchar(39) not null, state varchar(20) not null, body text,
  commit_sha varchar(40) not null, authoritative boolean not null, created_at timestamptz not null default clock_timestamp());
create index ix_review_pr on pull_request_reviews(pull_request_id);
create table pull_request_comments (id uuid primary key, pull_request_id uuid not null references pull_requests on delete cascade,
  author_id uuid not null, author_name varchar(39) not null, path varchar(400), line int, body text not null,
  created_at timestamptz not null default now());
create index ix_comment_pr on pull_request_comments(pull_request_id);
create table discussions (id uuid primary key, repository_id uuid not null, title varchar(200) not null, body text not null,
  author_id uuid not null, author_name varchar(39) not null, created_at timestamptz not null default now());
create index ix_discussion_repo on discussions(repository_id);
create table discussion_comments (id uuid primary key, discussion_id uuid not null references discussions on delete cascade,
  author_id uuid not null, author_name varchar(39) not null, body text not null, created_at timestamptz not null default now());
create table repository_collaborators (repository_id uuid not null, user_id uuid not null, username varchar(39) not null,
  role varchar(10) not null, created_at timestamptz not null default now(), primary key (repository_id, user_id));
create table teams (id uuid primary key, name varchar(80) not null, owner_id uuid not null, created_at timestamptz not null default now(),
  unique (owner_id, name));
create table team_members (team_id uuid not null references teams on delete cascade, user_id uuid not null, username varchar(39) not null,
  primary key (team_id, user_id));
create table team_repositories (team_id uuid not null references teams on delete cascade, repository_id uuid not null,
  repository_name varchar(140) not null, role varchar(10) not null, primary key (team_id, repository_id));
