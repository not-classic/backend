-- =====================================================================================
-- NOT CLASSIC — V4 : stockage des médias dans PostgreSQL (décision du 9 décembre 2026)
-- Remplace le stockage objet S3/MinIO : photos produits, visuels de collection, vidéos hero et,
-- au Sprint 2, aperçus PNG du Custom Studio. Servis par GET /api/v1/media/{storage_key}.
-- =====================================================================================
CREATE TABLE media_file (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    storage_key  varchar(80)  NOT NULL UNIQUE,          -- {uuid}.{ext}, utilisé dans l'URL publique
    folder       varchar(20)  NOT NULL,
    content_type varchar(40)  NOT NULL,
    size_bytes   integer      NOT NULL,
    sha256       char(64)     NOT NULL,                 -- ETag fort et détection de doublons
    width        integer,
    height       integer,
    data         bytea        NOT NULL,
    created_at   timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_media_file_key    CHECK (storage_key ~ '^[0-9a-f-]{36}\.(jpg|png|webp|avif|mp4)$'),
    CONSTRAINT chk_media_file_folder CHECK (folder IN ('PRODUCTS', 'COLLECTIONS', 'CONTENT', 'DESIGNS', 'MOCKUPS', 'PREVIEWS')),
    CONSTRAINT chk_media_file_type   CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp', 'image/avif', 'video/mp4')),
    CONSTRAINT chk_media_file_size   CHECK (size_bytes > 0 AND size_bytes <= 10485760 AND octet_length(data) = size_bytes),
    CONSTRAINT chk_media_file_dims   CHECK ((width IS NULL OR width > 0) AND (height IS NULL OR height > 0))
);

-- Les formats acceptés sont déjà compressés : stockage hors ligne (TOAST) sans recompression inutile
ALTER TABLE media_file ALTER COLUMN data SET STORAGE EXTERNAL;

CREATE INDEX idx_media_file_sha256 ON media_file (sha256);
