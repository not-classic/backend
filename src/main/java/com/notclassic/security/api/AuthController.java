package com.notclassic.security.api;

import com.notclassic.security.api.dto.AuthDtos.AuthResponse;
import com.notclassic.security.api.dto.AuthDtos.LoginRequest;
import com.notclassic.security.api.dto.AuthDtos.RefreshRequest;
import com.notclassic.security.api.dto.AuthDtos.RegisterRequest;
import com.notclassic.security.application.AuthService;
import com.notclassic.security.application.AuthService.RegisterCommand;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
