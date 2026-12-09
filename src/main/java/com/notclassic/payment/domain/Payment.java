package com.notclassic.payment.domain;

import com.notclassic.shared.domain.BaseEntity;
import com.notclassic.shared.domain.CurrencyCode;
import com.notclassic.shared.domain.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * Tentative de paiement d'une commande (RG-06 : plusieurs tentatives, une seule CONFIRME).
 * Aucune donnée de carte : le client paie sur la page hébergée du prestataire (ENF-05).
 */
@Getter
@Entity
@Table(name = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment extends BaseEntity {

    /** MOBILE_MONEY_TRANSFER : transfert vers le numéro de la marque, preuve envoyée par WhatsApp, validé à la main. */
    public enum Method { ORANGE_MONEY, MOOV_MONEY, WAVE, CARD, CASH_ON_DELIVERY, MOBILE_MONEY_TRANSFER }

    public enum Status { INITIE, EN_ATTENTE, CONFIRME, ECHOUE, ANNULE, EXPIRE, REMBOURSE }

    /** Statut exposé aux clients de l'API de paiement : PENDING, PAID, FAILED, CANCELED (ou REFUNDED). */
    public enum PublicStatus { PENDING, PAID, FAILED, CANCELED, REFUNDED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Method method;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(name = "provider_reference", length = 120)
    private String providerReference;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.INITIE;

    @Column(name = "payment_url")
    private String paymentUrl;

    @Column(name = "failure_reason")
    private String failureReason;

    /** Dernière notification du prestataire (JSON), pour l'audit. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload")
    private String rawPayload;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    public Payment(Long orderId, Method method, String provider, Money amount, Instant expiresAt) {
        this.orderId = orderId;
        this.method = method;
        this.provider = provider;
        this.amountMinor = amount.amount();
        this.currency = amount.currency().name();
        this.expiresAt = expiresAt;
    }

    public Money amount() {
        return Money.of(amountMinor, CurrencyCode.valueOf(currency));
    }

    /** Transaction créée chez le prestataire : le client est redirigé vers paymentUrl. */
    public void awaitProvider(String providerReference, String paymentUrl) {
        this.providerReference = providerReference;
        this.paymentUrl = paymentUrl;
        this.status = Status.EN_ATTENTE;
    }

    public boolean isPending() {
        return status == Status.INITIE || status == Status.EN_ATTENTE;
    }

    public void confirm(Instant at, String payload) {
        this.status = Status.CONFIRME;
        this.paidAt = at;
        this.rawPayload = payload;
    }

    public void fail(String reason, String payload) {
        this.status = Status.ECHOUE;
        this.failureReason = reason;
        this.rawPayload = payload;
    }

    /** Le client a annulé sur la page du prestataire. */
    public void cancel(String payload) {
        this.status = Status.ANNULE;
        this.rawPayload = payload;
    }

    public PublicStatus publicStatus() {
        return switch (status) {
            case INITIE, EN_ATTENTE -> PublicStatus.PENDING;
            case CONFIRME -> PublicStatus.PAID;
            case ECHOUE, EXPIRE -> PublicStatus.FAILED;
            case ANNULE -> PublicStatus.CANCELED;
            case REMBOURSE -> PublicStatus.REFUNDED;
        };
    }

    public void expire() {
        this.status = Status.EXPIRE;
    }

    public void refund() {
        this.status = Status.REMBOURSE;
    }

    /** Payé mais la commande n'attendait plus de paiement : à rembourser (signalé au back-office). */
    public void flagForRefund(String reason) {
        this.failureReason = reason;
    }
}
