package com.notclassic.ordering.application;

import com.notclassic.catalog.application.StockService;
import com.notclassic.catalog.application.StockService.VariantSnapshot;
import com.notclassic.events.application.TicketingService;
import com.notclassic.events.application.TicketingService.TierSnapshot;
import com.notclassic.ordering.api.dto.OrderDtos.LineRequest;
import com.notclassic.ordering.domain.OrderItem;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.CurrencyConverter;
import com.notclassic.shared.domain.Money;
import com.notclassic.studio.application.CustomizationService;
import com.notclassic.studio.application.CustomizationService.OrderSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.Optional;

/**
 * Prix et disponibilité d'une ligne de panier, toujours recalculés côté serveur à partir des modules propriétaires
 * (catalogue, Studio, billetterie). Deux usages : devis (lecture seule, problème signalé par ligne) et commande
 * (réservation effective ; le moindre problème annule toute la commande).
 */
@Component
@RequiredArgsConstructor
class LinePricer {

    static final int MAX_CREATION_QUANTITY = 10;

    private final StockService stock;
    private final CustomizationService studio;
    private final TicketingService ticketing;

    /** Ligne évaluée : issue non nulle = non commandable en l'état. */
    record Priced(OrderItem.Kind kind, String name, String detail, String imageUrl, String productSlug, Money unitPrice,
                  int quantity, String issue, Integer maxQuantity) {

        Money total() {
            return unitPrice.times(quantity);
        }
    }

    static OrderItem.Kind kindOf(LineRequest line) {
        if (line.ticketTierId() != null && line.customizationId() == null) {
            return OrderItem.Kind.TICKET;
        }
        if (line.customizationId() != null && line.variantId() == null && line.ticketTierId() == null) {
            return OrderItem.Kind.CUSTOMIZATION;
        }
        if (line.variantId() != null && line.customizationId() == null) {
            return OrderItem.Kind.PRODUCT;
        }
        throw ApiException.unprocessable("order.invalid-line",
                "Each line must reference a product variant, a creation or a ticket category.");
    }

    // ---------- Devis (sans réservation) ----------

    Priced quote(LineRequest line, CurrencyCode currency, CurrencyConverter fx, Locale locale) {
        return switch (kindOf(line)) {
            case PRODUCT -> stock.describe(line.variantId(), locale)
                    .map(v -> productLine(v, line.quantity(), currency, fx, productIssue(v, line.quantity())))
                    .orElseGet(() -> unknown(OrderItem.Kind.PRODUCT, line.quantity(), currency));
            case CUSTOMIZATION -> studio.describeForOrder(line.customizationId(), locale)
                    .map(c -> creationLine(c, line.quantity(), currency, fx, locale,
                            !c.orderable() ? "SIZE_REQUIRED" : line.quantity() > MAX_CREATION_QUANTITY ? "MAX_QUANTITY" : null))
                    .orElseGet(() -> unknown(OrderItem.Kind.CUSTOMIZATION, line.quantity(), currency));
            case TICKET -> ticketing.describe(line.ticketTierId(), locale)
                    .map(t -> quoteTicket(t, line, currency, fx, locale))
                    .orElseGet(() -> unknown(OrderItem.Kind.TICKET, line.quantity(), currency));
        };
    }

    private Priced quoteTicket(TierSnapshot t, LineRequest line, CurrencyCode currency, CurrencyConverter fx, Locale locale) {
        int qty = line.quantity();
        Optional<VariantSnapshot> item = Optional.empty();
        String issue = !t.onSale() ? "NOT_ON_SALE"
                : qty > t.maxPerOrder() ? "MAX_PER_ORDER"
                : qty > t.remaining() ? "INSUFFICIENT_TICKETS" : null;
        if (t.includedProductId() == null) {
            if (line.variantId() != null && issue == null) {
                issue = "INVALID_VARIANT";
            }
        } else if (line.variantId() == null) {
            issue = issue == null ? "VARIANT_REQUIRED" : issue;
        } else {
            item = stock.describe(line.variantId(), locale).filter(v -> v.productId().equals(t.includedProductId()));
            if (issue == null) {
                issue = item.isPresent() ? productIssue(item.get(), qty) : "INVALID_VARIANT"; // map(): null = disponible
            }
        }
        Integer max = Math.min(t.maxPerOrder(), t.remaining());
        return ticketLine(t, item.orElse(null), qty, currency, fx, issue, max, locale);
    }

    // ---------- Commande (réservation) ----------

