# Database
One database (`timeblock`), one schema per service, migrated by Flyway (`db/migration` in each module). UUID keys,
`timestamptz` timestamps. No foreign keys cross schemas; other services are referenced by UUID and cleaned up by events.
Messaging schemas also hold `outbox_events` and `processed_events`.

```mermaid
erDiagram
  users ||--o{ user_roles : has
  roles ||--o{ user_roles : in
  users ||--o{ refresh_tokens : owns
  users ||--o{ email_verification_tokens : owns
  users ||--o{ personal_access_tokens : owns
  user_profiles ||--o{ user_skills : lists
  user_profiles ||--o{ followers : followed
  repositories ||--o{ repository_permissions : grants
  repositories ||--o{ repository_stars : has
  repositories ||--o{ repository_watchers : has
  repositories ||--o{ repository_forks : source
  repositories ||--o{ branch_protections : protects
  pull_requests ||--o{ pull_request_reviews : has
  pull_requests ||--o{ pull_request_comments : has
  discussions ||--o{ discussion_comments : has
  teams ||--o{ team_members : has
  teams ||--o{ team_repositories : grants
  issues ||--o{ issue_comments : has
  issues ||--o{ issue_labels : has
  issues ||--o{ issue_assignments : has
```
| Schema | Tables |
|---|---|
| auth | users, roles, user_roles, refresh_tokens, email_verification_tokens (one-time tokens by purpose), personal_access_tokens |
| users | user_profiles, user_skills, followers |
| repository | repositories, repository_permissions, repository_stars, repository_forks, repository_watchers, branch_protections |
| collaboration | pull_requests, pull_request_reviews, pull_request_comments, discussions, discussion_comments, repository_collaborators, teams, team_members, team_repositories |
| issues | issues, issue_comments, issue_labels, issue_assignments |
| notifications | notifications, notification_preferences |
| analytics | contribution_events, repository_statistics (both rebuildable; commit rows via *reindex*) |
