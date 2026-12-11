CREATE TABLE listings (
    id               BIGSERIAL      PRIMARY KEY,
    reference        VARCHAR(20)    NOT NULL UNIQUE,
    seller_id        BIGINT         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category_id      BIGINT         NOT NULL REFERENCES categories (id) ON DELETE RESTRICT,
    title            VARCHAR(140)   NOT NULL,
    description      VARCHAR(4000)  NOT NULL,
    price            NUMERIC(12, 2) NOT NULL CHECK (price >= 0),
    currency         VARCHAR(3)     NOT NULL DEFAULT 'EGP',
    negotiable       BOOLEAN        NOT NULL DEFAULT FALSE,
    item_condition   VARCHAR(20)    NOT NULL,
    governorate      VARCHAR(40)    NOT NULL,
    area             VARCHAR(80),
    status           VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    view_count       BIGINT         NOT NULL DEFAULT 0,
    favorite_count   INTEGER        NOT NULL DEFAULT 0,
    version          BIGINT         NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    published_at     TIMESTAMPTZ,
    expires_at       TIMESTAMPTZ,

    -- Full-text search vector, maintained by the database rather than by application code:
    -- a GENERATED column can never drift out of sync with the row it describes, which an
    -- application-maintained column or a trigger eventually does.
    --
    -- 'simple' rather than 'english': listings are a mix of Arabic and English, and the
    -- english stemmer would mangle Arabic terms while helping only half the corpus.
    -- Title is weighted A and description B, so a keyword in the title ranks higher.
    search_vector    TSVECTOR GENERATED ALWAYS AS (
        setweight(to_tsvector('simple', COALESCE(title, '')), 'A') ||
        setweight(to_tsvector('simple', COALESCE(description, '')), 'B')
    ) STORED
);

CREATE INDEX ix_listings_search      ON listings USING GIN (search_vector);

-- The browse screen is always "active listings, newest first", optionally narrowed by
-- category, price or governorate. A partial index on status keeps it small: expired and
-- draft rows are never browsed.
CREATE INDEX ix_listings_active_recent ON listings (published_at DESC)
    WHERE status = 'ACTIVE';
CREATE INDEX ix_listings_category     ON listings (category_id, status);
CREATE INDEX ix_listings_governorate  ON listings (governorate, status);
CREATE INDEX ix_listings_price        ON listings (price) WHERE status = 'ACTIVE';
CREATE INDEX ix_listings_seller       ON listings (seller_id, created_at DESC);

-- Reclaiming expired listings scans by expiry, so it gets its own partial index.
CREATE INDEX ix_listings_expiry ON listings (expires_at) WHERE status = 'ACTIVE';

CREATE TABLE listing_images (
    id           BIGSERIAL    PRIMARY KEY,
    listing_id   BIGINT       NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    storage_key  VARCHAR(200) NOT NULL UNIQUE,
    thumb_key    VARCHAR(200) NOT NULL,
    content_type VARCHAR(40)  NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    width        INTEGER      NOT NULL,
    height       INTEGER      NOT NULL,
    position     INTEGER      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT ux_listing_images_position UNIQUE (listing_id, position)
);

CREATE INDEX ix_listing_images_listing ON listing_images (listing_id, position);

CREATE TABLE favorites (
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    listing_id BIGINT      NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    -- The primary key is what makes "favourite" idempotent: a double tap cannot
    -- create two rows, so the counter cannot drift.
    PRIMARY KEY (user_id, listing_id)
);

CREATE INDEX ix_favorites_listing ON favorites (listing_id);
CREATE INDEX ix_favorites_user_recent ON favorites (user_id, created_at DESC);
