package com.notclassic.security.api;

import com.notclassic.security.api.dto.AuthDtos.AuthResponse;
import com.notclassic.security.api.dto.AuthDtos.LoginRequest;
import com.notclassic.security.api.dto.AuthDtos.RefreshRequest;
import com.notclassic.security.api.dto.AuthDtos.RegisterRequest;
import com.notclassic.security.application.AuthService;
import com.notclassic.security.application.AuthService.RegisterCommand;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.notclassic.security.config.OAuthProperties;
import com.notclassic.security.domain.UserIdentity.Provider;
import com.notclassic.shared.api.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserMapper userMapper;
    private final OAuthProperties oauth;

    public record OAuthLoginRequest(
            @NotBlank @Size(max = 8192) String idToken,
            @Size(max = 128) String nonce,
            @Size(max = 100) String firstName,
            @Size(max = 100) String lastName
    ) {
    }

    public record ProviderConfig(String clientId, String redirectUri) {
    }

    public record Providers(ProviderConfig google, ProviderConfig apple) {
    }

    @Operation(summary = "Sign-in providers enabled on this server (public client identifiers only)")
    @GetMapping("/providers")
    public Providers providers() {
        return new Providers(
                oauth.googleEnabled() ? new ProviderConfig(oauth.googleClientId(), null) : null,
                oauth.appleEnabled() ? new ProviderConfig(oauth.appleClientId(), oauth.appleRedirectUri()) : null);
    }

    @Operation(summary = "Passwordless sign-in with a Google or Apple ID token (account created on first sign-in)")
    @PostMapping("/oauth/{provider}")
    public AuthResponse oauth(@PathVariable String provider, @Valid @RequestBody OAuthLoginRequest request) {
        Provider p = switch (provider) {
            case "google" -> Provider.GOOGLE;
            case "apple" -> Provider.APPLE;
            default -> throw ApiException.notFound("auth.unknown-provider", "Unknown sign-in provider.");
        };
        return userMapper.toResponse(authService.loginWithProvider(p, request.idToken(), request.nonce(),
                request.firstName(), request.lastName()));
    }

    @Operation(summary = "Create a customer account")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return userMapper.toResponse(authService.register(new RegisterCommand(
                request.email(), request.password(), request.firstName(), request.lastName(),
                request.phone(), request.locale(), request.marketingConsent())));
    }

    @Operation(summary = "Log in with e-mail and password")
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return userMapper.toResponse(authService.login(request.email(), request.password()));
    }

    @Operation(summary = "Rotate the refresh token and issue a new access token")
    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return userMapper.toResponse(authService.refresh(request.refreshToken()));
    }

    @Operation(summary = "Revoke a refresh token")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request.refreshToken());
    }
}
