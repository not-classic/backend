package com.notclassic.events.domain;

import com.notclassic.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.security.SecureRandom;
import java.time.Instant;

/**
 * Billet nominatif : un par place achetée. Identifié par un code lisible (saisi au contrôle) ; le QR code
 * porte ce code signé HMAC, ce qui empêche de fabriquer un billet valide sans la clé du serveur.
 */
@Getter
@Entity
@Table(name = "ticket")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ticket extends BaseEntity {

    /** RESERVED : QR de réservation, l'entrée n'est possible qu'une fois le paiement validé (VALID). */
    public enum Status { RESERVED, VALID, USED, CANCELLED }

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // sans 0/O ni 1/I

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String code;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "order_item_id", nullable = false)
    private Long orderItemId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_tier_id", nullable = false)
    private TicketTier tier;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "holder_name", nullable = false, length = 200)
    private String holderName;

    @Column(name = "holder_email", nullable = false, length = 254)
    private String holderEmail;

    @Column(name = "included_variant_id")
    private Long includedVariantId;

    @Column(name = "included_item")
    private String includedItem;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.VALID;

    @Column(name = "checked_in_at")
    private Instant checkedInAt;

    @Column(name = "checked_in_by")
    private Long checkedInBy;

    public Ticket(Long orderId, Long orderItemId, TicketTier tier, Long userId, String holderName, String holderEmail,
                  Long includedVariantId, String includedItem, Status initialStatus) {
        this.status = initialStatus;
        this.code = newCode();
        this.orderId = orderId;
        this.orderItemId = orderItemId;
        this.tier = tier;
        this.event = tier.getEvent();
        this.userId = userId;
        this.holderName = holderName;
        this.holderEmail = holderEmail;
        this.includedVariantId = includedVariantId;
        this.includedItem = includedItem;
    }

    public static String newCode() {
        StringBuilder sb = new StringBuilder("NCT-");
        for (int i = 0; i < 8; i++) {
            if (i == 4) {
                sb.append('-');
            }
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /** Collision de code (rarissime) : nouveau tirage avant insertion. */
    public void recode() {
        this.code = newCode();
    }

    /** Entrée validée au contrôle : un billet ne sert qu'une fois. */
    public void checkIn(Instant at, Long staffId) {
        if (status != Status.VALID) {
            throw new IllegalStateException("Ticket " + code + " is " + status);
        }
        status = Status.USED;
        checkedInAt = at;
        checkedInBy = staffId;
    }

    /** Paiement validé : la réservation devient un billet valable pour l'entrée (même QR code). */
    public void validate() {
        if (status == Status.RESERVED) {
            status = Status.VALID;
        }
    }

    public void cancel() {
        if (status == Status.VALID || status == Status.RESERVED) {
            status = Status.CANCELLED;
        }
    }
}
