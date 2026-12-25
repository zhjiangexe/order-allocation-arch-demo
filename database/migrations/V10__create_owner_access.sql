CREATE TABLE owner_access (
    user_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    CONSTRAINT owner_access_pkey PRIMARY KEY (user_id, owner_id),
    CONSTRAINT fk_owner_access_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT fk_owner_access_owner FOREIGN KEY (owner_id) REFERENCES owners(id)
);
