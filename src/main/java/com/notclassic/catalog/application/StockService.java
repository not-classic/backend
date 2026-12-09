package com.notclassic.catalog.application;

import com.notclassic.catalog.domain.ProductStatus;
import com.notclassic.catalog.domain.ProductVariant;
import com.notclassic.catalog.domain.StockMovement;
import com.notclassic.catalog.domain.StockReason;
import com.notclassic.catalog.infrastructure.ProductVariantRepository;
import com.notclassic.catalog.infrastructure.StockMovementRepository;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.domain.LocalizedText;
import com.notclassic.shared.domain.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

/**
 * API publique du catalogue pour la commande (RG-05) : description des variantes au prix courant,
 * réservation du stock à la création, sortie définitive au paiement, libération à l'expiration / annulation.
 * Chaque mouvement définitif est journalisé dans stock_movement.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class StockService {

    private final ProductVariantRepository variants;
    private final StockMovementRepository movements;

    /** Instantané d'une variante (RG-07) ; purchasable = produit en ligne, variante active. */
    public record VariantSnapshot(Long variantId, Long productId, String productSlug, String productName, String sku,
                                  String colorName, String sizeLabel, String imageUrl, Money unitPrice,
                                  int available, boolean purchasable) {
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRED)
    public Optional<VariantSnapshot> describe(Long variantId, Locale locale) {
        return variants.findById(variantId).map(v -> snapshot(v, locale));
    }

    /** Réserve {@code quantity} unités ; 409 si le stock disponible ne suffit plus. */
    public VariantSnapshot reserve(Long variantId, int quantity, Locale locale) {
        ProductVariant v = lock(variantId);
        VariantSnapshot snapshot = snapshot(v, locale);
        if (!snapshot.purchasable()) {
            throw ApiException.conflict("stock.unavailable", snapshot.productName() + " is no longer available.");
        }
        try {
            v.reserve(quantity);
        } catch (IllegalStateException e) {
            throw ApiException.conflict("stock.insufficient",
                    "Only " + v.availableQuantity() + " left for " + snapshot.productName() + " (" + v.getSize().getLabel() + ").");
        }
        return snapshot;
    }

    public void release(Long variantId, int quantity, Long orderId) {
        lock(variantId).release(quantity);
    }

    /** Paiement confirmé (ou commande confirmée à la livraison) : la réservation devient une vente. */
    public void commit(Long variantId, int quantity, Long orderId) {
        ProductVariant v = lock(variantId);
        v.commitReservation(quantity);
        movements.save(new StockMovement(v, -quantity, StockReason.SALE, orderId, null, null));
    }

    /** Remboursement d'un article standard : réintégration au stock (RG-05). */
    public void restock(Long variantId, int quantity, Long orderId, Long adminId) {
        ProductVariant v = lock(variantId);
        v.adjustStockTo(v.getStockQuantity() + quantity);
        movements.save(new StockMovement(v, quantity, StockReason.RETURN, orderId, adminId, "Refund"));
    }

    private ProductVariant lock(Long variantId) {
        return variants.findForUpdate(variantId)
                .orElseThrow(() -> ApiException.unprocessable("stock.unknown-variant", "Unknown product variant " + variantId + "."));
    }

    private static VariantSnapshot snapshot(ProductVariant v, Locale locale) {
        var p = v.getProduct();
        return new VariantSnapshot(v.getId(), p.getId(), p.getSlug(), LocalizedText.resolve(p.getName(), locale), v.getSku(),
                LocalizedText.resolve(v.getColor().getName(), locale), v.getSize().getLabel(),
                p.primaryImage().map(m -> m.getUrl()).orElse(null), v.effectivePrice(), v.availableQuantity(),
                p.getStatus() == ProductStatus.ACTIVE && v.isActive());
    }
}
