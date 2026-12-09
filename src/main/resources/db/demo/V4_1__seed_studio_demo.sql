-- =====================================================================================
-- NOT CLASSIC — V4.1 : DÉMO du Custom Studio (profil dev UNIQUEMENT, comme V2)
-- Visuels générés par FRONTEND/scripts/generate_studio_demo.py, servis par le front (/demo/studio/...).
-- Convention : les migrations de démo prennent une version décimale (V4_1 = 4.1) pour ne jamais occuper
-- un numéro entier dont le schéma aurait besoin.
-- =====================================================================================

-- Mockups : 3 vêtements × 2 mannequins × 2 vues (calques base / masque / ombres) -----------
INSERT INTO mockup_template (garment_type_id, mannequin, view, base_layer_url, shadow_layer_url, mask_url, width_px, height_px)
SELECT g.id, m.mannequin, v.view,
       '/demo/studio/mockups/' || lower(m.kind) || '-' || m.body || '-base.png',
       '/demo/studio/mockups/' || lower(m.kind) || '-' || m.body || '-' || lower(v.view) || '-shadow.png',
       '/demo/studio/mockups/' || lower(m.kind) || '-' || m.body || '-' || lower(v.view) || '-mask.png',
       1000, 1200
FROM (VALUES ('TSHIRT', 'm', 'MALE'), ('TSHIRT', 'f', 'FEMALE'),
             ('POLO', 'm', 'MALE'), ('POLO', 'f', 'FEMALE'),
             ('HOODIE', 'm', 'MALE'), ('HOODIE', 'f', 'FEMALE')) AS m(kind, body, mannequin)
CROSS JOIN (VALUES ('FRONT'), ('BACK')) AS v(view)
JOIN garment_type g ON g.code = m.kind;

-- Zones d'impression (coordonnées relatives au mockup, communes aux deux mannequins) -------
-- SLEEVE_LEFT = manche gauche du porteur, donc à droite de l'image en vue de face.
INSERT INTO print_zone (garment_type_id, code, name, view, x, y, width, height, extra_price_minor, position)
SELECT g.id, z.code, z.name::jsonb, z.view, z.x, z.y, z.w, z.h, z.price, z.pos
FROM (VALUES
    ('TSHIRT', 'CHEST_CENTER', '{"fr":"Poitrine","en":"Chest"}',               'FRONT', 0.37,  0.29,  0.26,  0.24, 3000, 10),
    ('TSHIRT', 'CHEST_LEFT',   '{"fr":"Cœur","en":"Left chest"}',              'FRONT', 0.565, 0.29,  0.10,  0.08, 2000, 20),
    ('TSHIRT', 'SLEEVE_LEFT',  '{"fr":"Manche gauche","en":"Left sleeve"}',    'FRONT', 0.76,  0.255, 0.055, 0.06, 1500, 30),
    ('TSHIRT', 'SLEEVE_RIGHT', '{"fr":"Manche droite","en":"Right sleeve"}',   'FRONT', 0.185, 0.255, 0.055, 0.06, 1500, 40),
    ('TSHIRT', 'BACK',         '{"fr":"Dos","en":"Back"}',                     'BACK',  0.36,  0.27,  0.28,  0.32, 5000, 50),
    ('POLO',   'CHEST_LEFT',   '{"fr":"Cœur","en":"Left chest"}',              'FRONT', 0.565, 0.30,  0.10,  0.08, 2000, 20),
    ('POLO',   'SLEEVE_LEFT',  '{"fr":"Manche gauche","en":"Left sleeve"}',    'FRONT', 0.76,  0.255, 0.055, 0.06, 1500, 30),
    ('POLO',   'SLEEVE_RIGHT', '{"fr":"Manche droite","en":"Right sleeve"}',   'FRONT', 0.185, 0.255, 0.055, 0.06, 1500, 40),
    ('POLO',   'BACK',         '{"fr":"Dos","en":"Back"}',                     'BACK',  0.36,  0.27,  0.28,  0.32, 5000, 50),
    ('HOODIE', 'CHEST_CENTER', '{"fr":"Poitrine","en":"Chest"}',               'FRONT', 0.37,  0.36,  0.26,  0.20, 3000, 10),
    ('HOODIE', 'CHEST_LEFT',   '{"fr":"Cœur","en":"Left chest"}',              'FRONT', 0.565, 0.30,  0.10,  0.07, 2000, 20),
    ('HOODIE', 'SLEEVE_LEFT',  '{"fr":"Manche gauche","en":"Left sleeve"}',    'FRONT', 0.735, 0.30,  0.05,  0.09, 1500, 30),
    ('HOODIE', 'SLEEVE_RIGHT', '{"fr":"Manche droite","en":"Right sleeve"}',   'FRONT', 0.215, 0.30,  0.05,  0.09, 1500, 40),
    ('HOODIE', 'BACK',         '{"fr":"Dos","en":"Back"}',                     'BACK',  0.36,  0.40,  0.28,  0.30, 5000, 50)
) AS z(kind, code, name, view, x, y, w, h, price, pos)
JOIN garment_type g ON g.code = z.kind;

