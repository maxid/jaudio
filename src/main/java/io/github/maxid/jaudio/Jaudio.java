package io.github.maxid.jaudio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Static convenience facade for jaudio.
 *
 * <p>The first call initializes a process-wide engine that stays alive for the lifetime
 * of the class loader. Calls through this facade are serialized. For explicit lifecycle
 * control or parallel decoding, create {@link JaudioEngine} instances instead.</p>
 *
 * <pre>{@code
 * AudioData audio = Jaudio.decode(Files.readAllBytes(Path.of("sound.ogg")));
 * int rate = audio.sampleRate();
 * float[] left = audio.channel(0);
 * }</pre>
 */
public final class Jaudio {
    private Jaudio() {
    }

    /** Decodes a complete encoded audio buffer, auto-detecting its format. */
    public static AudioData decode(byte[] encoded) {
        return DefaultEngineHolder.INSTANCE.decode(encoded);
    }

    /** Decodes a complete encoded audio buffer using an explicit format or alias. */
    public static AudioData decode(byte[] encoded, String format) {
        return DefaultEngineHolder.INSTANCE.decode(encoded, format);
    }

    /** Reads all bytes from a file and decodes them with auto-detection. */
    public static AudioData decode(Path path) throws IOException {
        Objects.requireNonNull(path, "path");
        return DefaultEngineHolder.INSTANCE.decode(Files.readAllBytes(path));
    }

    /** Reads all bytes from a file and decodes them with an explicit format or alias. */
    public static AudioData decode(Path path, String format) throws IOException {
        Objects.requireNonNull(path, "path");
        return DefaultEngineHolder.INSTANCE.decode(Files.readAllBytes(path), format);
    }

    /** Reads an input stream to EOF and decodes it with auto-detection. The stream is not closed. */
    public static AudioData decode(InputStream input) throws IOException {
        Objects.requireNonNull(input, "input");
        return DefaultEngineHolder.INSTANCE.decode(input);
    }

    /** Reads an input stream to EOF and decodes it with a format hint. The stream is not closed. */
    public static AudioData decode(InputStream input, String format) throws IOException {
        Objects.requireNonNull(input, "input");
        return DefaultEngineHolder.INSTANCE.decode(input, format);
    }

    /** Detects the audio format label without decoding samples. */
    public static Optional<String> detect(byte[] encoded) {
        return DefaultEngineHolder.INSTANCE.detect(encoded);
    }

    /** Canonical format names available in this build, in alphabetical order. */
    public static Set<String> supportedFormats() {
        return DefaultEngineHolder.INSTANCE.supportedFormats();
    }

    /**
     * Creates a new independent engine. Callers own it and should close it with
     * try-with-resources.
     */
    public static JaudioEngine newEngine() {
        return new JaudioEngine();
    }

    private static final class DefaultEngineHolder {
        static final JaudioEngine INSTANCE = new JaudioEngine();

        private DefaultEngineHolder() {
        }
    }
}
