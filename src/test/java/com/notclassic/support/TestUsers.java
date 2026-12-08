package com.notclassic.support;

import com.notclassic.security.application.JwtService;
import com.notclassic.security.domain.AppUser;
import com.notclassic.security.domain.Role;
import com.notclassic.security.infrastructure.AppUserRepository;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

/** Crée un utilisateur du rôle demandé et retourne un en-tête « Bearer <jwt> » valide. */
@TestComponent
public class TestUsers {

    private final AppUserRepository users;
    private final JwtService jwt;

    public TestUsers(AppUserRepository users, JwtService jwt) {
        this.users = users;
        this.jwt = jwt;
    }

    public String bearer(Role role) {
        AppUser user = AppUser.newCustomer(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.local", "x");
        ReflectionTestUtils.setField(user, "role", role);
        users.save(user);
        return "Bearer " + jwt.issueAccessToken(user.getId(), user.getEmail(), role);
    }
}
