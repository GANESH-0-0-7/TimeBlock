-- Run once as the postgres superuser:  psql -U postgres -v pw="'your-password'" -f init.sql
-- Each service creates its own schema through Flyway.
create role timeblock login password :pw;
create database timeblock owner timeblock;
