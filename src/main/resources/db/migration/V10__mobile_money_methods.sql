-- =====================================================================================
-- NOT CLASSIC — V10 : opérateurs Mobile Money proposés, réglables au back-office
-- FedaPay n'encaisse au Burkina Faso que Orange et Moov (docs.fedapay.com/en/payment-methods) :
-- Wave reste désactivé tant que le prestataire ne le propose pas pour le Burkina.
-- =====================================================================================
INSERT INTO site_setting (key, value, description, public) VALUES
    ('payment.mobile-money.methods', 'ORANGE_MONEY,MOOV_MONEY',
     'Opérateurs Mobile Money proposés (ORANGE_MONEY, MOOV_MONEY, WAVE), séparés par des virgules', true);
