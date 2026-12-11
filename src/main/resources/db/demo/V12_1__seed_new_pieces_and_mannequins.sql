-- =====================================================================================
-- NOT CLASSIC — V12.1 : DÉMO (profil dev UNIQUEMENT) — pièces photographiées par le client (11 décembre 2026)
-- Foulards, casquettes, hoodies et blouson : photos de FRONTEND/IMAGES recadrées par scripts/prepare_new_photos.py.
-- ⚠ PRIX et STOCKS PROVISOIRES, à fixer par le client en back-office. Composition volontairement vide (non communiquée).
-- + nouveaux mannequins du Custom Studio (calques 2D rendus depuis les modèles 3D) et zones recalées.
-- =====================================================================================

INSERT INTO category (slug, name, position) VALUES
    ('foulards',   '{"fr":"Foulards","en":"Scarves"}', 50),
    ('casquettes', '{"fr":"Casquettes","en":"Caps"}',  60);

INSERT INTO color (code, name, hex_code) VALUES
    ('OCHRE',       '{"fr":"Ocre","en":"Ochre"}',                     '#B07A1E'),
    ('BURGUNDY',    '{"fr":"Rouge profond","en":"Deep red"}',         '#8E1B24'),
    ('BEIGE',       '{"fr":"Beige","en":"Beige"}',                    '#CDB892'),
    ('WHITE_BLACK', '{"fr":"Blanc et noir","en":"White and black"}',  '#EDEDED');

-- Taille unique : libellé traduit côté site (« Unique » / « One size »)
INSERT INTO size (label, sort_order) VALUES ('UNIQUE', 5);

INSERT INTO garment_type (code, name, custom_base_price_minor, customizable, position) VALUES
    ('SCARF', '{"fr":"Foulard","en":"Scarf"}',  0, false, 50),
    ('CAP',   '{"fr":"Casquette","en":"Cap"}',  0, false, 60);

INSERT INTO garment_type_color (garment_type_id, color_id)
SELECT g.id, c.id
FROM (VALUES ('SCARF', 'OCHRE'), ('SCARF', 'BURGUNDY'), ('CAP', 'WHITE_BLACK'), ('JACKET', 'BEIGE')) AS v(garment, color)
JOIN garment_type g ON g.code = v.garment
JOIN color c ON c.code = v.color;

INSERT INTO product (slug, name, description, base_price_minor, status, exclusive, category_id, garment_type_id, published_at)
SELECT p.slug, p.name::jsonb, p.description::jsonb, p.price, 'ACTIVE', p.exclusive,
       (SELECT id FROM category WHERE slug = p.category), (SELECT id FROM garment_type WHERE code = p.garment),
       now() - (p.rank || ' minutes')::interval