-- Designs NOT CLASSIC ------------------------------------------------------------------------
INSERT INTO design (name, file_url, thumbnail_url, tags, premium, extra_price_minor, status, width_px, height_px) VALUES
    ('NOT CLASSIC — noir',        '/demo/studio/designs/logo-black.png',       '/demo/studio/designs/logo-black.png',       '{logo}',            false, 0,    'ACTIVE', 1101, 659),
    ('NOT CLASSIC — blanc',       '/demo/studio/designs/logo-white.png',       '/demo/studio/designs/logo-white.png',       '{logo}',            false, 0,    'ACTIVE', 1101, 659),
    ('Think different — blanc',   '/demo/studio/designs/slogan-white.png',     '/demo/studio/designs/slogan-white.png',     '{slogan,typo}',     false, 0,    'ACTIVE', 1146, 314),
    ('Think different — noir',    '/demo/studio/designs/slogan-black.png',     '/demo/studio/designs/slogan-black.png',     '{slogan,typo}',     false, 0,    'ACTIVE', 1146, 314),
    ('Symbole',                   '/demo/studio/designs/symbol-red.png',       '/demo/studio/designs/symbol-red.png',       '{symbole}',         false, 0,    'ACTIVE', 287,  287),
    ('Not For Everyone',          '/demo/studio/designs/not-for-everyone.png', '/demo/studio/designs/not-for-everyone.png', '{typo,exclusif}',   true,  3000, 'ACTIVE', 837,  472),
    ('Mindset',                   '/demo/studio/designs/mindset.png',          '/demo/studio/designs/mindset.png',          '{typo}',            false, 0,    'ACTIVE', 415,  99);

-- Compatibilités design ↔ zones (RG-03), pour tous les types de vêtement --------------------
INSERT INTO design_zone (design_id, print_zone_id)
SELECT d.id, z.id
FROM design d
JOIN print_zone z ON z.code = ANY (CASE d.file_url
    WHEN '/demo/studio/designs/logo-black.png'       THEN ARRAY['CHEST_CENTER', 'CHEST_LEFT', 'BACK']
    WHEN '/demo/studio/designs/logo-white.png'       THEN ARRAY['CHEST_CENTER', 'CHEST_LEFT', 'BACK']
    WHEN '/demo/studio/designs/slogan-white.png'     THEN ARRAY['CHEST_CENTER', 'BACK']
    WHEN '/demo/studio/designs/slogan-black.png'     THEN ARRAY['CHEST_CENTER', 'BACK']
    WHEN '/demo/studio/designs/symbol-red.png'       THEN ARRAY['CHEST_CENTER', 'CHEST_LEFT', 'SLEEVE_LEFT', 'SLEEVE_RIGHT', 'BACK']
    WHEN '/demo/studio/designs/not-for-everyone.png' THEN ARRAY['CHEST_CENTER', 'BACK']
    WHEN '/demo/studio/designs/mindset.png'          THEN ARRAY['CHEST_LEFT', 'SLEEVE_LEFT', 'SLEEVE_RIGHT']
END)
WHERE d.file_url LIKE '/demo/studio/designs/%';
