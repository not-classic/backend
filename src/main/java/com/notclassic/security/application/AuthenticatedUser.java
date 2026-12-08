package com.notclassic.security.application;

import com.notclassic.security.domain.Role;

/** Principal placé dans le SecurityContext après validation du JWT. */
public record AuthenticatedUser(Long id, String email, Role role) {
}
