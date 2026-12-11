package com.notclassic.security.application;

import com.notclassic.security.domain.AppUser;
import com.notclassic.security.domain.Role;
import com.notclassic.security.infrastructure.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminBootstrapTest {

    private static final String EMAIL = "owner@example.com";
    private static final String PASSWORD = "a-long-enough-password";

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

    @BeforeEach
    void noUserByDefault() {
        when(users.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());
    }

    private AdminBootstrap bootstrap(String email, String password) {
        return new AdminBootstrap(users, encoder, null, email, password, "");
    }

    @Test
    void disablesTheDemoAdministratorEvenWithoutConfiguration() {
        AppUser demo = AppUser.newCustomer(AdminBootstrap.DEMO_ADMIN, "hash");
        when(users.findByEmailIgnoreCase(AdminBootstrap.DEMO_ADMIN)).thenReturn(Optional.of(demo));

        bootstrap("", "").apply();

        assertThat(demo.canLogIn()).isFalse();
        assertThat(demo.getPasswordHash()).isNull();
    }

    @Test
    void createsTheAdministrator() {
        bootstrap(" Owner@Example.com ", PASSWORD).apply();

        ArgumentCaptor<AppUser> saved = ArgumentCaptor.forClass(AppUser.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
        assertThat(encoder.matches(PASSWORD, saved.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void renewsThePasswordOfAnExistingAccountOnlyWhenItChanged() {
        AppUser existing = AppUser.newCustomer(EMAIL, encoder.encode(PASSWORD));
        String hash = existing.getPasswordHash();
        when(users.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(existing));

        bootstrap(EMAIL, PASSWORD).apply();
        assertThat(existing.getPasswordHash()).isEqualTo(hash);

        bootstrap(EMAIL, "another-long-password").apply();
        assertThat(encoder.matches("another-long-password", existing.getPasswordHash())).isTrue();
    }

    @Test
    void refusesAWeakPasswordOrTheDemoAddress() {
        assertThatThrownBy(() -> bootstrap(EMAIL, "short").apply()).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> bootstrap(AdminBootstrap.DEMO_ADMIN, PASSWORD).apply()).isInstanceOf(IllegalStateException.class);
        verify(users, never()).save(any());
    }
}
