package com.notclassic.ordering.api.dto;

import com.notclassic.shared.api.MoneyDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** DTO du checkout et de la commande. Les prix envoyés par le client ne sont jamais lus : seul le serveur les calcule. */
public final class OrderDtos {

    private OrderDtos() {
    }

    // ---------- Requêtes ----------

    /** Une ligne du panier : variantId seul (produit), customizationId seul (création), ticketTierId (+ variantId de l'article inclus). */
    public record LineRequest(Long variantId, UUID customizationId, Long ticketTierId, @Min(1) @Max(50) int quantity) {
    }

    public record AddressRequest(
            @NotBlank @Size(max = 200) String fullName,
            @NotBlank @Size(max = 255) String line1,
            @Size(max = 255) String line2,
            @NotBlank @Size(max = 120) String city,
            @Size(max = 120) String region,
            @NotBlank @Pattern(regexp = "^[A-Z]{2}$") String country,
            @Size(max = 20) String postalCode) {
    }

    public record QuoteRequest(
            @NotEmpty @Size(max = 30) List<@Valid @NotNull LineRequest> lines,
            @NotBlank @Pattern(regexp = "^[A-Z]{2}$") String country,
            @Size(max = 120) String city,
            Long shippingMethodId,
            @Size(max = 40) String promoCode) {
    }

    /** Billets : ni adresse ni livraison ; le pays fixe la devise et les moyens de paiement. */
    public record TicketQuoteRequest(
            @NotEmpty @Size(max = 30) List<@Valid @NotNull LineRequest> lines,
            @NotBlank @Pattern(regexp = "^[A-Z]{2}$") String country,
            @Size(max = 40) String promoCode) {
    }

    public record TicketOrderRequest(
            @NotEmpty @Size(max = 30) List<@Valid @NotNull LineRequest> lines,
            @NotBlank @Size(max = 200) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = "^\\+?[0-9 ]{8,20}$") String phone,
            @NotBlank @Pattern(regexp = "^[A-Z]{2}$") String country,
            @Size(max = 40) String promoCode,
            @Pattern(regexp = "^(fr|en)$") String locale) {
    }

    public record CreateOrderRequest(
            @NotEmpty @Size(max = 30) List<@Valid @NotNull LineRequest> lines,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = "^\\+?[0-9 ]{8,20}$") String phone,
            @Valid @NotNull AddressRequest address,
            @NotNull Long shippingMethodId,
            @Size(max = 40) String promoCode,
            @Pattern(regexp = "^(fr|en)$") String locale,
            @Size(max = 1000) String notes) {
    }

    // ---------- Réponses ----------

    /** issue : raison pour laquelle la ligne ne peut pas être commandée (SOLD_OUT, INSUFFICIENT_STOCK, UNAVAILABLE…). */
    public record QuoteLine(int index, String kind, String name, String detail, String imageUrl, MoneyDto unitPrice,
                            int quantity, MoneyDto total, boolean available, String issue, Integer maxQuantity) {
    }

    public record ShippingOptionDto(Long id, String code, String name, String zoneName, MoneyDto fee, MoneyDto freeAbove,
                                    boolean free, int minDays, int maxDays, boolean cashOnDelivery) {
    }

    public record PromoDto(String code, boolean valid, String rejection, MoneyDto discount) {
    }

    public record QuoteResponse(String currency, List<QuoteLine> lines, MoneyDto subtotal,
                                List<ShippingOptionDto> shippingOptions, Long shippingMethodId, MoneyDto shippingFee,
                                PromoDto promo, MoneyDto discount, MoneyDto total, List<String> paymentMethods,
                                boolean orderable) {
    }

    /** accessToken : à conserver côté client (commande invité) ; n'est renvoyé qu'une seule fois. */
    public record CreatedOrder(String number, String accessToken, String status, MoneyDto total,
                               Instant reservationExpiresAt, List<String> paymentMethods) {
    }

    public record OrderItemDto(String kind, String name, String sizeLabel, String colorName, int quantity,
                               MoneyDto unitPrice, MoneyDto total, String imageUrl, String productSlug) {
    }

    public record OrderDetailDto(String number, String kind, String status, Instant createdAt, String email, String phone,
                                 Map<String, String> shippingAddress, String shippingMethod, List<OrderItemDto> items,
                                 MoneyDto subtotal, MoneyDto shippingFee, MoneyDto discount, MoneyDto total,
                                 Instant paidAt, Instant reservationExpiresAt, List<String> paymentMethods,
                                 String whatsappUrl,
                                 com.notclassic.ordering.application.OrderService.TransferInstructions transfer) {
    }

    public record OrderSummaryDto(String number, String kind, String status, Instant createdAt, MoneyDto total, int itemCount,
                                  String firstItemImageUrl) {
    }

    // ---------- Back-office ----------

    public record AdminOrderSummary(Long id, String number, String kind, String status, Instant createdAt, String customer,
                                    String email, String city, MoneyDto total, int itemCount) {
    }

    public record ShipmentDto(String carrier, String trackingNumber, String trackingUrl, String status,
                              Instant shippedAt, Instant deliveredAt) {
    }

    public record AdminOrderDetail(Long id, String number, String kind, String status, List<String> nextStates, Instant createdAt,
                                   Instant updatedAt, Long userId, String email, String phone, String locale,
                                   Map<String, String> shippingAddress, String shippingMethod, String promoCode,
                                   List<OrderItemDto> items, MoneyDto subtotal, MoneyDto shippingFee, MoneyDto discount,
                                   MoneyDto total, Instant paidAt, Instant cancelledAt, Instant reservationExpiresAt,
                                   String notes, ShipmentDto shipment) {
    }

    public record StatusChangeRequest(@NotNull String status, @Size(max = 1000) String note) {
    }

    public record ShipmentRequest(@Size(max = 80) String carrier, @Size(max = 120) String trackingNumber,
                                  @Size(max = 2048) @Pattern(regexp = "^(https?://\\S+)?$") String trackingUrl) {
    }
}
