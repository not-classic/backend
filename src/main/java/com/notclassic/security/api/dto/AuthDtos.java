package com.notclassic.security.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** DTO de l'API d'authentification. Aucune entité JPA n'est exposée (décision n° 2). */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 10, max = 128) String password,
            @Size(max = 100) String firstName,
            @Size(max = 100) String lastName,
            @Size(max = 30) @Pattern(regexp = "^\\+?[0-9 ]{6,30}$") String phone,
            @Pattern(regexp = "^(fr|en)$") String locale,
            boolean marketingConsent
    ) {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(max = 128) String password
    ) {
    }

    public record RefreshRequest(@NotBlank @Size(max = 128) String refreshToken) {
    }

    public record UserSummary(Long id, String email, String firstName, String lastName, String role, String locale) {
    }

    public record AuthResponse(String accessToken, String refreshToken, String tokenType,
                               long expiresIn, UserSummary user) {
    }
}
