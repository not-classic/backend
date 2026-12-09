package com.notclassic.notification.domain;

import com.notclassic.shared.domain.BaseEntity;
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

import java.time.Instant;

/** Trace d'un e-mail (EF-45) : un par commande et par type, réessayé tant qu'il n'est pas parti. */
@Getter
@Entity
@Table(name = "notification")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification extends BaseEntity {

    public enum Type { ORDER_CREATED, PAYMENT_CONFIRMED, ORDER_SHIPPED, ADMIN_NEW_ORDER, SUPPLIER_ORDER, CONTACT_MESSAGE, TICKETS_ISSUED,
        TICKETS_RESERVED }

    public enum Status { PENDING, SENT, FAILED }

    public static final int MAX_ATTEMPTS = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id")
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Type type;

    @Column(nullable = false, length = 20)
    private String channel = "EMAIL";

    @Column(nullable = false, length = 254)
    private String recipient;

    @Column(length = 255)
    private String subject;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "sent_at")
    private Instant sentAt;

    public Notification(Long orderId, Type type, String recipient) {
        this.orderId = orderId;
        this.type = type;
        this.recipient = recipient;
    }

    public boolean shouldSend() {
        return status != Status.SENT && attempts < MAX_ATTEMPTS;
    }

    public void sent(String subject, Instant at) {
        this.subject = subject;
        this.status = Status.SENT;
        this.sentAt = at;
        this.attempts++;
        this.lastError = null;
    }

    public void failed(String subject, String error) {
        this.subject = subject;
        this.status = Status.FAILED;
        this.attempts++;
        this.lastError = error == null ? "Unknown error" : error.length() > 2000 ? error.substring(0, 2000) : error;
    }
}
