# Redis on Windows 11 (no Docker)
Redis has no official native Windows build. Install **Memurai Developer** (Redis-compatible Windows service) from
https://www.memurai.com, or run Redis inside WSL2 (`sudo apt install redis-server && sudo service redis-server start`).
Default: `localhost:6379`. Check with `memurai-cli ping` or `redis-cli ping`.

Redis is only a cache and rate limiter. If it is down, TimeBlock keeps working: caching is skipped and the gateway
rate limiter lets requests through (so keep it running if you expose the gateway beyond your machine).
