package io.github.maxid.jaudio;

import java.util.Arrays;
import java.util.Objects;

/**
 * Immutable encoded audio produced by {@link Jaudio#encode} or {@link JaudioEngine#encode}.
 *
 * <p>The underlying bytes are a complete encoded file/buffer in the canonical upstream
 * {@code @audio/encode} format (for example WAV, FLAC, Ogg Opus or WebM).</p>
 */
public final class EncodedAudio {
    private final String format;
    private final String mimeType;
    private final byte[] bytes;

    EncodedAudio(String format, String mimeType, byte[] bytes) {
        this.format = Objects.requireNonNull(format, "format");
        this.mimeType = Objects.requireNonNull(mimeType, "mimeType");
        this.bytes = Objects.requireNonNull(bytes, "bytes");
        if (bytes.length == 0) {
            throw new IllegalArgumentException("encoded audio must not be empty");
        }
    }

    /**
     * Canonical encoder format name, e.g. {@code "wav"}, {@code "flac"}, {@code "ogg"},
     * {@code "opus"}, {@code "webm"}, {@code "wv"}. This is the upstream {@code @audio/encode}
     * name; note that decoding an Ogg Vorbis file reports the upstream decode label {@code "oga"}.
     */
    public String format() {
        return format;
    }

    /** MIME type reported by upstream for this format, e.g. {@code "audio/flac"}. */
    public String mimeType() {
        return mimeType;
    }

    /** Encoded size in bytes. */
    public int size() {
        return bytes.length;
    }

    /** Returns a defensive copy of the encoded bytes. */
    public byte[] bytes() {
        return bytes.clone();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof EncodedAudio)) {
            return false;
        }
        EncodedAudio other = (EncodedAudio) obj;
        return format.equals(other.format) && mimeType.equals(other.mimeType)
                && Arrays.equals(bytes, other.bytes);
    }

    @Override
    public int hashCode() {
        int result = format.hashCode();
        result = 31 * result + mimeType.hashCode();
        result = 31 * result + Arrays.hashCode(bytes);
        return result;
    }

    @Override
    public String toString() {
        return "EncodedAudio{format='" + format + "', mimeType='" + mimeType
                + "', bytes=" + bytes.length + "}";
    }
}
