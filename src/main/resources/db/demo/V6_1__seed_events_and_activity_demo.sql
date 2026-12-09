-- =====================================================================================
-- NOT CLASSIC — V6.1 : DÉMO (profil dev UNIQUEMENT) — événements OUR EVENTS + 60 jours d'activité
-- But : rendre le tableau de bord démontrable. Données fictives, aléatoires mais reproductibles (setseed),
-- datées relativement à la date d'application de la migration. Jamais chargé en production.
-- =====================================================================================

-- ---------- OUR EVENTS ----------
INSERT INTO event (slug, title, subtitle, description, venue_name, address, city, country_code, starts_at, ends_at,
                   cover_image_url, status, featured) VALUES
    ('not-classic-night-ouaga',
     '{"fr":"NOT CLASSIC Night","en":"NOT CLASSIC Night"}',
     '{"fr":"Ouagadougou — la nuit ne sera pas classique","en":"Ouagadougou — the night won''t be classic"}',
     '{"fr":"Une nuit pour celles et ceux qui refusent d''être comme tout le monde. DJ sets, performances, premier aperçu de la prochaine capsule. Certains billets incluent une pièce NOT CLASSIC à récupérer sur place.","en":"A night for those who refuse to be like everyone else. DJ sets, performances, first look at the next capsule. Some tickets include a NOT CLASSIC piece to collect on site."}',
     'Le Loft', 'Zone du Bois, avenue Kwame Nkrumah', 'Ouagadougou', 'BF',
     date_trunc('day', now()) + interval '21 days 21 hours', date_trunc('day', now()) + interval '22 days 4 hours',
     '/demo/collection-ouaga-nights.webp', 'PUBLISHED', true),
    ('pop-up-bobo-dioulasso',
     '{"fr":"Pop-up Bobo-Dioulasso","en":"Bobo-Dioulasso Pop-up"}',
     '{"fr":"Le Custom Studio en vrai","en":"The Custom Studio, for real"}',
     '{"fr":"Deux jours de pop-up : essayages, impression en direct de tes créations du Custom Studio, rencontres avec la communauté NOT CLASSIC MINDSET.","en":"Two pop-up days: try-ons, live printing of your Custom Studio creations, meet the NOT CLASSIC MINDSET community."}',
     'Espace Siraba', 'Secteur 15', 'Bobo-Dioulasso', 'BF',
     date_trunc('day', now()) + interval '45 days 14 hours', date_trunc('day', now()) + interval '46 days 20 hours',
     '/brand/hero.webp', 'PUBLISHED', false),
    ('lancement-mindset-drop-01',
     '{"fr":"Lancement Mindset Drop 01","en":"Mindset Drop 01 Launch"}',
     '{"fr":"Là où tout a commencé","en":"Where it all started"}',
     '{"fr":"La soirée de lancement de la première capsule. Complet.","en":"The launch night of the first capsule. Sold out."}',
     'Institut Français', 'Avenue de la Nation', 'Ouagadougou', 'BF',
     date_trunc('day', now()) - interval '25 days' + interval '20 hours', date_trunc('day', now()) - interval '25 days' + interval '23 hours',
     '/demo/collection-mindset-drop-01.webp', 'PUBLISHED', false);

INSERT INTO event_ticket_tier (event_id, name, description, price_minor, quantity, sold_quantity, max_per_order,
                               sales_start, sales_end, included_product_id, position)
SELECT e.id, t.name::jsonb, t.description::jsonb, t.price, t.quantity, t.sold, t.max_per_order,
       CASE WHEN t.sales_in_days IS NULL THEN NULL ELSE now() + (t.sales_in_days || ' days')::interval END,
       NULL, (SELECT id FROM product WHERE slug = t.product), t.position
FROM (VALUES
    ('not-classic-night-ouaga', '{"fr":"Accès","en":"Entry"}', '{"fr":"Entrée de 21 h à la fermeture.","en":"Entry from 9 pm to close."}', 10000, 300, 142, 10, NULL, NULL, 0),
    ('not-classic-night-ouaga', '{"fr":"Accès + Essential Tee","en":"Entry + Essential Tee"}', '{"fr":"L''entrée et ton Essential Tee noir, à récupérer à l''accueil.","en":"Entry and your black Essential Tee, to collect at the door."}', 22000, 120, 87, 6, NULL, 'essential-tee-noir', 1),
    ('not-classic-night-ouaga', '{"fr":"VIP + Camo Sleeve Polo","en":"VIP + Camo Sleeve Polo"}', '{"fr":"Espace VIP, coupe-file et le Camo Sleeve Polo en édition limitée.","en":"VIP area, fast lane and the limited Camo Sleeve Polo."}', 45000, 25, 22, 2, NULL, 'camo-sleeve-polo', 2),
    ('pop-up-bobo-dioulasso', '{"fr":"Entrée + Mindset Polo","en":"Entry + Mindset Polo"}', '{"fr":"Accès au pop-up et ton Mindset Polo blanc imprimé sur place.","en":"Pop-up access and your white Mindset Polo printed on site."}', 30000, 80, 0, 4, 5, 'mindset-polo-blanc', 0),
    ('lancement-mindset-drop-01', '{"fr":"Accès","en":"Entry"}', NULL, 8000, 150, 150, 10, NULL, NULL, 0)
) AS t(slug, name, description, price, quantity, sold, max_per_order, sales_in_days, product, position)
JOIN event e ON e.slug = t.slug;

