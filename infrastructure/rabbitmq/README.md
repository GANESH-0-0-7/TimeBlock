# RabbitMQ on Windows 11 (no Docker)
1. Install Erlang/OTP (a version listed as compatible at https://www.rabbitmq.com/docs/which-erlang).
2. Install RabbitMQ with the Windows installer from https://www.rabbitmq.com/docs/install-windows.
3. The installer registers a service listening on `localhost:5672` (user `guest`, localhost only).
4. Optional management UI: `rabbitmq-plugins enable rabbitmq_management`, then http://localhost:15672.

TimeBlock declares its own exchanges and queues. Failed messages land in `timeblock.<service>.dlq`.
While the broker is down, Git operations still work; events wait in the database outbox (and
`TimeBlockData\outbox` for pushes) and are delivered when it returns. Notifications and analytics are delayed.
