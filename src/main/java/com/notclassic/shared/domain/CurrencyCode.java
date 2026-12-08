package com.notclassic.shared.domain;

/** Devises supportées (ENF-10). Le nombre de décimales décrit l'unité mineure. */
public enum CurrencyCode {
    XOF(0),
    EUR(2);

    private final int fractionDigits;

    CurrencyCode(int fractionDigits) {
        this.fractionDigits = fractionDigits;
    }

    public int fractionDigits() {
        return fractionDigits;
    }
}
