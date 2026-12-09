-- =====================================================================================
-- NOT CLASSIC — V9 : FedaPay (Mobile Money Burkina Faso : Orange Money, Moov Money, Wave)
-- La transaction FedaPay est rattachée à la commande via payment (provider = 'fedapay',
-- provider_reference = identifiant de transaction FedaPay, unique).
-- =====================================================================================

-- Wave, proposé par FedaPay au Burkina Faso
ALTER TABLE payment DROP CONSTRAINT chk_payment_method;
ALTER TABLE payment ADD CONSTRAINT chk_payment_method
    CHECK (method IN ('ORANGE_MONEY', 'MOOV_MONEY', 'WAVE', 'CARD', 'CASH_ON_DELIVERY'));

-- Paiement annulé par le client sur la page du prestataire (distinct d'un refus)
ALTER TABLE payment DROP CONSTRAINT chk_payment_status;
ALTER TABLE payment ADD CONSTRAINT chk_payment_status
    CHECK (status IN ('INITIE', 'EN_ATTENTE', 'CONFIRME', 'ECHOUE', 'ANNULE', 'EXPIRE', 'REMBOURSE'));

CREATE INDEX idx_payment_provider_status ON payment (provider, status);
