-- Database-per-service initialization for PostgreSQL
SELECT 'CREATE DATABASE auth_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'auth_db')\gexec

SELECT 'CREATE DATABASE resource_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'resource_db')\gexec

SELECT 'CREATE DATABASE booking_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'booking_db')\gexec

SELECT 'CREATE DATABASE bookmg_core'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'bookmg_core')\gexec
