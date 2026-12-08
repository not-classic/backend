package com.notclassic.security.domain;

public enum Role {
    ADMIN,
    OPERATOR,
    CUSTOMER;

    /** Autorité Spring Security correspondante (préfixe ROLE_). */
    public String authority() {
        return "ROLE_" + name();
    }
}
