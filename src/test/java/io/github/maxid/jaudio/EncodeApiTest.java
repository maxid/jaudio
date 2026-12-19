package io.github.maxid.jaudio;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EncodeApiTest {
    private JaudioEngine engine;

    @BeforeAll
    void startEngine() {
        engine = new JaudioEngine();
    }

    @AfterAll
    void stopEngine() {
        engine.close();
    }

    @Test
    void exposesTheCoreEncodeFormatSet() {
        Set<String> expected = new TreeSet<>(Arrays.asList(
                "aiff", "caf", "flac", "gsm", "ogg", "opus", "qoa", "wav", "webm", "wv"));
        assertEquals(expected, engine.supportedEncodeFormats());
        assertEquals(new ArrayList<>(expected), new ArrayList<>(engine.supportedEncodeFormats()));
        assertEquals(expected, Jaudio.supportedEncodeFormats());
        assertThrows(UnsupportedOperationException.class, () -> engine.supportedEncodeFormats().add("mp3"));
        assertEquals(19, engine.supportedFormats().size(), "decode format set remains unchanged");
    }

    @Test
    void roundTripsLosslessEncodersThroughTheDecodeApi() {
        float[][] stereo = stereo44();
        float[][] mono = {sine(44100, 440, 0.2, 0.25)};

        assertRoundTrip("wav", stereo, 44100, null, "wav", "audio/wav", "wav", 2e-5, 3e-5);
        assertRoundTrip("wav", stereo, 44100, EncodeOptions.builder().bitDepth(24).build(),
                "wav", "audio/wav", "wav", 1e-6, 2e-6);
        assertRoundTrip("aiff", stereo, 44100, null, "aiff", "audio/aiff", "aiff", 2e-5, 3e-5);
        assertRoundTrip("aiff", mono, 44100, EncodeOptions.builder().bitDepth(24).build(),
                "aiff", "audio/aiff", "aiff", 1e-6, 2e-6);
        assertRoundTrip("caf", stereo, 44100, null, "caf", "audio/x-caf", "caf", 2e-5, 3e-5);
        assertRoundTrip("flac", stereo, 44100, null, "flac", "audio/flac", "flac", 2e-5, 3e-5);
        assertRoundTrip("flac", stereo, 44100, EncodeOptions.builder().bitDepth(24).compression(5).build(),
                "flac", "audio/flac", "flac", 1e-6, 2e-6);
        assertRoundTrip("wv", stereo, 44100, null, "wv", "audio/wavpack", "wv", 2e-5, 3e-5);
        assertRoundTrip("wv", mono, 44100, EncodeOptions.builder().bitDepth(24).build(),
                "wv", "audio/wavpack", "wv", 1e-6, 2e-6);

        EncodedAudio wav16 = engine.encode(stereo, 44100, "wav");
        EncodedAudio wav24 = engine.encode(stereo, 44100, "wav", EncodeOptions.builder().bitDepth(24).build());
        assertTrue(wav24.size() > wav16.size(), "24-bit WAV carries more PCM bytes than 16-bit WAV");
        EncodedAudio flac24 = engine.encode(stereo, 44100, "flac", EncodeOptions.builder().bitDepth(24).build());
        assertTrue(flac24.size() > engine.encode(stereo, 44100, "flac").size());
        EncodedAudio wavPackHybrid = engine.encode(mono, 44100, "wv", EncodeOptions.builder().hybrid(4).build());
        EncodedAudio wavPack24 = engine.encode(mono, 44100, "wv", EncodeOptions.builder().bitDepth(24).build());
        assertTrue(wavPackHybrid.size() < wavPack24.size(), "WavPack hybrid trades size for loss");
        assertRoundTrip("wv", mono, 44100, EncodeOptions.builder().hybrid(4).build(),
                "wv", "audio/wavpack", "wv", 5e-5, 8e-5);
    }

    @Test
    void roundTripsQoaAndGsm() {
        float[][] stereo = stereo44();
        EncodedAudio qoa = engine.encode(stereo, 44100, "qoa");
        assertEquals("qoa", qoa.format());
        assertEquals("audio/qoa", qoa.mimeType());
        assertEquals("qoaf", ascii(qoa.bytes(), 4));
        AudioData qoaDecoded = engine.decode(qoa.bytes());
        assertEquals("qoa", qoaDecoded.format());
        assertEquals(44100, qoaDecoded.sampleRate());
        assertEquals(2, qoaDecoded.channelCount());
        assertEquals(8820, qoaDecoded.frameCount());
        assertPcmClose(stereo, qoaDecoded, 2e-4, 5e-3);

        float[][] mono8k = {sine(8000, 440, 0.2, 0.25)};
        EncodedAudio gsm = engine.encode(mono8k, 8000, "gsm");
        assertEquals("gsm", gsm.format());
        assertEquals("audio/x-gsm", gsm.mimeType());
        assertEquals(330, gsm.size(), "10 frames of 33 raw GSM bytes");
        AudioData speech = engine.decode(gsm.bytes(), "gsm");
        assertEquals("gsm", speech.format());
        assertEquals(8000, speech.sampleRate());
        assertEquals(1, speech.channelCount());
        assertEquals(1600, speech.frameCount());
        assertPcmClose(mono8k, speech, 0.02, 0.15);
    }

    @Test
    void encodesOggVorbisOpusAndWebm() {
        float[][] stereo44 = stereo44();
        EncodedAudio ogg = engine.encode(stereo44, 44100, "ogg", EncodeOptions.builder().quality(5).build());
        assertEquals("ogg", ogg.format());
        assertEquals("audio/ogg", ogg.mimeType());
        assertEquals("OggS", ascii(ogg.bytes(), 4));
        AudioData vorbis = engine.decode(ogg.bytes());
        assertEquals("oga", vorbis.format(), "decode reports Ogg Vorbis as oga; encode names it ogg");
        assertEquals(44100, vorbis.sampleRate());
        assertEquals(2, vorbis.channelCount());
        assertEquals(8820, vorbis.frameCount());
        assertPcmClose(stereo44, vorbis, 0.003, 0.02);

        float[][] mono48 = {sine(48000, 440, 0.2, 0.25)};
        EncodedAudio opus = engine.encode(mono48, 48000, "opus",
                EncodeOptions.builder().bitrate(64).complexity(5).application("audio").build());
        assertEquals("opus", opus.format());
        assertEquals("audio/ogg", opus.mimeType());
        assertEquals("OggS", ascii(opus.bytes(), 4));
        AudioData opusDecoded = engine.decode(opus.bytes());
        assertEquals("opus", opusDecoded.format());
        assertEquals(48000, opusDecoded.sampleRate());
        assertEquals(1, opusDecoded.channelCount());
        assertEquals(9600, opusDecoded.frameCount());
        assertPcmClose(mono48, opusDecoded, 0.05, 0.2);

        EncodedAudio webm = engine.encode(mono48, 48000, "webm",
                EncodeOptions.builder().bitrate(96).application("audio").build());
        assertEquals("webm", webm.format());
        assertEquals("audio/webm", webm.mimeType());
        byte[] webmBytes = webm.bytes();
        assertEquals((byte) 0x1a, webmBytes[0]);
        assertEquals((byte) 0x45, webmBytes[1]);
        assertEquals((byte) 0xdf, webmBytes[2]);
        assertEquals((byte) 0xa3, webmBytes[3]);
        assertTrue(new String(webmBytes, StandardCharsets.ISO_8859_1).contains("OpusHead"),
                "WebM muxes an Opus codec private header");
        assertFalse(Arrays.equals(webmBytes, opus.bytes()));
    }

    @Test
    void encodesDecodedAudioInATranscodePipeline() {
        AudioData original = engine.decode(TestFixtures.bytes("tone.wav"));
        EncodedAudio flac = Jaudio.encode(original, "flac");
        assertEquals("flac", flac.format());
        assertEquals("audio/flac", flac.mimeType());

        AudioData roundTrip = engine.decode(flac.bytes());
        assertEquals("flac", roundTrip.format());
        assertEquals(original.sampleRate(), roundTrip.sampleRate());
        assertEquals(original.channelCount(), roundTrip.channelCount());
        assertEquals(original.frameCount(), roundTrip.frameCount());
        float[][] expected = original.channels();
        assertPcmClose(expected, roundTrip, 2e-5, 3e-5);

        EncodedAudio wav = Jaudio.encode(original, "wav");
        assertArrayEquals(engine.encode(original, "wav").bytes(), wav.bytes());
        assertPcmClose(expected, engine.decode(wav.bytes()), 2e-5, 3e-5);
    }

    @Test
    void normalizesAliasesAndRejectsEncodersOutsideTheCoreBundle() {
        float[][] mono = {sine(44100, 440, 0.1, 0.25)};
        for (String hint : new String[]{"wav", "wave", " WAVE "}) {
            assertEquals("wav", engine.encode(mono, 44100, hint).format(), hint);
        }
        for (String hint : new String[]{"aiff", "aif", "AIFF"}) {
            assertEquals("aiff", engine.encode(mono, 44100, hint).format(), hint);
        }
        for (String hint : new String[]{"wv", "wavpack", " WV "}) {
            assertEquals("wv", engine.encode(mono, 44100, hint).format(), hint);
        }
        for (String hint : new String[]{"ogg", "oga", "vorbis", " OGG "}) {
            EncodedAudio ogg = engine.encode(mono, 44100, hint, EncodeOptions.builder().quality(1).build());
            assertEquals("ogg", ogg.format(), hint);
            assertEquals("audio/ogg", ogg.mimeType());
        }

        for (String missing : new String[]{"mp3", "aac", "m4a", "mp4", "alac", "not-a-codec"}) {
            UnsupportedFormatException error = assertThrows(UnsupportedFormatException.class,
                    () -> engine.encode(mono, 44100, missing), missing);
            assertTrue(error.getMessage().contains("encode format"), error.getMessage());
            assertTrue(error.getMessage().contains("flac"), "error lists available encoders");
        }
        UnsupportedFormatException staticError = assertThrows(UnsupportedFormatException.class,
                () -> Jaudio.encode(mono, 44100, "mp3"));
        assertTrue(staticError.getMessage().contains("mp3"));
    }

    @Test
    void validatesPcmInputsAndRecoversFromEncoderErrors() {
        float[][] stereo = stereo44();
        assertThrows(NullPointerException.class, () -> engine.encode((float[][]) null, 44100, "wav"));
        assertThrows(NullPointerException.class, () -> engine.encode((AudioData) null, "wav"));
        assertThrows(IllegalArgumentException.class, () -> engine.encode(new float[0][], 44100, "wav"));
        assertThrows(NullPointerException.class, () -> engine.encode(new float[][]{null}, 44100, "wav"));
        assertThrows(IllegalArgumentException.class, () -> engine.encode(new float[][]{{}}, 44100, "wav"));
        assertThrows(IllegalArgumentException.class, () -> engine.encode(
                new float[][]{{0.1f, 0.2f}, {0.1f}}, 44100, "wav"));
        assertThrows(IllegalArgumentException.class, () -> engine.encode(stereo, 0, "wav"));
        assertThrows(IllegalArgumentException.class, () -> engine.encode(stereo, -44100, "wav"));
        assertThrows(NullPointerException.class, () -> engine.encode(stereo, 44100, null));
        assertThrows(IllegalArgumentException.class, () -> engine.encode(stereo, 44100, "   "));

        // Upstream constraints flow through as JaudioException.
        JaudioException gsmRate = assertThrows(JaudioException.class,
                () -> engine.encode(stereo, 44100, "gsm"));
        assertTrue(gsmRate.getMessage().contains("8000"), gsmRate.getMessage());
        assertThrows(JaudioException.class, () -> engine.encode(stereo, 44100, "flac",
                EncodeOptions.builder().bitDepth(32).build()));

        // The isolate remains healthy after both Java-side and upstream-side rejections.
        assertTrue(engine.encode(stereo, 44100, "wav").size() > 0);
        assertEquals(8820, engine.decode(engine.encode(stereo, 44100, "wav").bytes()).frameCount());
    }

    @Test
    void encodeOptionsBuilderValidatesRangesAndValues() {
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().bitrate(0));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().quality(-0.1));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().quality(10.1));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().quality(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().bitDepth(8));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().compression(-1));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().compression(9));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().application("stream"));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().complexity(11));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().hybrid(0));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().extraProcessing(7));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().blockSamples(8));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().profile("x"));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().codec("vorbis"));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().tag("", "value"));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().tag("title", (String) null));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().tag("year", Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().tag("track", (Number) null));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder()
                .meta(Map.of("picture", new byte[]{1, 2})).build().toJson(44100));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().addMarker(-1, "x"));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().addRegion(0, 0, "x"));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().addChapter(-1, "x"));
        assertThrows(IllegalArgumentException.class, () -> EncodeOptions.builder().addChapter(Double.NaN, "x"));

        // Valid boundaries and the unmodifiable snapshot stay usable.
        EncodeOptions valid = EncodeOptions.builder()
                .bitrate(128).quality(10).bitDepth(24).compression(8).application(" Voip ")
                .complexity(10).hybrid(4).highQuality(true).veryHigh(false).fast(false)
                .extraProcessing(6).blockSamples(131072).profile("hev2").codec("ALAC")
                .tag("title", "jáudio").tag("year", 2026)
                .meta(Map.of("artist", "maxid", "comment", "line\n\"quoted\""))
                .addMarker(0, "start").addRegion(10, 20, "chorus").addChapter(1.5, "intro")
                .build();
        String json = valid.toJson(48000);
        assertTrue(json.contains("\"sampleRate\":48000"));
        assertTrue(json.contains("\"application\":\"voip\""));
        assertTrue(json.contains("\"codec\":\"alac\""));
        assertTrue(json.contains("\"title\":\"jáudio\""));
        assertTrue(json.contains("line\\n\\\"quoted\\\""));
        assertTrue(json.contains("\"markers\":[{\"sample\":0,\"label\":\"start\"}]"));
        assertTrue(valid.toJson(44100).contains("\"artist\":\"maxid\""));
    }

    @Test
    void writesTagsMarkersAndRegions() {
        float[][] stereo = stereo44();
        String title = "jáudio \"测试\"";
        EncodedOptionsHolder h = encodedWavWithMetadata(stereo, title);
        String wavText = new String(h.wav.bytes(), StandardCharsets.UTF_8);
        assertTrue(wavText.contains(title), "WAV metadata stores Unicode title");
        assertTrue(wavText.contains("maxid"));
        assertTrue(wavText.contains("verse"));
        assertTrue(wavText.contains("chorus"));
        assertTrue(h.wav.size() > h.untagged.size());
        AudioData wavDecoded = engine.decode(h.wav.bytes());
        assertEquals(8820, wavDecoded.frameCount());
        assertPcmClose(stereo, wavDecoded, 2e-5, 3e-5);

        float[][] mono48 = {sine(48000, 440, 0.2, 0.25)};
        EncodeOptions tags = EncodeOptions.builder().tag("title", "jáudio").tag("artist", "maxid").build();
        EncodedAudio opus = engine.encode(mono48, 48000, "opus", tags);
        assertTrue(new String(opus.bytes(), StandardCharsets.UTF_8).contains("jáudio"));
        assertEquals(9600, engine.decode(opus.bytes()).frameCount());
        EncodedAudio flac = engine.encode(stereo, 44100, "flac", tags);
        assertTrue(new String(flac.bytes(), StandardCharsets.UTF_8).contains("jáudio"));
        assertEquals(8820, engine.decode(flac.bytes()).frameCount());
        EncodedAudio wavPack = engine.encode(stereo, 44100, "wv", tags);
        assertTrue(new String(wavPack.bytes(), StandardCharsets.UTF_8).contains("jáudio"));
        assertEquals(8820, engine.decode(wavPack.bytes()).frameCount());
    }

    @Test
    void encodedAudioIsAnImmutableValueObject() {
        float[][] stereo = stereo44();
        EncodedAudio first = engine.encode(stereo, 44100, "wav");
        EncodedAudio second = engine.encode(stereo, 44100, "wav");
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertEquals("wav", first.format());
        assertEquals("audio/wav", first.mimeType());
        assertEquals(first.size(), first.bytes().length);
        assertEquals("EncodedAudio{format='wav', mimeType='audio/wav', bytes=" + first.size() + "}",
                first.toString());
        byte[] copy = first.bytes();
        copy[0] = 0;
        assertNotEquals(copy[0], first.bytes()[0]);
        assertArrayEquals(second.bytes(), first.bytes());
        assertThrows(IllegalArgumentException.class, () -> new EncodedAudio("wav", "audio/wav", new byte[0]));
        assertThrows(NullPointerException.class, () -> new EncodedAudio(null, "audio/wav", new byte[]{1}));
        assertNotEquals(first, engine.encode(stereo, 44100, "flac"));
    }

    @Test
    void serializesConcurrentEncodesOnOneEngine() throws Exception {
        float[][] stereo = stereo44();
        String[] formats = {"wav", "aiff", "caf", "flac"};
        byte[][] expected = new byte[formats.length][];
        for (int i = 0; i < formats.length; i++) {
            expected[i] = engine.encode(stereo, 44100, formats[i]).bytes();
        }
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int worker = t;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    assertTrue(go.await(10, TimeUnit.SECONDS));
                    for (int round = 0; round < 2; round++) {
                        for (int i = 0; i < formats.length; i++) {
                            EncodedAudio encoded = engine.encode(stereo, 44100, formats[i]);
                            assertArrayEquals(expected[i], encoded.bytes(), formats[i]);
                        }
                    }
                    return 1;
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            go.countDown();
            for (Future<Integer> future : futures) {
                assertEquals(1, future.get(60, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertArrayEquals(expected[0], engine.encode(stereo, 44100, "wav").bytes());
    }

    @Test
    void closedEngineRejectsEncoding() {
        float[][] mono = {sine(44100, 440, 0.1, 0.25)};
        JaudioEngine local = Jaudio.newEngine();
        assertTrue(local.encode(mono, 44100, "wav").size() > 0);
        local.close();
        assertThrows(IllegalStateException.class, () -> local.encode(mono, 44100, "wav"));
        assertThrows(IllegalStateException.class, () -> local.encode(mono, 44100, "wav", EncodeOptions.defaults()));
        assertThrows(IllegalStateException.class, () -> local.encode(Jaudio.decode(TestFixtures.bytes("tone.wav")), "wav"));
        local.close();
        assertTrue(engine.encode(mono, 44100, "wav").size() > 0);
    }

    // ------------------------------------------------------------------------------------

    private void assertRoundTrip(String format, float[][] pcm, int sampleRate, EncodeOptions options,
                                 String expectedFormat, String expectedMime, String decodedFormat,
                                 double rmseTolerance, double maxTolerance) {
        EncodedAudio encoded = options == null
                ? engine.encode(pcm, sampleRate, format)
                : engine.encode(pcm, sampleRate, format, options);
        assertEquals(expectedFormat, encoded.format());
        assertEquals(expectedMime, encoded.mimeType());
        assertTrue(encoded.size() > 0);
        assertEquals(encoded.size(), encoded.bytes().length);
        AudioData decoded = engine.decode(encoded.bytes());
        assertEquals(decodedFormat, decoded.format());
        assertEquals(sampleRate, decoded.sampleRate());
        assertEquals(pcm.length, decoded.channelCount());
        assertEquals(pcm[0].length, decoded.frameCount());
        assertPcmClose(pcm, decoded, rmseTolerance, maxTolerance);
    }

    private static void assertPcmClose(float[][] expected, AudioData decoded,
                                       double rmseTolerance, double maxTolerance) {
        for (int c = 0; c < expected.length; c++) {
            float[] actual = decoded.channel(c);
            double sumSquares = 0.0;
            double maxError = 0.0;
            for (int i = 0; i < expected[c].length; i++) {
                double error = Math.abs((double) actual[i] - expected[c][i]);
                sumSquares += error * error;
                maxError = Math.max(maxError, error);
            }
            double rmse = Math.sqrt(sumSquares / expected[c].length);
            int channel = c;
            double peakError = maxError;
            assertTrue(rmse <= rmseTolerance, () -> "channel " + channel + " RMSE " + rmse
                    + " exceeded " + rmseTolerance);
            assertTrue(peakError <= maxTolerance, () -> "channel " + channel + " max error " + peakError
                    + " exceeded " + maxTolerance);
        }
    }

    private EncodedOptionsHolder encodedWavWithMetadata(float[][] stereo, String title) {
        EncodedAudio untagged = engine.encode(stereo, 44100, "wav");
        EncodeOptions options = EncodeOptions.builder()
                .tag("title", title)
                .tag("artist", "maxid")
                .tag("year", 2026)
                .addMarker(100, "verse")
                .addRegion(200, 300, "chorus")
                .build();
        return new EncodedOptionsHolder(engine.encode(stereo, 44100, "wav", options), untagged);
    }

    private static final class EncodedOptionsHolder {
        final EncodedAudio wav;
        final EncodedAudio untagged;

        EncodedOptionsHolder(EncodedAudio wav, EncodedAudio untagged) {
            this.wav = wav;
            this.untagged = untagged;
        }
    }

    private static float[][] stereo44() {
        return new float[][]{
                sine(44100, 440, 0.2, 0.25),
                sine(44100, 660, 0.2, 0.2)
        };
    }

    private static float[] sine(int rate, double frequency, double seconds, double amplitude) {
        int frames = (int) Math.round(rate * seconds);
        float[] out = new float[frames];
        for (int i = 0; i < frames; i++) {
            out[i] = (float) (amplitude * Math.sin(2.0 * Math.PI * frequency * i / rate));
        }
        return out;
    }

    private static String ascii(byte[] data, int count) {
        return new String(data, 0, count, StandardCharsets.ISO_8859_1);
    }
}
