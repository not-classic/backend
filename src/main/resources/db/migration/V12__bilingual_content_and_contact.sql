-- =====================================================================================
-- NOT CLASSIC — V12 : site entièrement bilingue + coordonnées de contact (demande client du 11 décembre 2026)
-- 1. Les deux derniers textes non traduisibles affichés au public passent en jsonb {"fr","en"} (décision n° 4).
-- 2. Coordonnées de la page CONTACT, modifiables en back-office > Paramètres (ENF-08).
-- =====================================================================================

ALTER TABLE product
    ALTER COLUMN composition TYPE jsonb
    USING CASE WHEN composition IS NULL OR btrim(composition) = '' THEN NULL ELSE jsonb_build_object('fr', composition) END;

ALTER TABLE design
    ALTER COLUMN name TYPE jsonb USING jsonb_build_object('fr', name);

INSERT INTO site_setting (key, value, description, public) VALUES
    ('contact.name',  'Malick Zan',                  'Nom affiché sur la page CONTACT',                                        true),
    ('contact.phone', '+226 64 28 72 23',            'Téléphone et WhatsApp affichés sur la page CONTACT',                     true),
    ('contact.city',  'Ouagadougou',                 'Ville affichée sur la page CONTACT',                                     true),
    ('contact.country', 'BF',                        'Pays (code ISO à deux lettres) affiché sur la page CONTACT',             true),
    ('contact.areas', 'Ouaga 2000,Zone 1',           'Quartiers où nous trouver, séparés par des virgules (page CONTACT)',      true);

-- Titre de la philosophie : traduit en français (uniquement s'il n'a pas été modifié par l'admin)
UPDATE site_setting
SET value = '{"fr":"Pense autrement. Porte autrement.","en":"Think different. Wear different."}'
WHERE key = 'home.philosophy.title'
  AND value = '{"fr":"Think different. Wear different.","en":"Think different. Wear different."}';
