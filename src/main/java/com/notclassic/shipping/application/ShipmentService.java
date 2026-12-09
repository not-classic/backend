package com.notclassic.shipping.application;

import com.notclassic.shipping.domain.Shipment;
import com.notclassic.shipping.infrastructure.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/** API publique des expéditions pour la commande (EF-39). */
@Service
@RequiredArgsConstructor
@Transactional
public class ShipmentService {

    private final ShipmentRepository shipments;

    public record ShipmentInfo(String carrier, String trackingNumber, String trackingUrl, String status,
                               Instant shippedAt, Instant deliveredAt) {
    }

    @Transactional(readOnly = true)
    public Optional<ShipmentInfo> find(Long orderId) {
        return shipments.findByOrderId(orderId).map(ShipmentService::info);
    }

    public ShipmentInfo update(Long orderId, String carrier, String trackingNumber, String trackingUrl) {
        Shipment s = getOrCreate(orderId);
        s.setCarrier(blankToNull(carrier));
        s.setTrackingNumber(blankToNull(trackingNumber));
        s.setTrackingUrl(blankToNull(trackingUrl));
        return info(s);
    }

    public void markShipped(Long orderId, Instant at) {
        Shipment s = getOrCreate(orderId);
        s.setStatus(Shipment.Status.SHIPPED);
        s.setShippedAt(at);
    }

    public void markDelivered(Long orderId, Instant at) {
        Shipment s = getOrCreate(orderId);
        if (s.getShippedAt() == null) {
            s.setShippedAt(at);
        }
        s.setStatus(Shipment.Status.DELIVERED);
        s.setDeliveredAt(at);
    }

    private Shipment getOrCreate(Long orderId) {
        return shipments.findByOrderId(orderId).orElseGet(() -> shipments.save(new Shipment(orderId)));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ShipmentInfo info(Shipment s) {
        return new ShipmentInfo(s.getCarrier(), s.getTrackingNumber(), s.getTrackingUrl(), s.getStatus().name(),
                s.getShippedAt(), s.getDeliveredAt());
    }
}
