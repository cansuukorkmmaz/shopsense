package io.github.cansuukorkmmaz.shopsense.auth;

import io.github.cansuukorkmmaz.shopsense.user.Role;

/**
 * Principal stored in the security context. Built from the JWT claims, so authenticated
 * requests do not need a database round trip.
 */
public record AuthenticatedUser(Long id, String email, Role role) {
}