FROM (VALUES
    ('foulard-bogolan-ocre', '{"fr":"Foulard Bogolan — Ocre","en":"Bogolan Scarf — Ochre"}',
     '{"fr":"Ocre, brun et noir, d''inspiration bogolan. Long et texturé : noué au cou, porté en capuche, jamais deux fois pareil.","en":"Ochre, brown and black, inspired by bogolan mudcloth. Long and textured: tied at the neck, worn as a hood, never twice the same."}',
     15000, true, 'foulards', 'SCARF', 1),
    ('foulard-bogolan-rouge', '{"fr":"Foulard Bogolan — Rouge","en":"Bogolan Scarf — Red"}',
     '{"fr":"Rouge profond, motifs blancs géométriques d''inspiration bogolan. Le même geste, une autre voix.","en":"Deep red with white geometric motifs inspired by bogolan mudcloth. Same gesture, another voice."}',
     15000, true, 'foulards', 'SCARF', 2),
    ('casquette-trucker-interdit', '{"fr":"Casquette Trucker — L''Interdit","en":"Trucker Cap — The Ban"}',
     '{"fr":"Façade blanche, filet et visière noirs, le symbole barré en grand. NOT CLASSIC sur le côté.","en":"White front, black mesh and visor, the crossed-out symbol writ large. NOT CLASSIC on the side."}',
     12000, true, 'casquettes', 'CAP', 3),
    ('casquette-trucker-nc', '{"fr":"Casquette Trucker — Monogramme","en":"Trucker Cap — Monogram"}',
     '{"fr":"Le monogramme NC en trait vif, frappé d''une croix rouge. Façade blanche, filet noir.","en":"The NC monogram in sharp lines, struck with a red cross. White front, black mesh."}',
     12000, true, 'casquettes', 'CAP', 4),
    ('casquette-trucker-nc-tag', '{"fr":"Casquette Trucker — Tag","en":"Trucker Cap — Tag"}',
     '{"fr":"Le monogramme NC et ses deux tags rouges, comme posés à la bombe.","en":"The NC monogram and its two red tags, as if sprayed on."}',
     12000, true, 'casquettes', 'CAP', 5),
    ('hoodie-rouge-surpique', '{"fr":"Hoodie Zippé — Rouge surpiqué","en":"Zip Hoodie — Red top-stitched"}',
     '{"fr":"Rouge NOT CLASSIC, zip intégral, surpiqûres blanches sur la capuche et les poches, logo sur le cœur.","en":"NOT CLASSIC red, full zip, white top-stitching on the hood and pockets, logo on the heart."}',
     35000, true, 'hoodies-sweats', 'HOODIE', 6),
    ('hoodie-blanc-logo-dos', '{"fr":"Hoodie — Blanc, logo dos","en":"Hoodie — White, back logo"}',
     '{"fr":"Blanc net, capuche ample, logo NOT CLASSIC imprimé dans le dos. On te reconnaît de loin.","en":"Crisp white, generous hood, NOT CLASSIC logo printed on the back. Recognised from afar."}',
     35000, false, 'hoodies-sweats', 'HOODIE', 7),
    ('blouson-monogramme-beige', '{"fr":"Blouson Monogramme — Beige","en":"Monogram Jacket — Beige"}',
     '{"fr":"Blouson zippé beige, col et poignets côtelés, monogramme noir sur le cœur.","en":"Beige zip jacket, ribbed collar and cuffs, black monogram on the heart."}',
     45000, false, 'vestes', 'JACKET', 8)
) AS p(slug, name, description, price, exclusive, category, garment, rank);

INSERT INTO product_variant (sku, product_id, color_id, size_id, stock_quantity, low_stock_threshold)
SELECT 'NC-' || g.code || '-' || pr.id || '-' || c.code || '-' || s.label, pr.id, c.id, s.id, 10, 3
FROM (VALUES
    ('foulard-bogolan-ocre', 'OCHRE', 'UNIQUE'), ('foulard-bogolan-rouge', 'BURGUNDY', 'UNIQUE'),
    ('casquette-trucker-interdit', 'WHITE_BLACK', 'UNIQUE'), ('casquette-trucker-nc', 'WHITE_BLACK', 'UNIQUE'),
    ('casquette-trucker-nc-tag', 'WHITE_BLACK', 'UNIQUE'),
    ('hoodie-rouge-surpique', 'RED', 'S'), ('hoodie-rouge-surpique', 'RED', 'M'), ('hoodie-rouge-surpique', 'RED', 'L'), ('hoodie-rouge-surpique', 'RED', 'XL'),
    ('hoodie-blanc-logo-dos', 'WHITE', 'S'), ('hoodie-blanc-logo-dos', 'WHITE', 'M'), ('hoodie-blanc-logo-dos', 'WHITE', 'L'), ('hoodie-blanc-logo-dos', 'WHITE', 'XL'),
    ('blouson-monogramme-beige', 'BEIGE', 'M'), ('blouson-monogramme-beige', 'BEIGE', 'L'), ('blouson-monogramme-beige', 'BEIGE', 'XL')
) AS v(slug, color, size)
JOIN product pr ON pr.slug = v.slug
JOIN garment_type g ON g.id = pr.garment_type_id
JOIN color c ON c.code = v.color
JOIN size s ON s.label = v.size;

INSERT INTO stock_movement (product_variant_id, delta, reason, note)
SELECT pv.id, pv.stock_quantity, 'INITIAL', 'Stock de démo (provisoire)'
FROM product_variant pv JOIN product pr ON pr.id = pv.product_id
WHERE pr.slug IN ('foulard-bogolan-ocre', 'foulard-bogolan-rouge', 'casquette-trucker-interdit', 'casquette-trucker-nc',
                  'casquette-trucker-nc-tag', 'hoodie-rouge-surpique', 'hoodie-blanc-logo-dos', 'blouson-monogramme-beige');

