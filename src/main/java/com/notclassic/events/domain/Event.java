package com.notclassic.events.domain;

import com.notclassic.shared.domain.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Événement organisé par NOT CLASSIC (soirée, lancement, pop-up…), avec sa billetterie. */
@Getter
@Setter
@Entity
@Table(name = "event")
@NoArgsConstructor
public class Event extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 120)
    private String slug;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> title;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> subtitle;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> description;

    @Column(name = "venue_name", nullable = false, length = 160)
    private String venueName;

    @Column(length = 255)
    private String address;

    @Column(nullable = false, length = 120)
    private String city;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode = "BF";

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "cover_image_url")
    private String coverImageUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventStatus status = EventStatus.DRAFT;

    @Column(nullable = false)
    private boolean featured;

    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position, id")
    @Setter(AccessLevel.NONE)
    private List<TicketTier> tiers = new ArrayList<>();

    public boolean isPast(Instant now) {
        return !(endsAt != null ? endsAt : startsAt).isAfter(now);
    }

    public boolean isPublished() {
        return status == EventStatus.PUBLISHED;
    }

    public TicketTier addTier(TicketTier tier) {
        tier.attachTo(this);
        tiers.add(tier);
        return tier;
    }

    public Optional<TicketTier> findTier(Long tierId) {
        return tiers.stream().filter(t -> t.getId() != null && t.getId().equals(tierId)).findFirst();
    }

    public int ticketsSold() {
        return tiers.stream().mapToInt(TicketTier::getSoldQuantity).sum();
    }

    public int capacity() {
        return tiers.stream().filter(TicketTier::isActive).mapToInt(TicketTier::getQuantity).sum();
    }
}
