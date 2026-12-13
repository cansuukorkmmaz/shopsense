package io.github.cansuukorkmmaz.shopsense.user;

public enum Role {
    CUSTOMER,
    ADMIN;

    /** Spring Security authority name, e.g. {@code ROLE_ADMIN}. */
    public String authority() {
        return "ROLE_" + name();
    }
}
