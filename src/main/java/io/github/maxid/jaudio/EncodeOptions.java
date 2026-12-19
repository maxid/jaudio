package io.github.maxid.jaudio;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable options for {@link Jaudio#encode} and {@link JaudioEngine#encode}.
 *
 * <p>The input sample rate is supplied separately by {@code AudioData.sampleRate()} or the
 * raw {@code encode(channels, sampleRate, ...)} overload, so it is not part of this object.
 * All fields are optional; unsupported combinations are rejected by the selected upstream
 * encoder with a {@link JaudioException}.</p>
 *
 * <p>Options that only apply to codecs outside the default core bundle
 * ({@link Builder#profile(String)}, {@link Builder#codec(String)},
 * {@link Builder#addChapter(double, String)}) can be used with a locally built full bundle.</p>
 */
public final class EncodeOptions {
    private static final Set<String> APPLICATIONS = setOf("audio", "voip", "lowdelay");
    private static final Set<String> PROFILES = setOf("lc", "he", "hev2");
    private static final Set<String> MP4_CODECS = setOf("aac", "opus", "flac", "mp3", "pcm", "alac");
    private static final EncodeOptions DEFAULTS = new Builder().build();

    private final Integer bitrate;
    private final Double quality;
    private final Integer bitDepth;
    private final Integer compression;
    private final String application;
    private final Integer complexity;
    private final Double hybrid;
    private final Boolean highQuality;
    private final Boolean veryHigh;
    private final Boolean fast;
    private final Integer extraProcessing;
    private final Integer blockSamples;
    private final String profile;
    private final String codec;
    private final Map<String, Object> meta;
    private final List<Marker> markers;
    private final List<Region> regions;
    private final List<Chapter> chapters;

    private EncodeOptions(Builder b) {
        this.bitrate = b.bitrate;
        this.quality = b.quality;
        this.bitDepth = b.bitDepth;
        this.compression = b.compression;
        this.application = b.application;
        this.complexity = b.complexity;
        this.hybrid = b.hybrid;
        this.highQuality = b.highQuality;
        this.veryHigh = b.veryHigh;
        this.fast = b.fast;
        this.extraProcessing = b.extraProcessing;
        this.blockSamples = b.blockSamples;
        this.profile = b.profile;
        this.codec = b.codec;
        this.meta = Collections.unmodifiableMap(new LinkedHashMap<>(b.meta));
        this.markers = Collections.unmodifiableList(new ArrayList<>(b.markers));
        this.regions = Collections.unmodifiableList(new ArrayList<>(b.regions));
        this.chapters = Collections.unmodifiableList(new ArrayList<>(b.chapters));
    }

    /** Returns an empty options set (upstream defaults, sample rate from the PCM input). */
    public static EncodeOptions defaults() {
        return DEFAULTS;
    }

    /** Starts a new mutable builder. */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns options as the JSON object understood by the upstream encoder bridge.
     *
     * @param sampleRate PCM input sample rate in Hz
     */
    String toJson(int sampleRate) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("sampleRate", sampleRate);
        putIfPresent(root, "bitrate", bitrate);
        putIfPresent(root, "quality", quality);
        putIfPresent(root, "bitDepth", bitDepth);
        putIfPresent(root, "compression", compression);
        putIfPresent(root, "application", application);
        putIfPresent(root, "complexity", complexity);
        putIfPresent(root, "hybrid", hybrid);
        putIfPresent(root, "highQuality", highQuality);
        putIfPresent(root, "veryHigh", veryHigh);
        putIfPresent(root, "fast", fast);
        putIfPresent(root, "extraProcessing", extraProcessing);
        putIfPresent(root, "blockSamples", blockSamples);
        putIfPresent(root, "profile", profile);
        putIfPresent(root, "codec", codec);
        if (!meta.isEmpty()) {
            root.put("meta", meta);
        }
        if (!markers.isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Marker marker : markers) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("sample", marker.sample());
                if (marker.label() != null) {
                    item.put("label", marker.label());
                }
                list.add(item);
            }
            root.put("markers", list);
        }
        if (!regions.isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Region region : regions) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("sample", region.sample());
                item.put("length", region.length());
                if (region.label() != null) {
                    item.put("label", region.label());
                }
                list.add(item);
            }
            root.put("regions", list);
        }
        if (!chapters.isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Chapter chapter : chapters) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("time", chapter.time());
                if (chapter.title() != null) {
                    item.put("title", chapter.title());
                }
                list.add(item);
            }
            root.put("chapters", list);
        }
        StringBuilder out = new StringBuilder();
        appendJson(out, root);
        return out.toString();
    }

    private static void putIfPresent(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }

    /** Mutable builder for {@link EncodeOptions}; not thread-safe. */
    public static final class Builder {
        private Integer bitrate;
        private Double quality;
        private Integer bitDepth;
        private Integer compression;
        private String application;
        private Integer complexity;
        private Double hybrid;
        private Boolean highQuality;
        private Boolean veryHigh;
        private Boolean fast;
        private Integer extraProcessing;
        private Integer blockSamples;
        private String profile;
        private String codec;
        private final Map<String, Object> meta = new LinkedHashMap<>();
        private final List<Marker> markers = new ArrayList<>();
        private final List<Region> regions = new ArrayList<>();
        private final List<Chapter> chapters = new ArrayList<>();

        private Builder() {
        }

        /** Target bitrate in kbps (Opus, WebM, and MP3/AAC/MP4 in the full bundle). */
        public Builder bitrate(int kbps) {
            if (kbps <= 0) {
                throw new IllegalArgumentException("bitrate must be positive");
            }
            this.bitrate = kbps;
            return this;
        }

        /** VBR quality from 0 to 10 (Ogg Vorbis, and MP3 in the full bundle). */
        public Builder quality(double quality) {
            if (!Double.isFinite(quality) || quality < 0.0 || quality > 10.0) {
                throw new IllegalArgumentException("quality must be between 0 and 10");
            }
            this.quality = quality;
            return this;
        }

        /**
         * PCM bit depth: 16, 24 or 32 depending on format (WAV 16/24/32, AIFF/FLAC 16/24,
         * CAF 16/32, WavPack 16/24/32). The selected upstream encoder validates support.
         */
        public Builder bitDepth(int bitDepth) {
            if (bitDepth != 16 && bitDepth != 24 && bitDepth != 32) {
                throw new IllegalArgumentException("bitDepth must be 16, 24 or 32");
            }
            this.bitDepth = bitDepth;
            return this;
        }

        /** FLAC compression level from 0 (fastest) to 8 (smallest). */
        public Builder compression(int level) {
            if (level < 0 || level > 8) {
                throw new IllegalArgumentException("compression must be between 0 and 8");
            }
            this.compression = level;
            return this;
        }

        /** Opus/WebM application: {@code "audio"}, {@code "voip"} or {@code "lowdelay"}. */
        public Builder application(String application) {
            this.application = normalizeChoice(application, APPLICATIONS, "application");
            return this;
        }

        /** libopus encoder effort/complexity from 0 to 10 (upstream default is 10). */
        public Builder complexity(int complexity) {
            if (complexity < 0 || complexity > 10) {
                throw new IllegalArgumentException("complexity must be between 0 and 10");
            }
            this.complexity = complexity;
            return this;
        }

        /**
         * WavPack lossy hybrid value: below 24 means bits per sample, 24 or above means
         * target kbps. Omitting it selects lossless WavPack.
         */
        public Builder hybrid(double value) {
            if (!Double.isFinite(value) || value <= 0.0) {
                throw new IllegalArgumentException("hybrid must be a positive finite number");
            }
            this.hybrid = value;
            return this;
        }

        /** WavPack high-quality mode. */
        public Builder highQuality(boolean enabled) {
            this.highQuality = enabled;
            return this;
        }

        /** WavPack very-high-quality mode. */
        public Builder veryHigh(boolean enabled) {
            this.veryHigh = enabled;
            return this;
        }

        /** WavPack fast mode. */
        public Builder fast(boolean enabled) {
            this.fast = enabled;
            return this;
        }

        /** WavPack extra-processing level from 0 to 6. */
        public Builder extraProcessing(int level) {
            if (level < 0 || level > 6) {
                throw new IllegalArgumentException("extraProcessing must be between 0 and 6");
            }
            this.extraProcessing = level;
            return this;
        }

        /** WavPack fixed block size in samples, from 16 to 131072. */
        public Builder blockSamples(int samples) {
            if (samples < 16 || samples > 131072) {
                throw new IllegalArgumentException("blockSamples must be between 16 and 131072");
            }
            this.blockSamples = samples;
            return this;
        }

        /** AAC/MP4 profile: {@code "lc"}, {@code "he"} or {@code "hev2"} (full bundle). */
        public Builder profile(String profile) {
            this.profile = normalizeChoice(profile, PROFILES, "profile");
            return this;
        }

        /**
         * Codec inside the MP4/M4A container (full bundle): {@code "aac"}, {@code "opus"},
         * {@code "flac"}, {@code "mp3"}, {@code "pcm"} or {@code "alac"}.
         */
        public Builder codec(String codec) {
            this.codec = normalizeChoice(codec, MP4_CODECS, "codec");
            return this;
        }

        /** Adds a textual tag (for example title, artist, album, genre, comment). */
        public Builder tag(String key, String value) {
            validateTag(key, value);
            this.meta.put(key, value);
            return this;
        }

        /** Adds a numeric tag (for example year, track, disc, bpm). */
        public Builder tag(String key, Number value) {
            validateTag(key, value);
            this.meta.put(key, value);
            return this;
        }

        /**
         * Adds several tags. Values must be strings, finite numbers or booleans; binary
         * pictures are intentionally outside this JSON-backed option surface.
         */
        public Builder meta(Map<String, ?> values) {
            Objects.requireNonNull(values, "meta");
            for (Map.Entry<String, ?> entry : values.entrySet()) {
                validateTag(entry.getKey(), entry.getValue());
                this.meta.put(entry.getKey(), entry.getValue());
            }
            return this;
        }

        /** Adds a cue marker (WAV only). */
        public Builder addMarker(long sample, String label) {
            if (sample < 0) {
                throw new IllegalArgumentException("marker sample must not be negative");
            }
            markers.add(new Marker(sample, label));
            return this;
        }

        /** Adds a labeled region (WAV only). */
        public Builder addRegion(long sample, long length, String label) {
            if (sample < 0 || length <= 0) {
                throw new IllegalArgumentException("region needs sample >= 0 and length > 0");
            }
            regions.add(new Region(sample, length, label));
            return this;
        }

        /** Adds a chapter at {@code time} seconds (MP3/MP4 in the full bundle). */
        public Builder addChapter(double time, String title) {
            if (!Double.isFinite(time) || time < 0.0) {
                throw new IllegalArgumentException("chapter time must be a non-negative finite number");
            }
            chapters.add(new Chapter(time, title));
            return this;
        }

        /** Builds an immutable snapshot of the current options. */
        public EncodeOptions build() {
            return new EncodeOptions(this);
        }
    }

    /** WAV cue marker at a sample position. */
    public static final class Marker {
        private final long sample;
        private final String label;

        Marker(long sample, String label) {
            this.sample = sample;
            this.label = label;
        }

        public long sample() {
            return sample;
        }

        public String label() {
            return label;
        }
    }

    /** WAV labeled region. */
    public static final class Region {
        private final long sample;
        private final long length;
        private final String label;

        Region(long sample, long length, String label) {
            this.sample = sample;
            this.length = length;
            this.label = label;
        }

        public long sample() {
            return sample;
        }

        public long length() {
            return length;
        }

        public String label() {
            return label;
        }
    }

    /** Chapter timestamp in seconds. */
    public static final class Chapter {
        private final double time;
        private final String title;

        Chapter(double time, String title) {
            this.time = time;
            this.title = title;
        }

        public double time() {
            return time;
        }

        public String title() {
            return title;
        }
    }

    private static Set<String> setOf(String... values) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(values)));
    }

    private static String normalizeChoice(String value, Set<String> allowed, String name) {
        Objects.requireNonNull(value, name);
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new IllegalArgumentException(name + " must be one of " + allowed + "; got '" + value + "'");
        }
        return normalized;
    }

    private static void validateTag(String key, Object value) {
        if (key == null || key.trim().isEmpty()) {
            throw new IllegalArgumentException("tag key must not be blank");
        }
        if (value instanceof String || value instanceof Boolean) {
            return;
        }
        if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            if (!Double.isFinite(d)) {
                throw new IllegalArgumentException("tag number for '" + key + "' must be finite");
            }
            return;
        }
        throw new IllegalArgumentException("tag '" + key + "' must be a String, Number or Boolean");
    }

    // Minimal JSON serializer for the option tree; no reflective or third-party dependency.
    private static void appendJson(StringBuilder sb, Object value) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String) {
            appendString(sb, (String) value);
        } else if (value instanceof Boolean) {
            sb.append(value);
        } else if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            if (!Double.isFinite(d)) {
                throw new IllegalArgumentException("JSON numbers must be finite");
            }
            sb.append(value);
        } else if (value instanceof Map<?, ?>) {
            sb.append('{');
            int i = 0;
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (i++ > 0) sb.append(',');
                appendString(sb, String.valueOf(entry.getKey()));
                sb.append(':');
                appendJson(sb, entry.getValue());
            }
            sb.append('}');
        } else if (value instanceof List<?>) {
            sb.append('[');
            int i = 0;
            for (Object item : (List<?>) value) {
                if (i++ > 0) sb.append(',');
                appendJson(sb, item);
            }
            sb.append(']');
        } else {
            throw new IllegalArgumentException("Unsupported option value: " + value.getClass().getName());
        }
    }

    private static void appendString(StringBuilder sb, String value) {
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }
}
