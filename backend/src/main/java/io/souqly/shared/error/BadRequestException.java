package io.souqly.shared.error;

/** The request itself is wrong in a way bean validation cannot express. Mapped to 400. */
public class BadRequestException extends RuntimeException {

    private final String code;

    public BadRequestException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
