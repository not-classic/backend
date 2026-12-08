package com.notclassic.shared.api;

import com.notclassic.shared.domain.Money;

/** Représentation API d'un montant : {"amount": 15000, "currency": "XOF"}. */
public record MoneyDto(long amount, String currency) {

    public static MoneyDto from(Money money) {
        return money == null ? null : new MoneyDto(money.amount(), money.currency().name());
    }
}
