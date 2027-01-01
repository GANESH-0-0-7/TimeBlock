#!/usr/bin/env bash
# Linux/macOS/WSL equivalent of start.ps1. Requires infrastructure/.env and built jars.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
run="$root/infrastructure/run"; mkdir -p "$run/logs"
set -a; . "$root/infrastructure/.env"; set +a
cd "$root"
for port in 8761 8080 8081 8082 8083 8084 8085 8086 8087 8088; do
  if (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null; then echo "Port $port is already in use. Run stop.sh first." >&2; exit 1; fi
done
: > "$run/pids.txt"
for name in service-registry auth-service user-service repository-service git-hosting-service collaboration-service \
            issue-service notification-service analytics-service api-gateway; do
  nohup java ${TIMEBLOCK_JAVA_OPTS:--Xmx256m -XX:+UseSerialGC} -jar "$root/backend/$name/target/$name-1.0.0.jar" \
    > "$run/logs/$name.log" 2>&1 &
  echo $! >> "$run/pids.txt"
done
# Wait until the gateway can actually route to every public service, not merely until ports are open.
for path in users repos git/x/y/tree collab/x/y/pulls issues/x/y notifications analytics/users/x/contributions auth/me; do
  for _ in $(seq 120); do
    code=$(curl -s -o /dev/null -w '%{http_code}' -m 5 "http://localhost:8080/api/v1/$path" || true)
    case "$code" in 000|502|503|504) sleep 2 ;; *) continue 2 ;; esac
  done
  echo "Gateway cannot route /api/v1/$path; see $run/logs" >&2; exit 1
done
echo "TimeBlock is ready on http://localhost:8080"
