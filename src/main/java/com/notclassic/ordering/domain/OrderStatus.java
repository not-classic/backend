package com.notclassic.ordering.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * États de commande (uml/08-etats-commande.mmd) et transitions autorisées.
 * Écart documenté : CONFIRMEE → ANNULEE (commande à la livraison refusée ou injoignable).
 */
public enum OrderStatus {
    EN_ATTENTE_PAIEMENT, PAYEE, CONFIRMEE, EN_PRODUCTION, PRETE, EXPEDIEE, LIVREE, ANNULEE, REMBOURSEE;

    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = Map.of(
            EN_ATTENTE_PAIEMENT, EnumSet.of(PAYEE, CONFIRMEE, ANNULEE),
            PAYEE, EnumSet.of(EN_PRODUCTION, EXPEDIEE, REMBOURSEE),
            CONFIRMEE, EnumSet.of(EN_PRODUCTION, EXPEDIEE, ANNULEE),
            EN_PRODUCTION, EnumSet.of(PRETE),
            PRETE, EnumSet.of(EXPEDIEE),
            EXPEDIEE, EnumSet.of(LIVREE),
            LIVREE, EnumSet.of(REMBOURSEE),
            ANNULEE, EnumSet.noneOf(OrderStatus.class),
            REMBOURSEE, EnumSet.noneOf(OrderStatus.class));

    public boolean canTransitionTo(OrderStatus target) {
        return TRANSITIONS.get(this).contains(target);
    }

    public Set<OrderStatus> nextStates() {
        return Set.copyOf(TRANSITIONS.get(this));
    }

    public boolean isFinal() {
        return TRANSITIONS.get(this).isEmpty();
    }

    /** Commande ferme : stock vendu, production / expédition possibles. */
    public boolean isPlaced() {
        return this != EN_ATTENTE_PAIEMENT && this != ANNULEE;
    }
}
