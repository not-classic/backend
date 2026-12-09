package com.notclassic.payment.application;

import com.notclassic.payment.domain.Payment;
import com.notclassic.shared.api.ApiException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Choisit le prestataire selon le moyen de paiement (les moyens proposés dépendent déjà du pays de livraison) :
 * Mobile Money → notclassic.payment.mobile-money-provider, carte → notclassic.payment.card-provider.
 */
@Component
public class PaymentGatewayResolver {

    private final Map<String, PaymentGateway> gateways;
    private final PaymentProperties properties;

    public PaymentGatewayResolver(List<PaymentGateway> gateways, PaymentProperties properties) {
        this.gateways = gateways.stream().collect(Collectors.toMap(PaymentGateway::provider, Function.identity()));
        this.properties = properties;
    }

    public PaymentGateway forMethod(Payment.Method method) {
        String provider = switch (method) {
            case ORANGE_MONEY, MOOV_MONEY, WAVE -> properties.mobileMoneyProvider();
            case CARD -> properties.cardProvider();
            case CASH_ON_DELIVERY -> throw new IllegalArgumentException("Cash on delivery has no gateway");
        };
        return byProvider(provider).orElseThrow(() -> ApiException.serviceUnavailable("payment.provider-unavailable",
                "This payment method is temporarily unavailable."));
    }

    public Optional<PaymentGateway> byProvider(String provider) {
        return Optional.ofNullable(gateways.get(provider));
    }
}
