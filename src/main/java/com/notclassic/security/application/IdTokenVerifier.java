package com.notclassic.security.application;

import com.notclassic.security.domain.UserIdentity.Provider;

/** Vérifie un jeton d'identité émis par Google ou Apple et en extrait l'identité. */
public interface IdTokenVerifier {

    VerifiedIdentity verify(Provider provider, String idToken, String nonce);

    record VerifiedIdentity(String subject, String email, boolean emailVerified, String givenName, String familyName) {
    }

    /** Jeton invalide, expiré, d'une autre application ou fournisseur non configuré. */
    class InvalidIdTokenException extends RuntimeException {
        public InvalidIdTokenException(String message) {
            super(message);
        }
    }
}
