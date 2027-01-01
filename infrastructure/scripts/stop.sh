#!/usr/bin/env bash
run="$(cd "$(dirname "$0")/.." && pwd)/run"
[ -f "$run/pids.txt" ] && xargs -r kill < "$run/pids.txt" 2>/dev/null; rm -f "$run/pids.txt"
