package com.notclassic.shipping.domain;

import com.notclassic.shared.domain.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Zone de livraison : pays (vide = reste du monde) et villes (vide = tout le pays). */
@Getter
@Setter
@Entity
@Table(name = "shipping_zone")
@NoArgsConstructor
public class ShippingZone extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 40)
    private String code;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> name;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "country_codes", nullable = false, columnDefinition = "text[]")
    private List<String> countryCodes = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, columnDefinition = "text[]")
    private List<String> cities = new ArrayList<>();

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "zone", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position, id")
    @Setter(AccessLevel.NONE)
    private List<ShippingMethod> methods = new ArrayList<>();

    /** Couvre l'adresse si le pays (ou « monde ») et la ville (ou « tout le pays ») correspondent, sans casse ni accents. */
    public boolean covers(String countryCode, String city) {
        boolean country = countryCodes.isEmpty() || countryCodes.contains(countryCode);
        String normalized = normalize(city);
        boolean inCity = cities.isEmpty() || cities.stream().anyMatch(c -> normalize(c).equals(normalized));
        return country && inCity;
    }

    public void addMethod(ShippingMethod method) {
        method.attachTo(this);
        methods.add(method);
    }

    public static String normalize(String text) {
        return com.notclassic.shared.domain.Texts.normalizeKey(text);
    }
}