INSERT INTO product_media (product_id, url, view, position, alt_text, width, height)
SELECT pr.id, '/demo/products/' || m.file || '.webp', m.view, m.position, m.alt::jsonb, m.w, m.h
FROM (VALUES
    ('foulard-bogolan-ocre', 'foulard-bogolan-ocre-1', 'FRONT', 0, '{"fr":"Foulard ocre à motifs noirs, posé à plat","en":"Ochre scarf with black motifs, laid flat"}', 853, 1137),
    ('foulard-bogolan-ocre', 'foulard-bogolan-ocre-2', 'LIFESTYLE', 1, '{"fr":"Foulard ocre porté en capuche sur un bonnet","en":"Ochre scarf worn as a hood over a beanie"}', 501, 669),
    ('foulard-bogolan-rouge', 'foulard-bogolan-rouge-1', 'FRONT', 0, '{"fr":"Foulard rouge à motifs blancs porté en capuche","en":"Red scarf with white motifs worn as a hood"}', 454, 604),
    ('foulard-bogolan-rouge', 'foulard-bogolan-rouge-2', 'LIFESTYLE', 1, '{"fr":"Les foulards ocre et rouge portés ensemble","en":"The ochre and red scarves worn side by side"}', 809, 1079),
    ('casquette-trucker-interdit', 'casquette-trucker-interdit-1', 'FRONT', 0, '{"fr":"Casquette trucker blanche et noire, symbole interdit","en":"White and black trucker cap with the ban symbol"}', 900, 1200),
    ('casquette-trucker-nc', 'casquette-trucker-nc-1', 'FRONT', 0, '{"fr":"Casquette trucker au monogramme NC","en":"Trucker cap with the NC monogram"}', 900, 1200),
    ('casquette-trucker-nc-tag', 'casquette-trucker-nc-tag-1', 'FRONT', 0, '{"fr":"Casquette trucker NC avec tags rouges","en":"NC trucker cap with red tags"}', 900, 1200),
    ('hoodie-rouge-surpique', 'hoodie-rouge-surpique-1', 'FRONT', 0, '{"fr":"Hoodie rouge à surpiqûres blanches, capuche relevée","en":"Red hoodie with white top-stitching, hood up"}', 435, 579),
    ('hoodie-rouge-surpique', 'hoodie-rouge-surpique-2', 'LIFESTYLE', 1, '{"fr":"Hoodie rouge porté avec un cargo blanc NOT CLASSIC","en":"Red hoodie worn with white NOT CLASSIC cargo pants"}', 478, 1159),
    ('hoodie-blanc-logo-dos', 'hoodie-blanc-logo-dos-1', 'BACK', 0, '{"fr":"Hoodie blanc de dos, logo NOT CLASSIC, de nuit","en":"White hoodie from behind, NOT CLASSIC logo, at night"}', 564, 754),
    ('hoodie-blanc-logo-dos', 'hoodie-blanc-logo-dos-2', 'LIFESTYLE', 1, '{"fr":"Hoodie blanc de dos, capuche relevée","en":"White hoodie from behind, hood up"}', 370, 493),
    ('blouson-monogramme-beige', 'blouson-monogramme-beige-1', 'FRONT', 0, '{"fr":"Blouson beige à monogramme noir","en":"Beige jacket with black monogram"}', 369, 492),
    ('blouson-monogramme-beige', 'blouson-monogramme-beige-2', 'LIFESTYLE', 1, '{"fr":"Blouson beige porté avec un pantalon blanc","en":"Beige jacket worn with white trousers"}', 434, 970)
) AS m(slug, file, view, position, alt, w, h)
JOIN product pr ON pr.slug = m.slug;

INSERT INTO collection_product (collection_id, product_id, position)
SELECT col.id, pr.id, cp.position
FROM (VALUES
    ('ouaga-nights', 'hoodie-rouge-surpique', 10), ('ouaga-nights', 'hoodie-blanc-logo-dos', 11), ('ouaga-nights', 'blouson-monogramme-beige', 12),
    ('mindset-drop-01', 'casquette-trucker-interdit', 10), ('mindset-drop-01', 'casquette-trucker-nc', 11), ('mindset-drop-01', 'casquette-trucker-nc-tag', 12),
    ('mindset-drop-01', 'foulard-bogolan-ocre', 13), ('mindset-drop-01', 'foulard-bogolan-rouge', 14)
) AS cp(collection, product, position)
JOIN collection col ON col.slug = cp.collection
JOIN product pr ON pr.slug = cp.product;

