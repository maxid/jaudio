package io.github.maxid.jaudio;

/**
 * Thrown when the requested format is not available in this build, or when an input's
 * detected format has no decoder in this build.
 */
public class UnsupportedFormatException extends JaudioException {
    private static final long serialVersionUID = 1L;

    public UnsupportedFormatException(String message) {
        super(message);
    }
}
