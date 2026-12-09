package com.notclassic.shipping.application;

import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.api.MoneyDto;
import com.notclassic.shipping.api.ShippingAdminController.MethodRequest;
import com.notclassic.shipping.api.ShippingAdminController.MethodResponse;
import com.notclassic.shipping.api.ShippingAdminController.ZoneRequest;
import com.notclassic.shipping.api.ShippingAdminController.ZoneResponse;
import com.notclassic.shipping.domain.ShippingMethod;
import com.notclassic.shipping.domain.ShippingZone;
import com.notclassic.shipping.infrastructure.ShippingMethodRepository;
import com.notclassic.shipping.infrastructure.ShippingZoneRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class ShippingAdminService {

    private final ShippingZoneRepository zones;
    private final ShippingMethodRepository methods;

    @Transactional(readOnly = true)
    public List<ZoneResponse> zones() {
        return zones.findAllByOrderByPositionAscIdAsc().stream().map(ShippingAdminService::toResponse).toList();
    }

    public ZoneResponse createZone(ZoneRequest req) {
        if (zones.existsByCode(req.code())) {
            throw ApiException.conflict("shipping.zone-code-taken", "Another zone already uses this code.");
        }
        ShippingZone zone = new ShippingZone();
        apply(zone, req);
        return toResponse(zones.save(zone));
    }

    public ZoneResponse updateZone(Long id, ZoneRequest req) {
        ShippingZone zone = loadZone(id);
        if (zones.existsByCodeAndIdNot(req.code(), id)) {
            throw ApiException.conflict("shipping.zone-code-taken", "Another zone already uses this code.");
        }
        apply(zone, req);
        return toResponse(zone);
    }

    /** Refusée si un mode de la zone a servi à une commande : la désactiver à la place. */
    public void deleteZone(Long id) {
        try {
            zones.delete(loadZone(id));
            zones.flush();
        } catch (DataIntegrityViolationException e) {
            throw inUse();
        }
    }

    public ZoneResponse createMethod(MethodRequest req) {
        ShippingZone zone = loadZone(req.zoneId());
        requireUniqueCode(zone, req.code(), null);
        ShippingMethod m = new ShippingMethod();
        apply(m, req);
        zone.addMethod(m);
        zones.flush();
        return toResponse(zone);
    }

    public ZoneResponse updateMethod(Long id, MethodRequest req) {
        ShippingMethod m = loadMethod(id);
        if (!m.getZone().getId().equals(req.zoneId())) {
            throw ApiException.unprocessable("shipping.zone-change", "A delivery method cannot move to another zone.");
        }
        requireUniqueCode(m.getZone(), req.code(), id);
        apply(m, req);
        return toResponse(m.getZone());
    }

    public ZoneResponse deleteMethod(Long id) {
        ShippingMethod m = loadMethod(id);
        ShippingZone zone = m.getZone();
        try {
            zone.getMethods().remove(m);
            zones.flush();
        } catch (DataIntegrityViolationException e) {
            throw inUse();
        }
        return toResponse(zone);
    }

    private static void requireUniqueCode(ShippingZone zone, String code, Long exceptId) {
        boolean taken = zone.getMethods().stream().anyMatch(o -> o.getCode().equals(code) && !o.getId().equals(exceptId));
        if (taken) {
            throw ApiException.conflict("shipping.method-code-taken", "This zone already has a method with this code.");
        }
    }

    private static void apply(ShippingZone zone, ZoneRequest req) {
        zone.setCode(req.code());
        zone.setName(req.name());
        zone.setCountryCodes(new ArrayList<>(req.countryCodes() == null ? List.of() : req.countryCodes()));
        zone.setCities(new ArrayList<>(req.cities() == null ? List.of() : req.cities().stream().map(String::trim).toList()));
        zone.setPosition(req.position() == null ? 0 : req.position());
        zone.setActive(req.active() == null || req.active());
    }

    private static void apply(ShippingMethod m, MethodRequest req) {
        if (req.maxDays() < req.minDays()) {
            throw ApiException.unprocessable("shipping.invalid-days", "Maximum delay must be at least the minimum delay.");
        }
        m.setCode(req.code());
        m.setName(req.name());
        m.setFeeMinor(req.fee());
        m.setFreeAboveMinor(req.freeAbove());
        m.setCurrency(req.currency() == null ? "XOF" : req.currency());
        m.setMinDays(req.minDays());
        m.setMaxDays(req.maxDays());
        m.setCashOnDelivery(req.cashOnDelivery());
        m.setPosition(req.position() == null ? 0 : req.position());
        m.setActive(req.active() == null || req.active());
    }

    private ShippingZone loadZone(Long id) {
        return zones.findById(id).orElseThrow(() -> ApiException.notFound("shipping.zone-not-found", "Shipping zone not found."));
    }

    private ShippingMethod loadMethod(Long id) {
        return methods.findById(id).orElseThrow(() -> ApiException.notFound("shipping.method-not-found", "Shipping method not found."));
    }

    private static ApiException inUse() {
        return ApiException.conflict("shipping.in-use", "Orders use this delivery option: deactivate it instead.");
    }

    private static ZoneResponse toResponse(ShippingZone z) {
        return new ZoneResponse(z.getId(), z.getCode(), z.getName(), List.copyOf(z.getCountryCodes()), List.copyOf(z.getCities()),
                z.getPosition(), z.isActive(), z.getMethods().stream().map(m -> new MethodResponse(m.getId(), z.getId(),
                        m.getCode(), m.getName(), MoneyDto.from(m.fee()), MoneyDto.from(m.freeAbove()), m.getMinDays(),
                        m.getMaxDays(), m.isCashOnDelivery(), m.getPosition(), m.isActive())).toList());
    }
}
