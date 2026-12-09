package com.notclassic.security.api;

import com.notclassic.security.api.dto.AuthDtos.UserSummary;
import com.notclassic.security.application.CurrentUser;
import com.notclassic.security.infrastructure.AppUserRepository;
import com.notclassic.shared.api.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Account")
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MeController {

    private final AppUserRepository users;
    private final UserMapper mapper;

    @Operation(summary = "Profile of the signed-in user")
    @GetMapping
    @Transactional(readOnly = true)
    public UserSummary me() {
        Long id = CurrentUser.idOrNull();
        return users.findById(id == null ? -1L : id).map(mapper::toSummary)
                .orElseThrow(() -> ApiException.unauthorized("unauthorized", "Authentication required."));
    }
}
