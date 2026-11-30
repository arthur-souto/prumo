package io.github.arthursouto.prumo.application.exceptions;

/** The uploaded file is not accepted as an evidence. */
public class EvidenceRejectedException extends RuntimeException {

    private final EvidenceRejection reason;

    public EvidenceRejectedException(EvidenceRejection reason, String message) {
        super(message);
        this.reason = reason;
    }

    public EvidenceRejection getReason() {
        return reason;
    }
}