-- Custom Studio : calques 2D rendus depuis les mannequins 3D (face et dos distincts) ------------------------------
UPDATE mockup_template m
SET base_layer_url   = x.prefix || '-base.webp',
    mask_url         = x.prefix || '-mask.webp',
    shadow_layer_url = x.prefix || '-shadow.webp'
FROM (SELECT t.id, '/demo/studio/mannequins/' || lower(g.code) || '-' || CASE t.mannequin WHEN 'MALE' THEN 'm' ELSE 'f' END
                   || '-' || lower(t.view) AS prefix
      FROM mockup_template t JOIN garment_type g ON g.id = t.garment_type_id
      WHERE t.base_layer_url LIKE '/demo/studio/mockups/%') AS x
WHERE m.id = x.id;

-- Zones recalées sur les nouvelles silhouettes ; tailles inchangées, donc créations déjà enregistrées toujours valides
UPDATE print_zone z
SET x = v.x, y = v.y
FROM (VALUES
    ('TSHIRT', 'CHEST_CENTER', 0.37,  0.33),  ('TSHIRT', 'CHEST_LEFT', 0.545, 0.34), ('TSHIRT', 'SLEEVE_LEFT', 0.720, 0.41),
    ('TSHIRT', 'SLEEVE_RIGHT', 0.225, 0.41),  ('TSHIRT', 'BACK', 0.36, 0.31),
    ('POLO',   'CHEST_LEFT',   0.550, 0.35),  ('POLO', 'SLEEVE_LEFT', 0.715, 0.39),  ('POLO', 'SLEEVE_RIGHT', 0.230, 0.39),
    ('POLO',   'BACK',         0.36,  0.32),
    ('HOODIE', 'CHEST_CENTER', 0.37,  0.41),  ('HOODIE', 'CHEST_LEFT', 0.555, 0.35), ('HOODIE', 'SLEEVE_LEFT', 0.723, 0.42),
    ('HOODIE', 'SLEEVE_RIGHT', 0.227, 0.42),  ('HOODIE', 'BACK', 0.36, 0.40)
) AS v(garment, code, x, y)
JOIN garment_type g ON g.code = v.garment
WHERE z.garment_type_id = g.id AND z.code = v.code;

-- Traductions qui manquaient aux données de démo ------------------------------------------------------------------
UPDATE design d SET name = v.name::jsonb
FROM (VALUES
    ('logo-black',       '{"fr":"NOT CLASSIC — noir","en":"NOT CLASSIC — black"}'),
    ('logo-white',       '{"fr":"NOT CLASSIC — blanc","en":"NOT CLASSIC — white"}'),
    ('slogan-white',     '{"fr":"Think different — blanc","en":"Think different — white"}'),
    ('slogan-black',     '{"fr":"Think different — noir","en":"Think different — black"}'),
    ('symbol-red',       '{"fr":"Symbole","en":"Symbol"}'),
    ('not-for-everyone', '{"fr":"Not For Everyone","en":"Not For Everyone"}'),
    ('mindset',          '{"fr":"Mindset","en":"Mindset"}')
) AS v(file, name)
WHERE d.file_url = '/demo/studio/designs/' || v.file || '.png';

UPDATE product p SET composition = jsonb_build_object('fr', v.fr, 'en', v.en)
FROM (VALUES
    ('100 % coton piqué', '100% piqué cotton'), ('95 % coton, 5 % élasthanne', '95% cotton, 5% elastane'),
    ('100 % coton biologique', '100% organic cotton'), ('80 % coton, 20 % polyester', '80% cotton, 20% polyester'),
    ('100 % nylon, doublure 100 % polyester', '100% nylon, lining 100% polyester')
) AS v(fr, en)
WHERE p.composition ->> 'fr' = v.fr;

-- Signature identique dans les deux langues
UPDATE mindset_block SET attribution = 'Malick Zan' WHERE attribution = 'Malick, fondateur';

UPDATE mindset_block
SET title = '{"fr":"Tout le monde n''est pas fait pour être classique.","en":"Not everyone is built to be classic."}'
WHERE type = 'HERO' AND title ->> 'fr' = 'Not everyone is built to be classic.';
