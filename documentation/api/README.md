# REST API
Base `http://localhost:8080/api/v1`. Send `Authorization: Bearer <accessToken>`. Errors: `{"status", "message"}`.
Import [TimeBlock.postman_collection.json](TimeBlock.postman_collection.json) to try it.

| Area | Endpoints |
|---|---|
| Auth | `POST auth/register, login, refresh, logout, password/forgot, password/reset, verify-email, oauth/exchange` · `GET auth/me` · `GET/POST auth/tokens`, `DELETE auth/tokens/{id}` |
| Users | `GET users?q=` · `GET users/{name}` · `PUT users/me`, `users/me/avatar` · `PUT/DELETE users/{name}/follow` · `GET users/{name}/followers, following, avatar` |
| Repositories | `GET repos?q=&owner=&mine=` · `POST repos` · `GET/PATCH/DELETE repos/{o}/{r}` · `POST .../fork` · `PUT/DELETE .../star, watch` · `GET/PUT/DELETE .../protections` |
| Git data | `GET git/{o}/{r}/tree, blob, commits, commits/{sha}, compare?base=&head=` · `GET/POST/DELETE .../branches, tags` · `PUT .../contents` |
| Pull requests | `GET/POST collab/{o}/{r}/pulls` · `GET/PATCH .../pulls/{n}` · `POST .../reviews, comments, merge` · `GET collab/pulls/mine` |
| Community | `collab/{o}/{r}/discussions[/{id}[/comments]]` · `collab/{o}/{r}/collaborators` · `teams`, `teams/{id}/members, repositories` |
| Issues | `GET/POST issues/{o}/{r}` · `GET/PATCH/DELETE issues/{o}/{r}/{n}` · `POST .../comments` · `GET issues/assigned` |
| Notifications | `GET notifications` · `GET notifications/stream` (SSE) · `POST {id}/read, read-all` · `GET/PUT preferences` |
| Analytics | `GET analytics/users/{name}/contributions?year=` · `GET analytics/repositories/{o}/{r}` · `POST .../reindex` |

Git transport (outside `/api`): `http://localhost:8080/{owner}/{repo}.git` with Basic auth (username + access token).
