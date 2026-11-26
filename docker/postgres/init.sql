-- One Postgres instance, one database + owner role per service (database-per-service).
-- Dev credentials only; override with <SVC>_DB_PASSWORD env vars in real environments.
CREATE ROLE merchant_svc   LOGIN PASSWORD 'merchant_svc';
CREATE ROLE payment_svc    LOGIN PASSWORD 'payment_svc';
CREATE ROLE vault_svc      LOGIN PASSWORD 'vault_svc';
CREATE ROLE webhook_svc    LOGIN PASSWORD 'webhook_svc';
CREATE ROLE settlement_svc LOGIN PASSWORD 'settlement_svc';

CREATE DATABASE merchant_db   OWNER merchant_svc;
CREATE DATABASE payment_db    OWNER payment_svc;
CREATE DATABASE vault_db      OWNER vault_svc;
CREATE DATABASE webhook_db    OWNER webhook_svc;
CREATE DATABASE settlement_db OWNER settlement_svc;

-- A service's role can only connect to its own database.
REVOKE CONNECT ON DATABASE merchant_db, payment_db, vault_db, webhook_db, settlement_db FROM PUBLIC;
GRANT CONNECT ON DATABASE merchant_db   TO merchant_svc;
GRANT CONNECT ON DATABASE payment_db    TO payment_svc;
GRANT CONNECT ON DATABASE vault_db      TO vault_svc;
GRANT CONNECT ON DATABASE webhook_db    TO webhook_svc;
GRANT CONNECT ON DATABASE settlement_db TO settlement_svc;
