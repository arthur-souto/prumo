package io.github.arthursouto.prumo.domain.model.auth;

public enum TokenScope {
    READ,
    WRITE;

    public String authority() {
        return "SCOPE_" + name();
    }
}
