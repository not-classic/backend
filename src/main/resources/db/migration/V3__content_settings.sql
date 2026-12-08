-- =====================================================================================
-- NOT CLASSIC — V3 : paramètres éditoriaux de la HOME et liens de contact (Sprint 1)
-- V2 est réservé aux données de démo (db/demo, profil dev uniquement).
-- Valeurs JSON {"fr","en"} pour les textes traduisibles ; tout est modifiable en back-office (ENF-08).
-- =====================================================================================
INSERT INTO site_setting (key, value, description, public) VALUES
    ('home.hero.type',        'IMAGE',              'Type du visuel plein écran de la HOME (IMAGE ou VIDEO)', true),
    ('home.hero.media_url',   '/brand/hero.webp',   'URL du visuel ou de la vidéo hero (vidéo < 4 Mo)',      true),
    ('home.hero.poster_url',  '',                   'Image affichée avant le chargement de la vidéo hero',   true),
    ('home.philosophy.title', '{"fr":"Think different. Wear different.","en":"Think different. Wear different."}',
                              'Titre du bloc philosophie de la HOME', true),
    ('home.philosophy.body',  '{"fr":"NOT CLASSIC n''est pas une marque de vêtements. C''est une mentalité : la différence, l''ambition, l''indépendance d''esprit. Chaque pièce est pensée pour ceux qui refusent d''être comme tout le monde.","en":"NOT CLASSIC is not a clothing brand. It is a mindset: difference, ambition, independence of mind. Every piece is made for those who refuse to be like everyone else."}',
                              'Texte du bloc philosophie de la HOME', true),
    ('contact.email',         'contact@notclassic.com', 'Adresse de contact affichée sur le site',          true),
    ('social.instagram.url',  '',                   'Lien Instagram (vide = masqué)',                        true),
    ('social.tiktok.url',     '',                   'Lien TikTok (vide = masqué)',                           true);
