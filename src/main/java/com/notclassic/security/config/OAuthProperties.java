package com.notclassic.security.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connexion rapide Google / Apple ({@code notclassic.oauth.*}). Un fournisseur sans identifiant est désactivé.
 * Flux « ID token » : le navigateur obtient un jeton d'identité signé, le serveur le vérifie avec les clés publiques
 * du fournisseur ; aucun secret client n'est nécessaire côté serveur.
 */
@ConfigurationProperties(prefix = "notclassic.oauth")
public record OAuthProperties(String googleClientId, String appleClientId, String appleRedirectUri) {

    public boolean googleEnabled() {
        return googleClientId != null && !googleClientId.isBlank();
    }

    public boolean appleEnabled() {
        return appleClientId != null && !appleClientId.isBlank();
    }
}
