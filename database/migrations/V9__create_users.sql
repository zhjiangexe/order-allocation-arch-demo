CREATE TABLE users (
    id UUID NOT NULL,
    username VARCHAR(64) NOT NULL,
    display_name VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(32) NOT NULL,
    enabled BOOLEAN NOT NULL,
    CONSTRAINT ck_users_role CHECK (role IN ('WAREHOUSE_STAFF', 'OWNER_STAFF', 'SYSTEM_SUPPORT')),
    CONSTRAINT users_pkey PRIMARY KEY (id),
    CONSTRAINT uq_users_username UNIQUE (username)
);
