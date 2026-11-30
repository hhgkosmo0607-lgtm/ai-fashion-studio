-- wardrobe module (DATABASE.md §3.1, §3.2)

CREATE TABLE garments (
    id            UUID PRIMARY KEY,
    display_name  TEXT        NOT NULL CHECK (length(display_name) BETWEEN 1 AND 80),
    ownership     TEXT        NOT NULL CHECK (ownership IN ('OWNED', 'WISHLIST')),
    category      TEXT        CHECK (category IN ('OUTER', 'TOP', 'BOTTOM', 'DRESS', 'SHOES', 'BAG', 'ACCESSORY')),
    status        TEXT        NOT NULL CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED')),
    source_note   TEXT,
    archived_at   TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    version       INT         NOT NULL DEFAULT 0,
    CHECK (status <> 'ACTIVE' OR category IS NOT NULL),
    CHECK ((status = 'ARCHIVED') = (archived_at IS NOT NULL))
);

CREATE INDEX garments_filter_idx ON garments (status, ownership, category);

CREATE TABLE garment_images (
    id               UUID PRIMARY KEY,
    garment_id       UUID        NOT NULL REFERENCES garments (id) ON DELETE RESTRICT,
    kind             TEXT        NOT NULL CHECK (kind IN ('ORIGINAL', 'NORMALIZED', 'GARMENT_CROP')),
    image_version    INT         NOT NULL CHECK (image_version > 0),
    parent_image_id  UUID        REFERENCES garment_images (id),
    storage_key      TEXT        NOT NULL UNIQUE,
    sha256           CHAR(64)    NOT NULL,
    mime             TEXT        NOT NULL,
    width            INT         NOT NULL CHECK (width > 0),
    height           INT         NOT NULL CHECK (height > 0),
    bytes            BIGINT      NOT NULL CHECK (bytes > 0),
    crop_box         JSONB,
    is_primary       BOOLEAN     NOT NULL DEFAULT false,
    created_at       TIMESTAMPTZ NOT NULL,
    UNIQUE (garment_id, image_version),
    CHECK ((kind = 'GARMENT_CROP') = (crop_box IS NOT NULL AND parent_image_id IS NOT NULL))
);

CREATE UNIQUE INDEX garment_images_one_primary_uq ON garment_images (garment_id) WHERE is_primary;
CREATE INDEX garment_images_original_sha_idx ON garment_images (sha256) WHERE kind = 'ORIGINAL';
