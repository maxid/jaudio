package io.github.maxid.jaudio;

import java.util.Arrays;
import java.util.Objects;

/**
 * Immutable decoded PCM audio: one {@code float[]} per channel, with samples in
 * {@code [-1.0, 1.0]} for normal full-scale sources.
 *
 * <p>Channel order follows the decoded container (upstream {@code @audio/decode} order,
 * which is WAV order for surround tracks). Accessors return defensive copies, so a
 * caller can never mutate the shared result.</p>
 */
public final class AudioData {
    private final int sampleRate;
    private final String format;
    private final float[][] channels;
    private final int frameCount;

    AudioData(int sampleRate, String format, float[][] channels) {
        if (sampleRate <= 0) {
            throw new IllegalArgumentException("sampleRate must be positive");
        }
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(channels, "channels");
        if (channels.length == 0) {
            throw new IllegalArgumentException("at least one channel is required");
        }
        int frames = channels[0].length;
        if (frames == 0) {
            throw new IllegalArgumentException("at least one frame is required");
        }
        for (int c = 0; c < channels.length; c++) {
            if (channels[c] == null) {
                throw new IllegalArgumentException("channel " + c + " is null");
            }
            if (channels[c].length != frames) {
                throw new IllegalArgumentException("channel " + c + " has " + channels[c].length
                        + " frames; expected " + frames);
            }
        }
        this.sampleRate = sampleRate;
        this.format = format;
        this.channels = channels;
        this.frameCount = frames;
    }

    /** Sample rate in Hz. */
    public int sampleRate() {
        return sampleRate;
    }

    /** Number of channels. */
    public int channelCount() {
        return channels.length;
    }

    /** Number of PCM frames (samples per channel). */
    public int frameCount() {
        return frameCount;
    }

    /** Duration in seconds. */
    public double durationSeconds() {
        return (double) frameCount / (double) sampleRate;
    }

    /**
     * Detected format label (for example {@code "wav"}, {@code "mp3"}, {@code "oga"}),
     * or the requested canonical format when an explicit format hint was used.
     */
    public String format() {
        return format;
    }

    /**
     * Returns a copy of one channel's samples.
     *
     * @param channel zero-based channel index
     * @return a new array of {@link #frameCount()} floats
     */
    public float[] channel(int channel) {
        if (channel < 0 || channel >= channels.length) {
            throw new IndexOutOfBoundsException("channel " + channel + " out of range [0, "
                    + channels.length + ")");
        }
        return channels[channel].clone();
    }

    /**
     * Returns a deep copy of all channels.
     *
     * @return a new array containing one new {@code float[]} per channel
     */
    public float[][] channels() {
        float[][] copy = new float[channels.length][];
        for (int c = 0; c < channels.length; c++) {
            copy[c] = channels[c].clone();
        }
        return copy;
    }

    /**
     * Internal, copy-free channel view for the encoder within this package. The returned
     * arrays are never exposed to callers and the encoder only copies them into V8.
     */
    float[][] rawChannels() {
        return channels;
    }

    /**
     * Returns all channels interleaved frame by frame into a new array:
     * {@code [c0f0, c1f0, ..., c0f1, c1f1, ...]}.
     */
    public float[] interleaved() {
        long total = (long) frameCount * channels.length;
        if (total > Integer.MAX_VALUE) {
            throw new IllegalStateException("Interleaved audio has " + total
                    + " samples and does not fit in a Java array");
        }
        float[] out = new float[(int) total];
        int channelCount = channels.length;
        int pos = 0;
        for (int frame = 0; frame < frameCount; frame++) {
            for (int c = 0; c < channelCount; c++) {
                out[pos++] = channels[c][frame];
            }
        }
        return out;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof AudioData)) {
            return false;
        }
        AudioData other = (AudioData) obj;
        return sampleRate == other.sampleRate
                && format.equals(other.format)
                && Arrays.deepEquals(channels, other.channels);
    }

    @Override
    public int hashCode() {
        int result = Integer.hashCode(sampleRate);
        result = 31 * result + format.hashCode();
        result = 31 * result + Arrays.deepHashCode(channels);
        return result;
    }

    @Override
    public String toString() {
        return "AudioData{format='" + format + "', sampleRate=" + sampleRate
                + ", channels=" + channels.length + ", frames=" + frameCount + "}";
    }
}
