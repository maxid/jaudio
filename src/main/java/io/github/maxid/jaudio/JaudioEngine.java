package io.github.maxid.jaudio;

import com.caoccao.javet.enums.V8AwaitMode;
import com.caoccao.javet.enums.V8ValueType;
import com.caoccao.javet.exceptions.JavetException;
import com.caoccao.javet.interfaces.IJavetLogger;
import com.caoccao.javet.interop.V8Host;
import com.caoccao.javet.interop.V8Runtime;
import com.caoccao.javet.values.V8Value;
import com.caoccao.javet.values.reference.V8ValueArray;
import com.caoccao.javet.values.reference.V8ValueObject;
import com.caoccao.javet.values.reference.V8ValuePromise;
import com.caoccao.javet.values.reference.V8ValueTypedArray;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * An independent jaudio decoding engine.
 *
 * <p>Each engine owns one embedded V8 isolate. Instances are thread-safe: calls on one
 * engine are serialized by a monitor. Create multiple engines if you need parallel
 * decoding throughput.</p>
 *
 * <p>Engines hold native memory and should be closed when no longer needed. Methods
 * throw {@link IllegalStateException} after {@link #close()}.</p>
 */
public final class JaudioEngine implements AutoCloseable {
    private static final String BRIDGE = "__jaudioBridge";
    private static final String INPUT_GLOBAL = "__jaudio_input";
    private static final String FORMAT_GLOBAL = "__jaudio_format";
    private static final String BUNDLE_RESOURCE = "/io/github/maxid/jaudio/jaudio-bundle.js";

    private static final Map<String, String> FORMAT_ALIASES;

    static {
        Map<String, String> aliases = new HashMap<>();
        aliases.put("ogg", "oga");
        aliases.put("vorbis", "oga");
        aliases.put("wavpack", "wv");
        aliases.put("wave", "wav");
        aliases.put("aif", "aiff");
        FORMAT_ALIASES = Collections.unmodifiableMap(aliases);
    }

    private static final IJavetLogger SILENT_LOGGER = new IJavetLogger() {
        @Override
        public void debug(String message) {
        }

        @Override
        public void error(String message) {
        }

        @Override
        public void error(String message, Throwable throwable) {
        }

        @Override
        public void info(String message) {
        }

        @Override
        public void warn(String message) {
        }
    };

    private final V8Runtime runtime;
    private final Set<String> supportedFormats;
    private volatile boolean closed;

    /**
     * Creates a new engine and loads the bundled decoder. Initialization loads the
     * platform V8 native library through JNI, so it needs a temporary directory that
     * the JVM process can write to.
     *
     * @throws JaudioException if the native runtime or decoder bundle cannot be loaded
     */
    public JaudioEngine() {
        V8Runtime created = null;
        try {
            created = V8Host.getV8Instance().createV8Runtime();
            created.setLogger(SILENT_LOGGER);
            // Decoder failures are delivered as ordinary result objects by the bridge.
            // Keep V8 from logging transient promise rejections that upstream codecs create.
            created.setPromiseRejectCallback((event, promise, value) -> {
            });
            created.getExecutor(loadBundle()).executeVoid();
            String formats = created.getExecutor(BRIDGE + ".formats.join(',')").executeString();
            if (formats == null || formats.isEmpty()) {
                throw new JaudioException("Decoder bundle did not register any formats");
            }
            Set<String> set = new TreeSet<>(Arrays.asList(formats.split(",")));
            this.supportedFormats = Collections.unmodifiableSet(set);
            this.runtime = created;
        } catch (JavetException | LinkageError | RuntimeException e) {
            if (created != null) {
                try {
                    created.close();
                } catch (Exception ignored) {
                    // The original initialization error is more useful.
                }
            }
            if (e instanceof JaudioException) {
                throw (JaudioException) e;
            }
            throw new JaudioException("Unable to initialize jaudio on " + platformDescription()
                    + ": " + describe(e), e);
        }
    }

    /**
     * Returns the canonical format names available in this build, in alphabetical order.
     * With the default bundle this is: {@code aiff, amr, caf, dff, dsf, flac, gsm, it, mod,
     * mp3, mpc, oga, opus, qoa, s3m, tta, wav, wv, xm}.
     */
    public Set<String> supportedFormats() {
        return supportedFormats;
    }

    /**
     * Decodes a complete encoded audio file, auto-detecting its format.
     *
     * @param encoded complete encoded audio bytes
     * @return immutable decoded PCM
     * @throws JaudioException if the input is empty, malformed, or cannot be decoded
     */
    public synchronized AudioData decode(byte[] encoded) {
        return decodeInternal(encoded, null);
    }

    /**
     * Decodes a complete encoded audio buffer using an explicit format.
     *
     * <p>Passing {@code null} or a blank string is equivalent to auto-detection. Common
     * aliases are accepted ({@code ogg}/{@code vorbis} to {@code oga}, {@code wavpack} to
     * {@code wv}, {@code wave} to {@code wav}, {@code aif} to {@code aiff}). A hint is
     * required for raw GSM frames, which have no file signature.</p>
     *
     * @param encoded complete encoded audio bytes
     * @param format  canonical format or alias, or {@code null}/blank to auto-detect
     * @return immutable decoded PCM
     * @throws UnsupportedFormatException if this build has no such decoder
     * @throws JaudioException            if the input is empty, malformed, or cannot be decoded
     */
    public synchronized AudioData decode(byte[] encoded, String format) {
        return decodeInternal(encoded, format);
    }

    /** Reads all bytes from a file and decodes them with auto-detection. */
    public synchronized AudioData decode(Path path) throws IOException {
        Objects.requireNonNull(path, "path");
        return decodeInternal(Files.readAllBytes(path), null);
    }

    /** Reads all bytes from a file and decodes them with an explicit format hint. */
    public synchronized AudioData decode(Path path, String format) throws IOException {
        Objects.requireNonNull(path, "path");
        return decodeInternal(Files.readAllBytes(path), format);
    }

    /** Reads an input stream to EOF and decodes it with auto-detection. The stream is not closed. */
    public synchronized AudioData decode(InputStream input) throws IOException {
        Objects.requireNonNull(input, "input");
        return decodeInternal(input.readAllBytes(), null);
    }

    /** Reads an input stream to EOF and decodes it with an explicit format hint. The stream is not closed. */
    public synchronized AudioData decode(InputStream input, String format) throws IOException {
        Objects.requireNonNull(input, "input");
        return decodeInternal(input.readAllBytes(), format);
    }

    /**
     * Detects the audio format signature without decoding samples. The returned label is
     * the format reported by upstream {@code audio-type}; it may name a format that this
     * build cannot decode.
     *
     * @param encoded encoded audio bytes (the complete file is normally required)
     * @return a detected format label, or empty if no signature matched
     */
    public synchronized Optional<String> detect(byte[] encoded) {
        ensureOpen();
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0) {
            return Optional.empty();
        }
        try (V8ValueTypedArray input = runtime.createV8ValueTypedArray(V8ValueType.Uint8Array, encoded.length)) {
            input.fromBytes(encoded);
            setGlobal(INPUT_GLOBAL, input);
            try {
                try (V8ValueObject response = runtime.getExecutor(BRIDGE + ".detect(" + INPUT_GLOBAL + ")").execute()) {
                    if (!Boolean.TRUE.equals(response.getBoolean("ok"))) {
                        throw bridgeError(response);
                    }
                    String value = response.getString("value");
                    return value == null || value.isEmpty() ? Optional.empty() : Optional.of(value);
                }
            } finally {
                clearGlobal(INPUT_GLOBAL);
            }
        } catch (JavetException e) {
            throw new JaudioException("Embedded detector failed: " + describe(e), e);
        }
    }

    /** Releases the embedded V8 isolate and all native resources owned by it. Idempotent. */
    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            runtime.close();
        } catch (JavetException e) {
            throw new JaudioException("Failed to close jaudio engine: " + describe(e), e);
        }
    }

    /** Returns whether {@link #close()} has been called. */
    public boolean isClosed() {
        return closed;
    }

    // ------------------------------------------------------------------------------------

    private AudioData decodeInternal(byte[] encoded, String format) {
        ensureOpen();
        Objects.requireNonNull(encoded, "encoded");
        String canonicalFormat = canonicalFormat(format);
        if (encoded.length == 0) {
            throw new JaudioException("Input is empty");
        }
        try (V8ValueTypedArray input = runtime.createV8ValueTypedArray(V8ValueType.Uint8Array, encoded.length)) {
            input.fromBytes(encoded);
            setGlobal(INPUT_GLOBAL, input);
            setGlobalString(FORMAT_GLOBAL, canonicalFormat == null ? "" : canonicalFormat);
            try {
                String expression = BRIDGE + ".decode(" + INPUT_GLOBAL + ", " + FORMAT_GLOBAL + ")";
                try (V8ValuePromise promise = runtime.getExecutor(expression).execute()) {
                    while (promise.isPending()) {
                        runtime.await(V8AwaitMode.RunOnce);
                    }
                    if (promise.isRejected()) {
                        throw new JaudioException("Decoder promise rejected: " + promiseResultText(promise));
                    }
                    try (V8ValueObject response = promise.getResult()) {
                        if (!Boolean.TRUE.equals(response.getBoolean("ok"))) {
                            throw bridgeError(response);
                        }
                        try (V8ValueObject value = response.get("value")) {
                            return toAudioData(value, canonicalFormat);
                        }
                    }
                }
            } finally {
                clearGlobal(INPUT_GLOBAL);
                clearGlobal(FORMAT_GLOBAL);
            }
        } catch (JavetException e) {
            throw new JaudioException("Embedded decoder failed: " + describe(e), e);
        }
    }

    private AudioData toAudioData(V8ValueObject value, String requestedFormat) throws JavetException {
        Integer sampleRate = value.getInteger("sampleRate");
        String format = value.getString("format");
        if (format == null || format.isEmpty()) {
            format = requestedFormat == null ? "unknown" : requestedFormat;
        }
        try (V8ValueArray channelArray = value.get("channels")) {
            int channelCount = channelArray.getLength();
            if (sampleRate == null || sampleRate <= 0 || channelCount == 0) {
                throw new JaudioException("No audio samples were decoded");
            }
            float[][] channels = new float[channelCount][];
            int frames = -1;
            for (int c = 0; c < channelCount; c++) {
                try (V8ValueTypedArray typed = channelArray.get(c)) {
                    float[] samples = typed.toFloats();
                    if (frames < 0) {
                        frames = samples.length;
                    } else if (samples.length != frames) {
                        throw new JaudioException("Decoder returned channels with different frame counts");
                    }
                    channels[c] = samples;
                }
            }
            if (frames <= 0) {
                throw new JaudioException("No audio samples were decoded");
            }
            return new AudioData(sampleRate, format, channels);
        }
    }

    private String canonicalFormat(String format) {
        if (format == null) {
            return null;
        }
        String normalized = format.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return null;
        }
        String canonical = FORMAT_ALIASES.getOrDefault(normalized, normalized);
        if (!supportedFormats.contains(canonical)) {
            throw new UnsupportedFormatException("Unsupported audio format '" + format
                    + "' in this jaudio build. Supported formats: " + String.join(", ", supportedFormats));
        }
        return canonical;
    }

    private JaudioException bridgeError(V8ValueObject response) throws JavetException {
        try (V8ValueObject error = response.get("error")) {
            String name = error.getString("name");
            String message = error.getString("message");
            String text = message == null || message.isEmpty() ? name : message;
            if (text == null || text.isEmpty()) {
                text = "Audio decoding failed";
            }
            if (text.startsWith("No decoder for ")) {
                return new UnsupportedFormatException(text);
            }
            return new JaudioException(text);
        }
    }

    private String promiseResultText(V8ValuePromise promise) throws JavetException {
        try (V8Value result = promise.getResult()) {
            if (result instanceof V8ValueObject) {
                String message = ((V8ValueObject) result).getString("message");
                if (message != null && !message.isEmpty()) {
                    return message;
                }
            }
            return String.valueOf(result);
        }
    }

    private void setGlobal(String name, V8Value value) throws JavetException {
        try (V8ValueObject global = runtime.getGlobalObject()) {
            global.set(name, value);
        }
    }

    private void setGlobalString(String name, String value) throws JavetException {
        try (V8ValueObject global = runtime.getGlobalObject()) {
            global.setString(name, value);
        }
    }

    private void clearGlobal(String name) {
        try (V8ValueObject global = runtime.getGlobalObject()) {
            global.setUndefined(name);
        } catch (JavetException ignored) {
            // Cleanup must not hide the original decoding error.
        }
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("JaudioEngine is closed");
        }
    }

    private static String loadBundle() {
        try (InputStream in = JaudioEngine.class.getResourceAsStream(BUNDLE_RESOURCE)) {
            if (in == null) {
                throw new JaudioException("Missing decoder bundle resource " + BUNDLE_RESOURCE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new JaudioException("Unable to read decoder bundle: " + describe(e), e);
        }
    }

    private static String platformDescription() {
        return System.getProperty("os.name", "unknown OS") + " / "
                + System.getProperty("os.arch", "unknown arch") + " / Java "
                + System.getProperty("java.version", "unknown");
    }

    private static String describe(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.isEmpty() ? throwable.getClass().getSimpleName() : message;
    }
}
