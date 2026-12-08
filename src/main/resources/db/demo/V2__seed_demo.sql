-- =====================================================================================
-- NOT CLASSIC — V2 : données de DÉMO (profil dev UNIQUEMENT : db/demo n'est chargé que par application-dev.yml)
-- Visuels servis par le front (FRONTEND/public/demo, FRONTEND/public/brand).
-- Compte admin de dev : admin@notclassic.local / NotClassic-Admin-2026  (BCrypt 12) — jamais en prod.
-- =====================================================================================

INSERT INTO app_user (email, password_hash, first_name, last_name, role, locale) VALUES
    ('admin@notclassic.local', '$2a$12$YyoV8oiR56jblKKgvC1N3.cGTIDLA5ArVd8fi9g.JQpRo3YS9KpBO', 'Malick', 'Admin', 'ADMIN', 'fr');

-- Référentiels -------------------------------------------------------------------------
INSERT INTO category (slug, name, position) VALUES
    ('t-shirts',       '{"fr":"T-shirts","en":"T-shirts"}', 10),
    ('polos',          '{"fr":"Polos","en":"Polos"}', 20),
    ('hoodies-sweats', '{"fr":"Hoodies & sweats","en":"Hoodies & sweatshirts"}', 30),
    ('vestes',         '{"fr":"Vestes","en":"Jackets"}', 40);

INSERT INTO color (code, name, hex_code) VALUES
    ('BLACK',      '{"fr":"Noir","en":"Black"}',                    '#111111'),
    ('WHITE',      '{"fr":"Blanc","en":"White"}',                   '#F5F5F2'),
    ('OLIVE',      '{"fr":"Olive","en":"Olive"}',                   '#5B5B3C'),
    ('RED',        '{"fr":"Rouge","en":"Red"}',                     '#E30613'),
    ('GREY',       '{"fr":"Gris","en":"Grey"}',                     '#777777'),
    ('BLACK_CAMO', '{"fr":"Noir camouflage","en":"Black camo"}',   '#2B2B2B');

INSERT INTO size (label, sort_order) VALUES
    ('XS', 10), ('S', 20), ('M', 30), ('L', 40), ('XL', 50), ('XXL', 60);

INSERT INTO garment_type (code, name, custom_base_price_minor, customizable, position) VALUES
    ('TSHIRT', '{"fr":"T-shirt","en":"T-shirt"}',         12000, true,  10),
    ('POLO',   '{"fr":"Polo","en":"Polo"}',               15000, true,  20),
    ('HOODIE', '{"fr":"Hoodie","en":"Hoodie"}',           25000, true,  30),
    ('JACKET', '{"fr":"Veste","en":"Jacket"}',            35000, false, 40);

INSERT INTO garment_type_color (garment_type_id, color_id)
SELECT g.id, c.id FROM garment_type g CROSS JOIN color c
WHERE (g.code IN ('TSHIRT', 'POLO', 'HOODIE') AND c.code IN ('BLACK', 'WHITE', 'RED', 'GREY'))
   OR (g.code = 'POLO' AND c.code = 'OLIVE')
   OR (g.code = 'JACKET' AND c.code = 'BLACK');

-- Guides des tailles (cm) : largeur poitrine à plat × longueur dos
INSERT INTO size_guide (garment_type_id, measurements, note)
SELECT g.id, m.measurements::jsonb, m.note::jsonb
FROM garment_type g JOIN (VALUES
    ('TSHIRT', '{"unit":"cm","columns":[{"key":"chest","label":{"fr":"Largeur poitrine","en":"Chest width"}},{"key":"length","label":{"fr":"Longueur","en":"Length"}}],"rows":[{"size":"XS","values":{"chest":49,"length":68}},{"size":"S","values":{"chest":52,"length":70}},{"size":"M","values":{"chest":55,"length":72}},{"size":"L","values":{"chest":58,"length":74}},{"size":"XL","values":{"chest":61,"length":76}},{"size":"XXL","values":{"chest":64,"length":78}}]}',
               '{"fr":"Coupe ample. Prends ta taille habituelle.","en":"Relaxed fit. Take your usual size."}'),
    ('POLO',   '{"unit":"cm","columns":[{"key":"chest","label":{"fr":"Largeur poitrine","en":"Chest width"}},{"key":"length","label":{"fr":"Longueur","en":"Length"}}],"rows":[{"size":"S","values":{"chest":50,"length":69}},{"size":"M","values":{"chest":53,"length":71}},{"size":"L","values":{"chest":56,"length":73}},{"size":"XL","values":{"chest":59,"length":75}},{"size":"XXL","values":{"chest":62,"length":77}}]}',
               '{"fr":"Coupe droite, ajustée aux épaules.","en":"Straight fit, tailored at the shoulders."}'),
    ('HOODIE', '{"unit":"cm","columns":[{"key":"chest","label":{"fr":"Largeur poitrine","en":"Chest width"}},{"key":"length","label":{"fr":"Longueur","en":"Length"}},{"key":"sleeve","label":{"fr":"Manche","en":"Sleeve"}}],"rows":[{"size":"S","values":{"chest":58,"length":68,"sleeve":60}},{"size":"M","values":{"chest":61,"length":70,"sleeve":61}},{"size":"L","values":{"chest":64,"length":72,"sleeve":62}},{"size":"XL","values":{"chest":67,"length":74,"sleeve":63}}]}',
               '{"fr":"Coupe oversize : prends une taille en dessous pour un tombé ajusté.","en":"Oversized fit: size down for a closer fit."}'),
    ('JACKET', '{"unit":"cm","columns":[{"key":"chest","label":{"fr":"Largeur poitrine","en":"Chest width"}},{"key":"length","label":{"fr":"Longueur","en":"Length"}}],"rows":[{"size":"M","values":{"chest":60,"length":70}},{"size":"L","values":{"chest":63,"length":72}},{"size":"XL","values":{"chest":66,"length":74}}]}',
               NULL)
) AS m(code, measurements, note) ON m.code = g.code;

-- Collections ---------------------------------------------------------------------------
INSERT INTO collection (slug, name, description, type, launch_date, end_date, featured, cover_media_url, position) VALUES
    ('mindset-drop-01', '{"fr":"Mindset Drop 01","en":"Mindset Drop 01"}',
     '{"fr":"La première capsule. Des basiques qui ne le sont pas.","en":"The first capsule. Basics that are anything but basic."}',
     'STANDARD', '2026-11-15', NULL, true, '/demo/collection-mindset-drop-01.webp', 10),
    ('not-for-everyone', '{"fr":"Not For Everyone","en":"Not For Everyone"}',
     '{"fr":"Édition limitée. Numérotée. Quand c''est fini, c''est fini.","en":"Limited edition. Numbered. When it''s gone, it''s gone."}',
     'LIMITED_EDITION', '2026-12-01', '2027-01-31', true, '/demo/collection-not-for-everyone.webp', 20),
    ('ouaga-nights', '{"fr":"Ouaga Nights","en":"Ouaga Nights"}',
     '{"fr":"Collection spéciale pensée pour les nuits de Ouagadougou.","en":"A special collection made for Ouagadougou nights."}',
     'SPECIAL', '2026-12-05', NULL, true, '/demo/collection-ouaga-nights.webp', 30);

-- Produits ------------------------------------------------------------------------------
INSERT INTO product (slug, name, description, composition, fabric_details, base_price_minor, status, exclusive,
                     category_id, garment_type_id, published_at)
SELECT p.slug, p.name::jsonb, p.description::jsonb, p.composition, p.fabric::jsonb, p.price, p.status, p.exclusive,
       (SELECT id FROM category WHERE slug = p.category), (SELECT id FROM garment_type WHERE code = p.garment),
       CASE WHEN p.status = 'ACTIVE' THEN now() - (p.age || ' days')::interval END
FROM (VALUES
    ('mindset-polo-blanc', '{"fr":"Mindset Polo — Blanc","en":"Mindset Polo — White"}',
     '{"fr":"Le polo signature. Piqué épais, logo NOT CLASSIC brodé ton sur ton, monogramme sur la manche. Fait pour être remarqué sans le chercher.","en":"The signature polo. Heavy piqué, tone-on-tone embroidered NOT CLASSIC logo, sleeve monogram. Made to be noticed without trying."}',
     '100 % coton piqué', '{"fr":"Piqué 240 g/m², col côtelé, trois boutons nacrés. Lavage à 30 °C, à l''envers.","en":"240 gsm piqué, ribbed collar, three pearl buttons. Wash at 30 °C, inside out."}',
     25000, 'ACTIVE', false, 'polos', 'POLO', 12),
    ('street-polo-olive', '{"fr":"Street Polo — Olive","en":"Street Polo — Olive"}',
     '{"fr":"Le même caractère, une couleur plus discrète. Pour la ville, du matin à la nuit.","en":"Same character, quieter colour. For the city, from morning to night."}',
     '100 % coton piqué', '{"fr":"Piqué 240 g/m², teinture en pièce pour une couleur profonde.","en":"240 gsm piqué, garment-dyed for a deep colour."}',
     25000, 'ACTIVE', false, 'polos', 'POLO', 10),
    ('camo-sleeve-polo', '{"fr":"Camo Sleeve Polo","en":"Camo Sleeve Polo"}',
     '{"fr":"Édition limitée. Corps noir, manches camouflage, col blanc contrasté. Ceux qui savent reconnaîtront.","en":"Limited edition. Black body, camo sleeves, contrast white collar. Those who know will recognise it."}',
     '95 % coton, 5 % élasthanne', '{"fr":"Jersey lourd 260 g/m², manches imprimées, finitions surpiquées.","en":"260 gsm heavy jersey, printed sleeves, top-stitched finish."}',
     35000, 'ACTIVE', true, 'polos', 'POLO', 3),
    ('essential-tee-noir', '{"fr":"Essential Tee — Noir","en":"Essential Tee — Black"}',
     '{"fr":"Le t-shirt de base, sans compromis. Coupe ample, épaules tombantes.","en":"The base tee, no compromise. Relaxed fit, dropped shoulders."}',
     '100 % coton biologique', '{"fr":"Jersey 220 g/m², col côtelé renforcé.","en":"220 gsm jersey, reinforced ribbed collar."}',
     15000, 'ACTIVE', false, 't-shirts', 'TSHIRT', 20),
    ('essential-tee-blanc', '{"fr":"Essential Tee — Blanc","en":"Essential Tee — White"}',
     '{"fr":"Le blanc parfait. Opaque, épais, net.","en":"The perfect white. Opaque, heavy, sharp."}',
     '100 % coton biologique', '{"fr":"Jersey 220 g/m², col côtelé renforcé.","en":"220 gsm jersey, reinforced ribbed collar."}',
     15000, 'ACTIVE', false, 't-shirts', 'TSHIRT', 19),
    ('mindset-hoodie-noir', '{"fr":"Mindset Hoodie — Noir","en":"Mindset Hoodie — Black"}',
     '{"fr":"Molleton gratté, capuche doublée, slogan THINK DIFFERENT. WEAR DIFFERENT. brodé au dos.","en":"Brushed fleece, lined hood, THINK DIFFERENT. WEAR DIFFERENT. embroidered on the back."}',
     '80 % coton, 20 % polyester', '{"fr":"Molleton 380 g/m², poche kangourou, bord-côtes épais.","en":"380 gsm fleece, kangaroo pocket, heavy ribbing."}',
     35000, 'ACTIVE', true, 'hoodies-sweats', 'HOODIE', 6),
    ('coach-jacket-not-for-everyone', '{"fr":"Coach Jacket — Not For Everyone","en":"Coach Jacket — Not For Everyone"}',
     '{"fr":"Veste coach nylon, doublure filet, NOT FOR EVERYONE imprimé dans le dos. Série limitée.","en":"Nylon coach jacket, mesh lining, NOT FOR EVERYONE printed on the back. Limited run."}',
     '100 % nylon, doublure 100 % polyester', '{"fr":"Déperlante, boutons pression, cordon de serrage à l''ourlet.","en":"Water-repellent, snap buttons, drawcord hem."}',
     55000, 'ACTIVE', true, 'vestes', 'JACKET', 2),
    ('prototype-hoodie-rouge', '{"fr":"Prototype Hoodie — Rouge","en":"Prototype Hoodie — Red"}',
     '{"fr":"Brouillon : pièce en cours de développement, non visible en boutique.","en":"Draft: piece in development, not visible in the shop."}',
     '80 % coton, 20 % polyester', NULL,
     38000, 'DRAFT', false, 'hoodies-sweats', 'HOODIE', 0)
) AS p(slug, name, description, composition, fabric, price, status, exclusive, category, garment, age);

-- Variantes : stock par couleur × taille (quelques ruptures et stocks faibles pour la démo)
INSERT INTO product_variant (sku, product_id, color_id, size_id, stock_quantity, low_stock_threshold)
SELECT 'NC-' || g.code || '-' || pr.id || '-' || c.code || '-' || s.label,
       pr.id, c.id, s.id, v.stock, 3
FROM (VALUES
    ('mindset-polo-blanc', 'WHITE', 'S', 8), ('mindset-polo-blanc', 'WHITE', 'M', 14), ('mindset-polo-blanc', 'WHITE', 'L', 12),
    ('mindset-polo-blanc', 'WHITE', 'XL', 6), ('mindset-polo-blanc', 'WHITE', 'XXL', 0),
    ('street-polo-olive', 'OLIVE', 'S', 5), ('street-polo-olive', 'OLIVE', 'M', 9), ('street-polo-olive', 'OLIVE', 'L', 7),
    ('street-polo-olive', 'OLIVE', 'XL', 2),
    ('camo-sleeve-polo', 'BLACK_CAMO', 'M', 2), ('camo-sleeve-polo', 'BLACK_CAMO', 'L', 1), ('camo-sleeve-polo', 'BLACK_CAMO', 'XL', 0),
    ('essential-tee-noir', 'BLACK', 'XS', 10), ('essential-tee-noir', 'BLACK', 'S', 20), ('essential-tee-noir', 'BLACK', 'M', 25),
    ('essential-tee-noir', 'BLACK', 'L', 25), ('essential-tee-noir', 'BLACK', 'XL', 15), ('essential-tee-noir', 'BLACK', 'XXL', 8),
    ('essential-tee-blanc', 'WHITE', 'S', 18), ('essential-tee-blanc', 'WHITE', 'M', 22), ('essential-tee-blanc', 'WHITE', 'L', 0),
    ('essential-tee-blanc', 'WHITE', 'XL', 12),
    ('mindset-hoodie-noir', 'BLACK', 'S', 4), ('mindset-hoodie-noir', 'BLACK', 'M', 10), ('mindset-hoodie-noir', 'BLACK', 'L', 8),
    ('mindset-hoodie-noir', 'BLACK', 'XL', 3),
    ('coach-jacket-not-for-everyone', 'BLACK', 'M', 3), ('coach-jacket-not-for-everyone', 'BLACK', 'L', 2),
    ('coach-jacket-not-for-everyone', 'BLACK', 'XL', 1),
    ('prototype-hoodie-rouge', 'RED', 'M', 0)
) AS v(slug, color, size, stock)
JOIN product pr ON pr.slug = v.slug
JOIN garment_type g ON g.id = pr.garment_type_id
JOIN color c ON c.code = v.color
JOIN size s ON s.label = v.size;

INSERT INTO stock_movement (product_variant_id, delta, reason, note)
SELECT id, stock_quantity, 'INITIAL', 'Stock de démo' FROM product_variant WHERE stock_quantity > 0;

-- Médias --------------------------------------------------------------------------------
INSERT INTO product_media (product_id, url, view, position, alt_text, width, height)
SELECT pr.id, m.url, m.view, m.position, m.alt::jsonb, 896, 1195
FROM (VALUES
    ('mindset-polo-blanc', '/demo/products/mindset-polo-blanc-1.webp', 'FRONT', 0,
     '{"fr":"Mindset Polo blanc porté dans la rue","en":"White Mindset Polo worn in the street"}'),
    ('mindset-polo-blanc', '/demo/products/mindset-polo-blanc-2.webp', 'DETAIL', 1,
     '{"fr":"Détail du logo brodé NOT CLASSIC","en":"Detail of the embroidered NOT CLASSIC logo"}'),
    ('mindset-polo-blanc', '/demo/products/mindset-polo-blanc-3.webp', 'LIFESTYLE', 2,
     '{"fr":"Mindset Polo blanc de nuit, monogramme sur la manche","en":"White Mindset Polo at night, sleeve monogram"}'),
    ('street-polo-olive', '/demo/products/street-polo-olive-1.webp', 'FRONT', 0,
     '{"fr":"Street Polo olive porté en ville","en":"Olive Street Polo worn in the city"}'),
    ('camo-sleeve-polo', '/demo/products/camo-sleeve-polo-1.webp', 'FRONT', 0,
     '{"fr":"Polo noir à manches camouflage, col blanc","en":"Black polo with camo sleeves and white collar"}'),
    ('essential-tee-noir', '/demo/products/essential-tee-noir-1.webp', 'FRONT', 0,
     '{"fr":"Essential Tee noir — visuel à venir","en":"Black Essential Tee — visual coming soon"}'),
    ('essential-tee-blanc', '/demo/products/essential-tee-blanc-1.webp', 'FRONT', 0,
     '{"fr":"Essential Tee blanc — visuel à venir","en":"White Essential Tee — visual coming soon"}'),
    ('mindset-hoodie-noir', '/demo/products/mindset-hoodie-noir-1.webp', 'FRONT', 0,
     '{"fr":"Mindset Hoodie noir — visuel à venir","en":"Black Mindset Hoodie — visual coming soon"}'),
    ('coach-jacket-not-for-everyone', '/demo/products/coach-jacket-not-for-everyone-1.webp', 'FRONT', 0,
     '{"fr":"Coach Jacket — visuel à venir","en":"Coach Jacket — visual coming soon"}')
) AS m(slug, url, view, position, alt)
JOIN product pr ON pr.slug = m.slug;

-- Produits dans les collections ---------------------------------------------------------
INSERT INTO collection_product (collection_id, product_id, position)
SELECT col.id, pr.id, cp.position
FROM (VALUES
    ('mindset-drop-01', 'mindset-polo-blanc', 0), ('mindset-drop-01', 'street-polo-olive', 1),
    ('mindset-drop-01', 'essential-tee-noir', 2), ('mindset-drop-01', 'essential-tee-blanc', 3),
    ('mindset-drop-01', 'mindset-hoodie-noir', 4),
    ('not-for-everyone', 'camo-sleeve-polo', 0), ('not-for-everyone', 'coach-jacket-not-for-everyone', 1),
    ('ouaga-nights', 'mindset-polo-blanc', 0), ('ouaga-nights', 'mindset-hoodie-noir', 1)
) AS cp(collection, product, position)
JOIN collection col ON col.slug = cp.collection
JOIN product pr ON pr.slug = cp.product;

-- Page OUR MINDSET (contenu minimal, enrichi au Sprint 5) --------------------------------
INSERT INTO mindset_block (type, title, body, attribution, position) VALUES
    ('HERO',  '{"fr":"Not everyone is built to be classic.","en":"Not everyone is built to be classic."}',
              '{"fr":"Une mentalité avant d''être une marque.","en":"A mindset before a brand."}', NULL, 10),
    ('QUOTE', NULL, '{"fr":"Ne t''habille pas pour plaire. Habille-toi pour dire qui tu es.","en":"Don''t dress to please. Dress to say who you are."}',
              'Malick, fondateur', 20),
    ('VALUES', '{"fr":"Ce qui nous guide","en":"What drives us"}',
              '{"fr":"Différence. Ambition. Indépendance d''esprit. Exclusivité.","en":"Difference. Ambition. Independence of mind. Exclusivity."}', NULL, 30);
