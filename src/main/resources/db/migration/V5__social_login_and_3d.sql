-- =====================================================================================
-- NOT CLASSIC — V5 : connexion Google / Apple et modèles 3D du Custom Studio
-- =====================================================================================

-- Comptes créés par Google / Apple : aucun mot de passe connu (connexion sans secret partagé)
ALTER TABLE app_user ALTER COLUMN password_hash DROP NOT NULL;

-- Identité externe vérifiée (jeton d'identité signé par le fournisseur), liée à un compte NOT CLASSIC
CREATE TABLE user_identity (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id       bigint       NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    provider      varchar(20)  NOT NULL,
    subject       varchar(255) NOT NULL,                 -- « sub » stable du fournisseur
    email         varchar(254),
    created_at    timestamptz  NOT NULL DEFAULT now(),
    last_login_at timestamptz,
    CONSTRAINT chk_user_identity_provider CHECK (provider IN ('GOOGLE', 'APPLE')),
    CONSTRAINT uq_user_identity UNIQUE (provider, subject)
);
CREATE INDEX idx_user_identity_user ON user_identity (user_id);

-- Modèle 3D d'un type de vêtement (GLB importé en back-office ; absent = modèle procédural de démonstration).
-- decal : projection des designs sur le modèle, {"front":{"position":[x,y,z],"scale":[w,h,d]},"back":{...}}
CREATE TABLE garment_model (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    garment_type_id bigint       NOT NULL UNIQUE REFERENCES garment_type (id) ON DELETE CASCADE,
    model_url       text         NOT NULL,
    fabric_material varchar(80),                          -- matériau teinté par la couleur choisie (vide = tous)
    decal           jsonb        NOT NULL,
    camera_distance double precision NOT NULL DEFAULT 3,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT chk_garment_model_camera CHECK (camera_distance > 0)
);

-- Médias : modèles 3D GLB (binaire glTF), jusqu'à 25 Mo ; les autres médias restent limités à 10 Mo côté service
ALTER TABLE media_file DROP CONSTRAINT chk_media_file_key;
ALTER TABLE media_file ADD CONSTRAINT chk_media_file_key CHECK (storage_key ~ '^[0-9a-f-]{36}\.(jpg|png|webp|avif|mp4|glb)$');
ALTER TABLE media_file DROP CONSTRAINT chk_media_file_type;
ALTER TABLE media_file ADD CONSTRAINT chk_media_file_type
    CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp', 'image/avif', 'video/mp4', 'model/gltf-binary'));
ALTER TABLE media_file DROP CONSTRAINT chk_media_file_size;
ALTER TABLE media_file ADD CONSTRAINT chk_media_file_size
    CHECK (size_bytes > 0 AND size_bytes <= 26214400 AND octet_length(data) = size_bytes);
ALTER TABLE media_file DROP CONSTRAINT chk_media_file_folder;
ALTER TABLE media_file ADD CONSTRAINT chk_media_file_folder
    CHECK (folder IN ('PRODUCTS', 'COLLECTIONS', 'CONTENT', 'DESIGNS', 'MOCKUPS', 'PREVIEWS', 'MODELS'));
