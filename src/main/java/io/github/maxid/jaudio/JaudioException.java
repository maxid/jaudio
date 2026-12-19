package io.github.maxid.jaudio;

/**
 * Thrown when jaudio cannot initialize its embedded decoder or cannot decode an input.
 */
public class JaudioException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public JaudioException(String message) {
        super(message);
    }

    public JaudioException(String message, Throwable cause) {
        super(message, cause);
    }
}
