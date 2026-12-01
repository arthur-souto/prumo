package io.github.arthursouto.prumo.domain.exceptions;

/**
 * Base das exceções de domínio. Java puro, sem framework.
 */
public abstract class DomainException extends RuntimeException {

    private final String code;

    protected DomainException(String message) {
        this(null, message);
    }

    protected DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    protected DomainException(String message, Throwable cause) {
        super(message, cause);
        this.code = null;
    }

    public String getCode() {
        return code;
    }

}
