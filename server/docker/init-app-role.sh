#!/bin/sh
set -eu

APP_PW="${POSTGRES_APP_PASSWORD:-$POSTGRES_PASSWORD}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -v app_pw="$APP_PW" <<'EOSQL'
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'serviceos_rls_runtime') THEN
    CREATE ROLE serviceos_rls_runtime NOLOGIN;
  END IF;
END
$$;

SELECT format(
  'CREATE ROLE servicepro_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS PASSWORD %L',
  :'app_pw'
)
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'servicepro_app')
\gexec

SELECT format(
  'ALTER ROLE servicepro_app WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS PASSWORD %L',
  :'app_pw'
)
WHERE EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'servicepro_app')
\gexec

GRANT serviceos_rls_runtime TO servicepro_app;

SELECT format('GRANT CONNECT ON DATABASE %I TO servicepro_app', current_database())
\gexec

GRANT USAGE ON SCHEMA public TO servicepro_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO servicepro_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO servicepro_app;
EOSQL
