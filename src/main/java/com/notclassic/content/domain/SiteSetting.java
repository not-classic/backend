package com.notclassic.content.domain;

import com.notclassic.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Paramètre modifiable en back-office (lien WhatsApp, COD, devises, HOME…). Jamais de valeur métier en dur. */
@Getter
@Setter
@Entity
@Table(name = "site_setting")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SiteSetting extends BaseEntity {

    @Id
    @Column(length = 100)
    @Setter(AccessLevel.NONE)
    private String key;

    @Column(nullable = false)
    private String value;

    private String description;

    @Column(name = "public", nullable = false)
    private boolean publicValue;
}
