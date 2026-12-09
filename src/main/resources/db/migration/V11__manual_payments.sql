-- =====================================================================================
-- NOT CLASSIC — V11 : paiements validés à la main (aucune API de paiement pour l'instant)
--  * Articles : paiement à la livraison ; l'admin valide « paiement reçu » puis « livrée ».
--  * Billets : réservation (QR de réservation), transfert Mobile Money au numéro de la marque, preuve par
--    WhatsApp, puis l'admin valide le paiement : les billets deviennent valides pour l'entrée.
-- =====================================================================================

-- Transfert Mobile Money manuel (Orange Money / Moov Money vers le numéro de la marque)
ALTER TABLE payment DROP CONSTRAINT chk_payment_method;
ALTER TABLE payment ADD CONSTRAINT chk_payment_method
    CHECK (method IN ('ORANGE_MONEY', 'MOOV_MONEY', 'WAVE', 'CARD', 'CASH_ON_DELIVERY', 'MOBILE_MONEY_TRANSFER'));

-- Billet réservé : QR émis, mais l'entrée n'est possible qu'une fois le paiement validé
ALTER TABLE ticket DROP CONSTRAINT chk_ticket_status;
ALTER TABLE ticket ADD CONSTRAINT chk_ticket_status CHECK (status IN ('RESERVED', 'VALID', 'USED', 'CANCELLED'));

-- E-mail de réservation (QR + instructions de paiement)
ALTER TABLE notification DROP CONSTRAINT chk_notification_type;
ALTER TABLE notification ADD CONSTRAINT chk_notification_type CHECK (type IN ('ORDER_CREATED', 'PAYMENT_CONFIRMED',
    'ORDER_SHIPPED', 'ADMIN_NEW_ORDER', 'SUPPLIER_ORDER', 'CONTACT_MESSAGE', 'TICKETS_ISSUED', 'TICKETS_RESERVED'));

INSERT INTO site_setting (key, value, description, public) VALUES
    ('payment.transfer.number', '+226 64 28 72 23',
     'Numéro Mobile Money qui reçoit les paiements des billets ; la preuve est envoyée par WhatsApp à ce même numéro', true),
    ('tickets.reservation.hours', '48',
     'Délai (heures) pour payer une réservation de billets avant son annulation automatique', false)
ON CONFLICT (key) DO NOTHING;

-- Paiement à la livraison dans tout le Burkina (seul moyen de paiement des articles pour l'instant)
UPDATE site_setting SET value = '' WHERE key = 'checkout.cod.cities';
UPDATE shipping_method SET cash_on_delivery = true
WHERE zone_id IN (SELECT id FROM shipping_zone WHERE code IN ('OUAGADOUGOU', 'BURKINA'));
