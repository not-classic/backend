package com.notclassic.ordering.domain;

/** Deux parcours distincts : articles livrés, ou billets dématérialisés (sans livraison). */
public enum OrderKind {
    MERCHANDISE, TICKETS
}
