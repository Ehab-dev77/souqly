CREATE TABLE users (
    id            BIGSERIAL    PRIMARY KEY,
    email         VARCHAR(180) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name  VARCHAR(80)  NOT NULL,
    phone         VARCHAR(20),
    role          VARCHAR(20)  NOT NULL DEFAULT 'MEMBER',
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX ux_users_email_lower ON users (LOWER(email));

-- Categories form a two-level tree (Vehicles > Cars). A self-referencing parent_id keeps
-- it one table; the depth limit is enforced in the service, not the schema, because a
-- CHECK constraint cannot see the parent's own parent.
CREATE TABLE categories (
    id        BIGSERIAL    PRIMARY KEY,
    parent_id BIGINT       REFERENCES categories (id) ON DELETE RESTRICT,
    slug      VARCHAR(60)  NOT NULL UNIQUE,
    name_en   VARCHAR(80)  NOT NULL,
    name_ar   VARCHAR(80)  NOT NULL,
    sort_order INTEGER     NOT NULL DEFAULT 0
);

CREATE INDEX ix_categories_parent ON categories (parent_id);
