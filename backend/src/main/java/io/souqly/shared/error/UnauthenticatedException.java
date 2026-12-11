package io.souqly.shared.error;

/**
 * Credentials were supplied but are not usable. Mapped to 401, which is the correct answer for a
 * failed sign-in: 403 would mean the caller is known and simply not allowed.
 */
public class UnauthenticatedException extends RuntimeException {

    private final String code;

    public UnauthenticatedException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
