package io.github.maxid.jaudio;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Decodes real fixtures for the formats shipped in the core bundle. Expected values
 * were collected from upstream @audio/decode 4.4.0 running on Node.js 24.
 */
class FormatDecodingTest {
    private static JaudioEngine engine;

    @BeforeAll
    static void startEngine() {
        engine = new JaudioEngine();
    }

    @AfterAll
    static void stopEngine() {
        engine.close();
    }

    static Stream<Arguments> fixtures() {
        return Stream.of(
                // fixture, format hint, expected format, Hz, channels, frames, RMS per channel, tolerance
                Arguments.of("tone.wav", null, "wav", 48000, 2, 14400, new double[]{0.0442, 0.0442}, 0.001),
                Arguments.of("tone.flac", null, "flac", 48000, 2, 14400, new double[]{0.0442, 0.0442}, 0.001),
                Arguments.of("tone.aiff", null, "aiff", 48000, 2, 14400, new double[]{0.0442, 0.0442}, 0.001),
                Arguments.of("tone.caf", null, "caf", 48000, 2, 14400, new double[]{0.0442, 0.0442}, 0.001),
                Arguments.of("tone.mp3", null, "mp3", 44100, 2, 13230, new double[]{0.0420, 0.0420}, 0.001),
                Arguments.of("tone.ogg", null, "oga", 44100, 2, 13230, new double[]{0.0445, 0.0443}, 0.001),
                Arguments.of("tone.opus", null, "opus", 48000, 2, 14400, new double[]{0.0442, 0.0441}, 0.001),
                Arguments.of("tone.qoa", null, "qoa", 48000, 1, 39431, new double[]{0.0496}, 0.001),
                Arguments.of("tone-nb.amr", null, "amr", 8000, 1, 8000, new double[]{0.0}, 0.001),
                Arguments.of("tone-wb.amr", null, "amr", 16000, 1, 16000, new double[]{0.0030}, 0.001),
                Arguments.of("tone.gsm", "gsm", "gsm", 8000, 1, 16000, new double[]{0.1178}, 0.001),
                Arguments.of("stereo16.wv", null, "wv", 48000, 2, 24000, new double[]{0.0884, 0.0884}, 0.001),
                Arguments.of("stereo24.wv", null, "wv", 48000, 2, 24000, new double[]{0.0884, 0.0884}, 0.001),
                Arguments.of("stereo16.tta", null, "tta", 48000, 2, 24000, new double[]{0.3535, 0.3535}, 0.001),
                Arguments.of("standard.mpc", null, "mpc", 48000, 2, 24000, new double[]{0.3535, 0.3535}, 0.001),
                Arguments.of("test.mod", null, "mod", 48000, 2, 97920, new double[]{0.2216, 0.0739}, 0.001),
                Arguments.of("test.xm", null, "xm", 48000, 2, 331511, new double[]{0.0, 0.0}, 0.001),
                Arguments.of("test.mptm", "it", "it", 48000, 2, 289860, new double[]{0.0, 0.0}, 0.001),
                Arguments.of("tone.dsf", null, "dsf", 88200, 2, 1764, new double[]{0.3514, 0.2830}, 0.001),
                Arguments.of("tone.dff", null, "dff", 88200, 2, 1764, new double[]{0.3514, 0.2830}, 0.001)
        );
    }

    @ParameterizedTest(name = "{0} -> {2}")
    @MethodSource("fixtures")
    @DisplayName("decodes core audio formats to the upstream PCM")
    void decodesFixture(String fixture, String hint, String expectedFormat, int expectedRate,
                        int expectedChannels, int expectedFrames, double[] expectedRms,
                        double tolerance) {
        byte[] encoded = TestFixtures.bytes(fixture);
        AudioData audio = hint == null ? engine.decode(encoded) : engine.decode(encoded, hint);

        assertNotNull(audio);
        assertEquals(expectedFormat, audio.format(), "format label");
        assertEquals(expectedRate, audio.sampleRate(), "sample rate");
        assertEquals(expectedChannels, audio.channelCount(), "channel count");
        assertEquals(expectedFrames, audio.frameCount(), "frame count");
        assertEquals((double) expectedFrames / expectedRate, audio.durationSeconds(), 1e-12);

        float[][] channels = audio.channels();
        assertEquals(expectedChannels, channels.length);
        for (int c = 0; c < channels.length; c++) {
            float[] samples = channels[c];
            assertEquals(expectedFrames, samples.length);
            double sumSquares = 0.0;
            for (float sample : samples) {
                assertTrue(Float.isFinite(sample), "PCM sample must be finite");
                sumSquares += (double) sample * sample;
            }
            double rms = Math.sqrt(sumSquares / samples.length);
            assertEquals(expectedRms[c], rms, tolerance, "RMS of channel " + c + " for " + fixture);
        }
    }
}
