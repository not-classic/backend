-- =====================================================================================
-- NOT CLASSIC — V7 : checkout, commande, paiement (Sprint 3)
-- Configuration réelle (pas de la démo) : zones et modes de livraison par défaut, modifiables au back-office.
-- =====================================================================================

-- Visuel de la ligne au moment de la commande (RG-07 : instantané ; aperçu Studio, photo produit, visuel événement)
ALTER TABLE order_item ADD COLUMN image_url text;

-- Remplacée par la configuration ci-dessous (la zone de démo V6.1 n'existe qu'en dev)
UPDATE shipping_zone SET active = false WHERE code = 'DEMO-OUAGA';

-- Zones : résolues par position croissante, la plus spécifique d'abord (villes, puis pays, puis reste du monde)
INSERT INTO shipping_zone (code, name, country_codes, cities, position) VALUES
    ('OUAGADOUGOU', '{"fr":"Ouagadougou","en":"Ouagadougou"}', '{BF}', '{Ouagadougou}', 0),
    ('BURKINA',     '{"fr":"Burkina Faso","en":"Burkina Faso"}', '{BF}', '{}', 10),
    ('MONDE',       '{"fr":"International","en":"International"}', '{}', '{}', 100);

INSERT INTO shipping_method (zone_id, code, name, fee_minor, free_above_minor, currency, min_days, max_days,
                             cash_on_delivery, position)
SELECT z.id, m.code, m.name::jsonb, m.fee, m.free_above, m.currency, m.min_days, m.max_days, m.cod, m.position
FROM (VALUES
    ('OUAGADOUGOU', 'COURSIER', '{"fr":"Coursier à domicile","en":"Home courier"}', 1500, 50000, 'XOF', 0, 1, true, 0),
    ('BURKINA', 'TRANSPORT', '{"fr":"Transport en gare routière","en":"Bus station delivery"}', 3000, NULL, 'XOF', 2, 4, false, 0),
    ('MONDE', 'EXPRESS', '{"fr":"Express international","en":"International express"}', 3500, NULL, 'EUR', 5, 10, false, 0)
) AS m(zone, code, name, fee, free_above, currency, min_days, max_days, cod, position)
JOIN shipping_zone z ON z.code = m.zone;

INSERT INTO site_setting (key, value, description, public) VALUES
    ('checkout.xof.countries', 'BF,BJ,CI,GW,ML,NE,SN,TG',
     'Pays facturés en XOF (zone UEMOA) ; les autres en devise internationale au taux fixe', true),
    ('payment.mobile-money.countries', 'BF',
     'Pays où Orange Money / Moov Money sont proposés', true);
