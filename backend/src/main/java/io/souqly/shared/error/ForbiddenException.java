package io.souqly.shared.error;

/** The caller is authenticated but not entitled to this resource. Mapped to 403. */
public class ForbiddenException extends RuntimeException {

    private final String code;

    public ForbiddenException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
