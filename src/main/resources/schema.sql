CREATE TABLE IF NOT EXISTS is2_app_user (
    id            SERIAL PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT now(),
    role          VARCHAR(20)  NOT NULL DEFAULT 'USER' CONSTRAINT is2_app_user_role_valid CHECK (role IN ('USER', 'ADMIN')),
    CONSTRAINT is2_app_user_username_unique    UNIQUE (username),
    CONSTRAINT is2_app_user_username_not_blank CHECK (length(btrim(username)) > 0)
);

CREATE TABLE IF NOT EXISTS is2_refresh_token (
    id         SERIAL PRIMARY KEY,
    user_id    INTEGER     NOT NULL REFERENCES is2_app_user (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL,
    created_at TIMESTAMP   NOT NULL DEFAULT now(),
    expires_at TIMESTAMP   NOT NULL,
    revoked_at TIMESTAMP,
    CONSTRAINT is2_refresh_token_hash_unique UNIQUE (token_hash)
);

CREATE INDEX IF NOT EXISTS is2_refresh_token_user_idx ON is2_refresh_token (user_id);

CREATE TABLE IF NOT EXISTS is2_coordinates (
    id       SERIAL PRIMARY KEY,
    x        BIGINT  NOT NULL,
    y        INTEGER NOT NULL,
    owner_id INTEGER NOT NULL REFERENCES is2_app_user (id) ON DELETE RESTRICT,
    version  INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS is2_location (
    id       SERIAL PRIMARY KEY,
    x        BIGINT           NOT NULL,
    y        DOUBLE PRECISION NOT NULL,
    name     VARCHAR(255),
    owner_id INTEGER NOT NULL REFERENCES is2_app_user (id) ON DELETE RESTRICT,
    version  INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT is2_location_name_not_blank CHECK (name IS NULL OR length(btrim(name)) > 0)
);

CREATE TABLE IF NOT EXISTS is2_route (
    id               SERIAL PRIMARY KEY,
    name             VARCHAR(255) NOT NULL,
    coordinates_id   INTEGER      NOT NULL REFERENCES is2_coordinates (id) ON DELETE RESTRICT,
    creation_date    TIMESTAMP    NOT NULL DEFAULT now(),
    from_location_id INTEGER      REFERENCES is2_location (id) ON DELETE RESTRICT,
    to_location_id   INTEGER      REFERENCES is2_location (id) ON DELETE RESTRICT,
    distance         INTEGER      NOT NULL,
    rating           REAL,
    owner_id         INTEGER      NOT NULL REFERENCES is2_app_user (id) ON DELETE RESTRICT,
    version          INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT is2_route_id_positive     CHECK (id > 0),
    CONSTRAINT is2_route_name_not_blank  CHECK (length(btrim(name)) > 0),
    CONSTRAINT is2_route_distance_gt_one CHECK (distance > 1),
    CONSTRAINT is2_route_rating_positive CHECK (rating IS NULL OR rating > 0)
);

CREATE TABLE IF NOT EXISTS is2_import_operation (
    id                 SERIAL PRIMARY KEY,
    user_id            INTEGER       NOT NULL REFERENCES is2_app_user (id) ON DELETE RESTRICT,
    status             VARCHAR(20)   NOT NULL,
    file_name          VARCHAR(255)  NOT NULL,
    format             VARCHAR(10)   NOT NULL,
    objects_count      INTEGER,
    error_message      VARCHAR(2000),
    storage_object_key VARCHAR(512),
    content_type       VARCHAR(128),
    file_size          BIGINT,
    started_at         TIMESTAMP     NOT NULL DEFAULT now(),
    finished_at        TIMESTAMP,
    CONSTRAINT is2_import_operation_status_valid CHECK (status IN ('IN_PROGRESS', 'SUCCESS', 'FAILED')),
    CONSTRAINT is2_import_operation_format_valid CHECK (format IN ('JSON', 'YAML', 'CSV')),
    CONSTRAINT is2_import_operation_count_only_on_success CHECK ((status = 'SUCCESS') = (objects_count IS NOT NULL)),
    CONSTRAINT is2_import_operation_count_non_negative CHECK (objects_count IS NULL OR objects_count >= 0)
);

ALTER TABLE is2_import_operation ADD COLUMN IF NOT EXISTS storage_object_key VARCHAR(512);
ALTER TABLE is2_import_operation ADD COLUMN IF NOT EXISTS content_type VARCHAR(128);
ALTER TABLE is2_import_operation ADD COLUMN IF NOT EXISTS file_size BIGINT;

CREATE INDEX IF NOT EXISTS is2_import_operation_user_idx ON is2_import_operation (user_id);

CREATE INDEX IF NOT EXISTS is2_route_from_idx ON is2_route (from_location_id);
CREATE INDEX IF NOT EXISTS is2_route_to_idx ON is2_route (to_location_id);
CREATE INDEX IF NOT EXISTS is2_route_coordinates_idx ON is2_route (coordinates_id);
CREATE INDEX IF NOT EXISTS is2_route_owner_idx ON is2_route (owner_id);
CREATE INDEX IF NOT EXISTS is2_location_owner_idx ON is2_location (owner_id);
CREATE INDEX IF NOT EXISTS is2_coordinates_owner_idx ON is2_coordinates (owner_id);
CREATE INDEX IF NOT EXISTS is2_route_name_upper_idx ON is2_route (upper(name));
CREATE INDEX IF NOT EXISTS is2_location_name_upper_idx ON is2_location (upper(name));
