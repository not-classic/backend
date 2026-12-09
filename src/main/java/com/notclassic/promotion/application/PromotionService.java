package com.notclassic.promotion.application;

import com.notclassic.promotion.domain.PromoCode;
import com.notclassic.promotion.infrastructure.PromoCodeRepository;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.domain.CurrencyConverter;
import com.notclassic.shared.domain.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/** API publique des promotions (RG-09) pour le checkout et la commande. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PromotionService {

    private final PromoCodeRepository codes;
    private final Clock clock;

    /** valid = false : rejection donne la raison (UNKNOWN si le code n'existe pas). */
    public record Evaluation(String code, boolean valid, String rejection, Long promoCodeId, Money discount) {
    }

    public Evaluation evaluate(String rawCode, Money subtotal, CurrencyConverter converter) {
        String code = PromoCode.normalize(rawCode);
        return codes.findByCode(code).map(p -> {
            PromoCode.Rejection rejection = p.check(subtotal, clock.instant(), converter);
            return rejection == null
                    ? new Evaluation(code, true, null, p.getId(), p.discountOn(subtotal, converter))
                    : new Evaluation(code, false, rejection.name(), p.getId(), Money.zero(subtotal.currency()));
        }).orElseGet(() -> new Evaluation(code, false, "UNKNOWN", null, Money.zero(subtotal.currency())));
    }

    /** À la création de commande : un code invalide est refusé (422) plutôt qu'ignoré. */
    public Evaluation require(String rawCode, Money subtotal, CurrencyConverter converter) {
        Evaluation e = evaluate(rawCode, subtotal, converter);
        if (!e.valid()) {
            throw ApiException.unprocessable("promo.invalid", "Promo code " + e.code() + " cannot be applied (" + e.rejection() + ").");
        }
        return e;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordUse(Long promoCodeId) {
        codes.findForUpdate(promoCodeId).ifPresent(PromoCode::recordUse);
    }
}