    /** Réserve stock / places et retourne la ligne de commande figée. Toute indisponibilité lève une ApiException. */
    OrderItem reserve(LineRequest line, CurrencyCode currency, CurrencyConverter fx, Locale locale) {
        int qty = line.quantity();
        return switch (kindOf(line)) {
            case PRODUCT -> {
                VariantSnapshot v = stock.reserve(line.variantId(), qty, locale);
                yield OrderItem.product(v.variantId(), v.productName(), v.sku(), v.sizeLabel(), v.colorName(), qty,
                        fx.convert(v.unitPrice(), currency), v.imageUrl());
            }
            case CUSTOMIZATION -> {
                if (qty > MAX_CREATION_QUANTITY) {
                    throw ApiException.unprocessable("order.max-quantity", "At most " + MAX_CREATION_QUANTITY + " copies of a creation.");
                }
                OrderSnapshot c = studio.lockForOrder(line.customizationId(), locale);
                yield OrderItem.customization(c.id(), creationName(c, locale), c.sizeLabel(), c.colorName(), qty,
                        fx.convert(c.price(), currency), c.previewUrl());
            }
            case TICKET -> {
                TierSnapshot t = ticketing.reserve(line.ticketTierId(), qty, locale);
                VariantSnapshot item = null;
                if (t.includedProductId() != null) {
                    if (line.variantId() == null) {
                        throw ApiException.unprocessable("order.variant-required", "Choose the size of the item included in " + t.tierName() + ".");
                    }
                    item = stock.describe(line.variantId(), locale)
                            .filter(v -> v.productId().equals(t.includedProductId()))
                            .orElseThrow(() -> ApiException.unprocessable("order.invalid-variant", "This size does not belong to the included item."));
                    item = stock.reserve(item.variantId(), qty, locale);
                } else if (line.variantId() != null) {
                    throw ApiException.unprocessable("order.invalid-variant", t.tierName() + " does not include an item.");
                }
                yield OrderItem.ticket(t.tierId(), item == null ? null : item.variantId(), ticketName(t),
                        item == null ? null : item.sku(), item == null ? null : item.sizeLabel(),
                        item == null ? null : item.colorName(), qty, fx.convert(t.price(), currency),
                        item != null && item.imageUrl() != null ? item.imageUrl() : t.coverImageUrl());
            }
        };
    }

    // ---------- Construction ----------

    private static String productIssue(VariantSnapshot v, int qty) {
        if (!v.purchasable()) {
            return "UNAVAILABLE";
        }
        if (v.available() == 0) {
            return "SOLD_OUT";
        }
        return qty > v.available() ? "INSUFFICIENT_STOCK" : null;
    }

    private static Priced productLine(VariantSnapshot v, int qty, CurrencyCode currency, CurrencyConverter fx, String issue) {
        return new Priced(OrderItem.Kind.PRODUCT, v.productName(), v.colorName() + " · " + v.sizeLabel(), v.imageUrl(),
                v.productSlug(), fx.convert(v.unitPrice(), currency), qty, issue, v.available());
    }

    private static Priced creationLine(OrderSnapshot c, int qty, CurrencyCode currency, CurrencyConverter fx, Locale locale,
                                       String issue) {
        return new Priced(OrderItem.Kind.CUSTOMIZATION, creationName(c, locale),
                c.colorName() + (c.sizeLabel() == null ? "" : " · " + c.sizeLabel()), c.previewUrl(), null,
                fx.convert(c.price(), currency), qty, issue, MAX_CREATION_QUANTITY);
    }

    private static Priced ticketLine(TierSnapshot t, VariantSnapshot item, int qty, CurrencyCode currency,
                                     CurrencyConverter fx, String issue, Integer max, Locale locale) {
        String date = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
                .withZone(ZoneId.of("Africa/Ouagadougou")).format(t.startsAt());
        String detail = item == null ? date : date + " · + " + item.productName() + " · " + item.sizeLabel();
        return new Priced(OrderItem.Kind.TICKET, ticketName(t), detail,
                item != null && item.imageUrl() != null ? item.imageUrl() : t.coverImageUrl(), t.eventSlug(),
                fx.convert(t.price(), currency), qty, issue, max);
    }

    private static Priced unknown(OrderItem.Kind kind, int qty, CurrencyCode currency) {
        return new Priced(kind, "—", null, null, null, Money.zero(currency), qty, "UNKNOWN", 0);
    }

    private static String creationName(OrderSnapshot c, Locale locale) {
        return (Locale.ENGLISH.getLanguage().equals(locale.getLanguage()) ? "Custom " : "Création ") + c.garmentName();
    }

    private static String ticketName(TierSnapshot t) {
        return t.eventTitle() + " — " + t.tierName();
    }
}
