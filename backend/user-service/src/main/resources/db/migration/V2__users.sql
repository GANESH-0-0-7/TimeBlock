create table user_profiles (user_id uuid primary key, username varchar(39) not null, display_name varchar(80),
  bio varchar(500), location varchar(100), website varchar(200), avatar bytea, avatar_type varchar(30),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now());
create unique index ux_profiles_username on user_profiles (lower(username));
create table user_skills (user_id uuid not null references user_profiles on delete cascade, skill varchar(40) not null, primary key (user_id, skill));
create table followers (follower_id uuid not null references user_profiles on delete cascade,
  followee_id uuid not null references user_profiles on delete cascade, created_at timestamptz not null default now(),
  primary key (follower_id, followee_id), check (follower_id <> followee_id));
create index ix_followers_followee on followers(followee_id);