-- ---------- Activité : clients, commandes, adhésions, créations ----------
SELECT setseed(0.42);

INSERT INTO shipping_zone (code, name, country_codes, cities, position)
VALUES ('DEMO-OUAGA', '{"fr":"Ouagadougou (démo)","en":"Ouagadougou (demo)"}', '{BF}', '{Ouagadougou}', 0);
INSERT INTO shipping_method (zone_id, code, name, fee_minor, min_days, max_days, cash_on_delivery)
SELECT id, 'COURSIER', '{"fr":"Coursier","en":"Courier"}', 1500, 0, 1, true FROM shipping_zone WHERE code = 'DEMO-OUAGA';

-- 28 clients inscrits au fil des 60 derniers jours (comptes sans mot de passe, démo)
INSERT INTO app_user (email, password_hash, first_name, role, created_at, updated_at)
SELECT 'demo.client' || g || '@notclassic.local', NULL,
       (ARRAY['Awa','Issa','Mariam','Boris','Fatim','Hamed','Salif','Aïcha','Rasmané','Inès'])[1 + (g % 10)], 'CUSTOMER',
       now() - (floor(59 * power(random(), 1.3)) || ' days')::interval, now()
FROM generate_series(1, 28) g;

-- 72 commandes, plus nombreuses récemment (croissance), produits et quantités tirés au sort
CREATE TEMP TABLE demo_orders ON COMMIT DROP AS
SELECT g AS n,
       now() - (floor(59 * power(random(), 1.6)) || ' days')::interval - (floor(random() * 600) || ' minutes')::interval AS created_at,
       (SELECT v.id FROM product_variant v JOIN product p ON p.id = v.product_id
         WHERE p.status = 'ACTIVE' AND v.active AND g > 0 ORDER BY random() LIMIT 1) AS variant_id,
       1 + floor(random() * 2)::int AS qty,
       random() AS r,
       CASE WHEN random() < 0.6
            THEN (SELECT id FROM app_user WHERE email LIKE 'demo.client%' AND g > 0 ORDER BY random() LIMIT 1) END AS user_id
FROM generate_series(1, 72) g;

ALTER TABLE demo_orders ADD COLUMN status varchar(30);
UPDATE demo_orders SET status = CASE
    WHEN r < 0.08 THEN 'ANNULEE'
    WHEN r < 0.16 AND created_at > now() - interval '1 day' THEN 'EN_ATTENTE_PAIEMENT'
    WHEN r < 0.16 THEN 'ANNULEE'
    WHEN r < 0.28 THEN 'CONFIRMEE'
    WHEN r < 0.50 THEN 'PAYEE'
    WHEN r < 0.70 THEN 'EXPEDIEE'
    ELSE 'LIVREE' END;

INSERT INTO customer_order (number, user_id, status, access_token_hash, email, phone, shipping_address, shipping_country,
                            shipping_method_id, subtotal_minor, shipping_fee_minor, discount_minor, total_minor,
                            paid_at, cancelled_at, created_at, updated_at)
SELECT 'NC-' || to_char(o.created_at, 'YYYYMMDD') || '-' || upper(substr(md5('demo-order-' || o.n), 1, 4)),
       o.user_id, o.status, encode(sha256(('demo-' || o.n)::bytea), 'hex'),
       'client' || o.n || '@demo.notclassic.local', '+22670' || lpad(o.n::text, 6, '0'),
       '{"fullName":"Client démo","line1":"Ouaga 2000","city":"Ouagadougou","country":"BF"}', 'BF',
       (SELECT id FROM shipping_method WHERE code = 'COURSIER' AND zone_id = (SELECT id FROM shipping_zone WHERE code = 'DEMO-OUAGA')),
       price.unit * o.qty, 1500, 0, price.unit * o.qty + 1500,
       CASE WHEN o.status IN ('PAYEE', 'EXPEDIEE', 'LIVREE') THEN o.created_at + interval '6 minutes' END,
       CASE WHEN o.status = 'ANNULEE' THEN o.created_at + interval '15 minutes' END,
       o.created_at, o.created_at
