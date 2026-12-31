-- 使用者，以及貨主人員能看的貨主。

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

CREATE TABLE owner_access (
    user_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    CONSTRAINT owner_access_pkey PRIMARY KEY (user_id, owner_id),
    CONSTRAINT fk_owner_access_owner FOREIGN KEY (owner_id) REFERENCES owners(id),
    CONSTRAINT fk_owner_access_user FOREIGN KEY (user_id) REFERENCES users(id)
);
