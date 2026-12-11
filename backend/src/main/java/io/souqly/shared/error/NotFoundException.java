package io.souqly.shared.error;

/** A requested resource does not exist. Mapped to 404 with the given code. */
public class NotFoundException extends RuntimeException {

    private final String code;

    public NotFoundException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
