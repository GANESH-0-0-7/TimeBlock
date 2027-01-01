# Architecture

## Services
```mermaid
flowchart LR
  Browser[React app] --> GW[API Gateway :8080]
  Git[git CLI] -->|Smart HTTP| GW
  GW --> AUTH[auth :8081] & USER[user :8082] & REPO[repository :8083] & GIT[git-hosting :8084]
  GW --> COLLAB[collaboration :8085] & ISSUE[issue :8086] & NOTIFY[notification :8087] & ANALYTICS[analytics :8088]
  GIT --> FS[(Bare repositories)]
  AUTH & USER & REPO & COLLAB & ISSUE & NOTIFY & ANALYTICS --> PG[(PostgreSQL, one schema each)]
  AUTH & REPO & COLLAB & ISSUE & GIT -->|events| MQ{{RabbitMQ}}
  MQ --> USER & NOTIFY & ANALYTICS & COLLAB & ISSUE & GIT
  GW & USER & REPO -.-> REDIS[(Redis)]
  EUREKA[Eureka :8761] -.- GW
```
Synchronous calls use OpenFeign with an `X-Internal-Key` header; `/internal/**` is never routed by the gateway and the
gateway strips that header from client requests. Services bind to `127.0.0.1`.

`backend/common` is a shared library (security filter, errors, events, Feign contracts); services share no tables.

## Git Smart HTTP and authorisation
```mermaid
sequenceDiagram
  participant G as git
  participant F as GitAccessFilter
  participant A as auth-service
  participant R as repository-service
  participant S as GitServlet (JGit)
  G->>F: GET /owner/repo.git/info/refs?service=git-receive-pack
  F-->>G: 401 Basic realm="TimeBlock"
  G->>F: same request with username + access token
  F->>A: verify token (scopes)
  F->>R: permission + storage key + branch rules
  F->>S: allowed
  G->>S: POST git-receive-pack (pack)
  S->>S: pre-receive: branch protection
  S->>S: atomic ref update (lock + expected old id)
  S->>S: post-receive: spool events to disk
```
- `git-upload-pack` serves clone/fetch/pull; `git-receive-pack` serves push. The dumb protocol is disabled.
- Permission is checked on **every** request. Anonymous users get the same answer for private and missing repositories.
- Tokens need `repo:write` to push. Levels: `READ < WRITE < ADMIN`; effective permission is the highest of all grants
  (direct or team); public repositories give everyone READ.

## Storage
`RepositoryStorage` addresses repositories by an opaque UUID key; only canonical UUIDs are accepted and paths never
appear in public APIs. Server-side merges and web commits use compare-and-swap ref updates, so concurrent writers fail
instead of overwriting one another. Git is the only source of truth for commits, branches and tags.

## Repository lifecycle
```mermaid
stateDiagram-v2
  [*] --> Created: row saved, bare repo initialised (removed again if the transaction fails)
  Created --> Active: clone / push / pull
  Active --> Forked: bare clone, remote config removed
  Active --> Deleted: row removed, storage deleted, RepositoryDeleted event cleans other services
```

## Authentication
BCrypt passwords; 15-minute JWT access tokens held in browser memory; rotating refresh tokens in an HttpOnly,
SameSite=Strict cookie (reuse revokes the whole session family); hashed, scoped, expiring personal access tokens for Git.

## Events
`UserRegistered, RepositoryCreated, RepositoryDeleted, CommitReceived, BranchUpdated, PullRequestCreated,
PullRequestReviewed, PullRequestCommented, PullRequestMerged, IssueCreated, IssueAssigned, IssueCommented,
IssueClosed, IssueReopened, RepositoryStarred` on the topic exchange `timeblock.events`.

Database services write to a **transactional outbox**; git-hosting (no database) spools to disk. Both wait for broker
confirms. Consumers retry 4 times with backoff, then dead-letter to `<queue>.dlq`, and de-duplicate by event id.
Queues are declared by consumers, so each consumer must have started once before events are retained for it.