FROM demo_orders o
CROSS JOIN LATERAL (SELECT coalesce(v.price_override_minor, p.base_price_minor) AS unit
                    FROM product_variant v JOIN product p ON p.id = v.product_id WHERE v.id = o.variant_id) price;

INSERT INTO order_item (order_id, product_variant_id, product_name_snapshot, sku, size_label, color_name, quantity,
                        unit_price_minor, created_at)
SELECT co.id, v.id, p.name->>'fr', v.sku, s.label, c.name->>'fr', o.qty,
       coalesce(v.price_override_minor, p.base_price_minor), o.created_at
FROM demo_orders o
JOIN customer_order co ON co.number = 'NC-' || to_char(o.created_at, 'YYYYMMDD') || '-' || upper(substr(md5('demo-order-' || o.n), 1, 4))
JOIN product_variant v ON v.id = o.variant_id
JOIN product p ON p.id = v.product_id
JOIN size s ON s.id = v.size_id
JOIN color c ON c.id = v.color_id;

-- Clic « JOIN NOT CLASSIC MINDSET » sur ~45 % des commandes payées
INSERT INTO community_join_event (order_id, clicked_at)
SELECT co.id, coalesce(co.paid_at, co.created_at) + interval '10 minutes'
FROM customer_order co
WHERE co.email LIKE '%@demo.notclassic.local' AND co.status IN ('PAYEE', 'EXPEDIEE', 'LIVREE', 'CONFIRMEE')
  AND random() < 0.45;

-- 34 créations du Custom Studio (configurations valides, aperçus générés par scripts/generate_studio_demo.py)
CREATE TEMP TABLE demo_creations ON COMMIT DROP AS
SELECT gen_random_uuid() AS id, g AS n,
       now() - (floor(59 * power(random(), 1.4)) || ' days')::interval - (floor(random() * 900) || ' minutes')::interval AS created_at,
       1 + floor(random() * 6)::int AS cfg,
       random() < 0.4 AS saved
FROM generate_series(1, 34) g;

INSERT INTO customization (id, garment_type_id, color_id, size_id, mannequin, share_token, preview_front_url,
                           preview_back_url, computed_price_minor, saved, created_at, updated_at)
SELECT d.id, g.id, c.id, (SELECT id FROM size WHERE label = 'M'), cfg.mannequin,
       CASE WHEN d.saved THEN 'nc-demo' || lpad(d.n::text, 4, '0') END,
       '/demo/studio/previews/p' || d.cfg || '.png', '/demo/studio/previews/p' || d.cfg || '.png',
       cfg.price, d.saved, d.created_at, d.created_at
FROM demo_creations d
JOIN (VALUES (1, 'TSHIRT', 'BLACK', 'MALE', 15000), (2, 'HOODIE', 'WHITE', 'FEMALE', 28000),
             (3, 'POLO', 'OLIVE', 'MALE', 17000), (4, 'TSHIRT', 'GREY', 'FEMALE', 15000),
             (5, 'HOODIE', 'BLACK', 'MALE', 31000), (6, 'POLO', 'WHITE', 'FEMALE', 17000))
     AS cfg(k, garment, color, mannequin, price) ON cfg.k = d.cfg
JOIN garment_type g ON g.code = cfg.garment
JOIN color c ON c.code = cfg.color;

INSERT INTO design_placement (customization_id, design_id, print_zone_id, scale, offset_x, offset_y, rotation, created_at)
SELECT d.id, ds.id, z.id, 0.85, 0, 0, 0, d.created_at
FROM demo_creations d
JOIN (VALUES (1, 'TSHIRT', 'slogan-white', 'CHEST_CENTER'), (2, 'HOODIE', 'logo-black', 'CHEST_CENTER'),
             (3, 'POLO', 'mindset', 'CHEST_LEFT'), (4, 'TSHIRT', 'symbol-red', 'CHEST_CENTER'),
             (5, 'HOODIE', 'not-for-everyone', 'CHEST_CENTER'), (6, 'POLO', 'symbol-red', 'CHEST_LEFT'))
     AS cfg(k, garment, design, zone) ON cfg.k = d.cfg
JOIN design ds ON ds.file_url = '/demo/studio/designs/' || cfg.design || '.png'
JOIN garment_type g ON g.code = cfg.garment
JOIN print_zone z ON z.garment_type_id = g.id AND z.code = cfg.zone;
