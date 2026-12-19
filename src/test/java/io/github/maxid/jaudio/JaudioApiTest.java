package io.github.maxid.jaudio;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class JaudioApiTest {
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
    void exposesTheExpectedCoreFormatSet() {
        Set<String> expected = new TreeSet<>(Arrays.asList(
                "aiff", "amr", "caf", "dff", "dsf", "flac", "gsm", "it", "mod",
                "mp3", "mpc", "oga", "opus", "qoa", "s3m", "tta", "wav", "wv", "xm"));
        assertEquals(expected, engine.supportedFormats());
        assertEquals(new ArrayList<>(expected), new ArrayList<>(engine.supportedFormats()), "sorted order");
        assertEquals(expected, Jaudio.supportedFormats());
        assertThrows(UnsupportedOperationException.class, () -> engine.supportedFormats().add("aac"));
    }

    @Test
    void detectsFormatSignaturesWithoutDecoding() {
        assertEquals(Optional.of("wav"), engine.detect(TestFixtures.bytes("tone.wav")));
        assertEquals(Optional.of("mp3"), engine.detect(TestFixtures.bytes("tone.mp3")));
        assertEquals(Optional.of("flac"), engine.detect(TestFixtures.bytes("tone.flac")));
        assertEquals(Optional.of("oga"), engine.detect(TestFixtures.bytes("tone.ogg")));
        assertEquals(Optional.of("opus"), engine.detect(TestFixtures.bytes("tone.opus")));
        assertEquals(Optional.of("dff"), engine.detect(TestFixtures.bytes("tone.dff")));
        assertEquals(Optional.of("m4a"), engine.detect(TestFixtures.bytes("unsupported.m4a")));
        assertEquals(Optional.empty(), engine.detect(new byte[0]));
        assertEquals(Optional.empty(), engine.detect("not audio at all".getBytes(StandardCharsets.UTF_8)));
        assertEquals(Optional.of("wav"), Jaudio.detect(TestFixtures.bytes("tone.wav")));
    }

    @Test
    void normalizesFormatAliasesAndCase() {
        byte[] ogg = TestFixtures.bytes("tone.ogg");
        AudioData auto = engine.decode(ogg);
        assertEquals("oga", auto.format());
        for (String hint : new String[]{"oga", "ogg", "vorbis", " OGG ", "\tOga\n"}) {
            AudioData hinted = engine.decode(ogg, hint);
            assertEquals("oga", hinted.format(), "hint: " + hint);
            assertEquals(auto, hinted, "hint: " + hint);
        }
        assertEquals("wv", engine.decode(TestFixtures.bytes("stereo16.wv"), "wavpack").format());
        assertEquals("wav", engine.decode(TestFixtures.bytes("tone.wav"), "WAVE").format());
        assertEquals("aiff", engine.decode(TestFixtures.bytes("tone.aiff"), "aif").format());
        assertEquals("aiff", engine.decode(TestFixtures.bytes("tone.aiff"), "AIFF").format());

        AudioData autoHint = engine.decode(TestFixtures.bytes("tone.wav"), null);
        AudioData blankHint = engine.decode(TestFixtures.bytes("tone.wav"), "   ");
        assertEquals("wav", autoHint.format());
        assertEquals(autoHint, blankHint);

        // Raw GSM frames carry no signature; they only decode with an explicit hint.
        byte[] gsm = TestFixtures.bytes("tone.gsm");
        JaudioException noSignature = assertThrows(JaudioException.class, () -> engine.decode(gsm));
        assertFalse(noSignature instanceof UnsupportedFormatException);
        assertTrue(noSignature.getMessage().contains("Unknown audio format"));
        AudioData decoded = engine.decode(gsm, "GSM");
        assertEquals("gsm", decoded.format());
        assertEquals(16000, decoded.frameCount());
        assertEquals(decoded, Jaudio.decode(gsm, "gsm"));
    }

    @Test
    void rejectsFormatsOutsideTheCoreBundle() {
        byte[] wav = TestFixtures.bytes("tone.wav");
        UnsupportedFormatException explicit = assertThrows(UnsupportedFormatException.class,
                () -> engine.decode(wav, "aac"));
        assertTrue(explicit.getMessage().contains("'aac'"));
        assertTrue(explicit.getMessage().contains("mp3"));
        assertThrows(UnsupportedFormatException.class, () -> engine.decode(wav, "not-a-codec"));

        byte[] m4a = TestFixtures.bytes("unsupported.m4a");
        UnsupportedFormatException detected = assertThrows(UnsupportedFormatException.class,
                () -> engine.decode(m4a));
        assertTrue(detected.getMessage().contains("No decoder for m4a"), detected.getMessage());
        UnsupportedFormatException hinted = assertThrows(UnsupportedFormatException.class,
                () -> engine.decode(m4a, "m4a"));
        assertTrue(hinted.getMessage().contains("'m4a'"), hinted.getMessage());
        assertThrows(UnsupportedFormatException.class, () -> Jaudio.decode(m4a));
    }

    @Test
    void reportsMalformedInputAndStaysUsable() {
        JaudioException empty = assertThrows(JaudioException.class, () -> engine.decode(new byte[0]));
        assertEquals("Input is empty", empty.getMessage());

        JaudioException garbage = assertThrows(JaudioException.class,
                () -> engine.decode("definitely not audio".getBytes(StandardCharsets.UTF_8)));
        assertTrue(garbage.getMessage().contains("Unknown audio format"), garbage.getMessage());

        byte[] wav = TestFixtures.bytes("tone.wav");
        assertThrows(JaudioException.class, () -> engine.decode(Arrays.copyOf(wav, 24)));
        assertThrows(JaudioException.class,
                () -> engine.decode("this is not a wave file".getBytes(StandardCharsets.UTF_8), "wav"));
        assertThrows(JaudioException.class, () -> engine.decode(TestFixtures.bytes("unsupported.m4a"), "wav"));

        assertThrows(NullPointerException.class, () -> engine.decode((byte[]) null));
        assertThrows(NullPointerException.class, () -> engine.decode((byte[]) null, "wav"));
        assertThrows(NullPointerException.class, () -> engine.detect(null));
        assertThrows(NullPointerException.class, () -> Jaudio.decode((byte[]) null));

        // Earlier rejected inputs must not poison the isolate or the decoder's lazy cache.
        AudioData recovered = engine.decode(wav);
        assertEquals(14400, recovered.frameCount());
    }

    @Test
    void readsPathsAndInputsStreamsWithoutClosingThem() throws IOException {
        byte[] flacBytes = TestFixtures.bytes("tone.flac");
        byte[] wavBytes = TestFixtures.bytes("tone.wav");
        Path flacPath = TestFixtures.path("tone.flac");
        Path wavPath = TestFixtures.path("tone.wav");

        AudioData expectedFlac = engine.decode(flacBytes);
        assertEquals(expectedFlac, engine.decode(flacPath));
        assertEquals(expectedFlac, Jaudio.decode(flacPath));
        assertEquals("wav", engine.decode(wavPath, "wave").format());
        assertEquals(engine.decode(wavBytes), Jaudio.decode(wavPath));

        TrackingInputStream tracked = new TrackingInputStream(flacBytes);
        AudioData fromStream = engine.decode(tracked);
        assertEquals(expectedFlac, fromStream);
        assertEquals(flacBytes.length, tracked.bytesRead.get());
        assertFalse(tracked.closed, "decode(InputStream) must not close the caller's stream");
        assertEquals("gsm", Jaudio.decode(new ByteArrayInputStream(TestFixtures.bytes("tone.gsm")), "gsm").format());
        assertEquals("flac", Jaudio.decode(new ByteArrayInputStream(flacBytes)).format());

        assertThrows(NullPointerException.class, () -> engine.decode((Path) null));
        assertThrows(NullPointerException.class, () -> engine.decode((Path) null, "wav"));
        assertThrows(NullPointerException.class, () -> engine.decode((InputStream) null));
        assertThrows(NullPointerException.class, () -> engine.decode((InputStream) null, "wav"));
        assertThrows(NullPointerException.class, () -> Jaudio.decode((Path) null));
        assertThrows(NullPointerException.class, () -> Jaudio.decode((InputStream) null));
        assertThrows(IOException.class, () -> engine.decode(flacPath.resolveSibling("missing-file.flac")));
    }

    @Test
    void producesExactPcmForLosslessPcmSources() throws IOException {
        byte[] wavBytes = TestFixtures.bytes("tone.wav");
        AudioData wav = engine.decode(wavBytes);

        // Parse the simple 16-bit little-endian PCM WAV fixture independently.
        int pos = 12;
        int dataStart = -1;
        int dataSize = -1;
        while (pos + 8 <= wavBytes.length) {
            String id = new String(wavBytes, pos, 4, StandardCharsets.ISO_8859_1);
            int size = (wavBytes[pos + 4] & 0xff) | ((wavBytes[pos + 5] & 0xff) << 8)
                    | ((wavBytes[pos + 6] & 0xff) << 16) | ((wavBytes[pos + 7] & 0xff) << 24);
            if (id.equals("data")) {
                dataStart = pos + 8;
                dataSize = size;
                break;
            }
            pos += 8 + size + (size & 1);
        }
        assertTrue(dataStart > 0 && dataSize > 0, "fixture must have a data chunk");
        assertEquals(14400 * 2 * 2, dataSize);

        float[][] expected = new float[2][14400];
        int p = dataStart;
        for (int frame = 0; frame < 14400; frame++) {
            for (int c = 0; c < 2; c++) {
                short value = (short) ((wavBytes[p] & 0xff) | (wavBytes[p + 1] << 8));
                p += 2;
                expected[c][frame] = value / 32768.0f;
            }
        }
        assertArrayEquals(expected[0], wav.channel(0), 0.0f, "left WAV channel");
        assertArrayEquals(expected[1], wav.channel(1), 0.0f, "right WAV channel");

        // The lossless fixtures were encoded from the same PCM source, so their floats match bit-for-bit.
        for (String fixture : new String[]{"tone.flac", "tone.aiff", "tone.caf"}) {
            AudioData lossless = engine.decode(TestFixtures.bytes(fixture));
            assertArrayEquals(wav.channel(0), lossless.channel(0), 0.0f, fixture + " left");
            assertArrayEquals(wav.channel(1), lossless.channel(1), 0.0f, fixture + " right");
        }
    }

    @Test
    void audioDataIsAnImmutableValueObject() {
        byte[] wav = TestFixtures.bytes("tone.wav");
        AudioData audio = engine.decode(wav);
        AudioData second = engine.decode(wav);
        assertEquals(audio, second);
        assertEquals(audio.hashCode(), second.hashCode());
        assertEquals("AudioData{format='wav', sampleRate=48000, channels=2, frames=14400}", audio.toString());

        float[] firstChannel = audio.channel(0);
        float original = firstChannel[10];
        firstChannel[10] = 123.456f;
        assertEquals(original, audio.channel(0)[10]);

        float[][] allChannels = audio.channels();
        float rightOriginal = audio.channel(1)[10];
        allChannels[1][10] = -999.0f;
        allChannels[0] = null;
        assertEquals(rightOriginal, audio.channel(1)[10]);
        assertNotNull(audio.channel(0));
        assertNotEquals(audio.channel(0)[100], audio.channel(1)[100]);

        float[] interleaved = audio.interleaved();
        assertEquals(2 * 14400, interleaved.length);
        for (int frame : new int[]{0, 1, 7, 100, 14399}) {
            assertEquals(audio.channel(0)[frame], interleaved[frame * 2]);
            assertEquals(audio.channel(1)[frame], interleaved[frame * 2 + 1]);
        }
        assertThrows(IndexOutOfBoundsException.class, () -> audio.channel(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> audio.channel(2));

        // Equal values mean equality, not just reference identity.
        assertNotEquals(audio, engine.decode(TestFixtures.bytes("tone.mp3")));
    }

    @Test
    void serializesConcurrentDecodesOnOneEngine() throws Exception {
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        String[][] jobs = {
                {"tone.wav", "14400"}, {"tone.mp3", "13230"}, {"tone.flac", "14400"},
                {"tone.ogg", "13230"}, {"tone.opus", "14400"}, {"stereo16.tta", "24000"},
                {"stereo16.wv", "24000"}, {"tone.aiff", "14400"}
        };
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int worker = t;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    assertTrue(go.await(10, TimeUnit.SECONDS));
                    int decoded = 0;
                    for (int round = 0; round < 3; round++) {
                        for (int j = worker; j < jobs.length; j += threads) {
                            AudioData audio = engine.decode(TestFixtures.bytes(jobs[j][0]));
                            assertEquals(Integer.parseInt(jobs[j][1]), audio.frameCount(), jobs[j][0]);
                            decoded++;
                        }
                    }
                    return decoded;
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "workers should be ready");
            go.countDown();
            int total = 0;
            for (Future<Integer> future : futures) {
                total += future.get(60, TimeUnit.SECONDS);
            }
            assertEquals(threads * 3 * (jobs.length / threads), total);
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(14400, engine.decode(TestFixtures.bytes("tone.wav")).frameCount());
    }

    @Test
    void enginesAreIndependentCloseableAndReleaseNativeResources() throws Exception {
        byte[] wav = TestFixtures.bytes("tone.wav");
        Path wavPath = TestFixtures.path("tone.wav");
        AudioData expected = engine.decode(wav);

        JaudioEngine local = Jaudio.newEngine();
        assertFalse(local.isClosed());
        assertEquals(expected, local.decode(wav));
        assertEquals(Optional.of("wav"), local.detect(wav));
        local.close();
        assertTrue(local.isClosed());
        local.close(); // idempotent
        assertThrows(IllegalStateException.class, () -> local.decode(wav));
        assertThrows(IllegalStateException.class, () -> local.decode(wav, "wav"));
        assertThrows(IllegalStateException.class, () -> local.detect(wav));
        assertThrows(IllegalStateException.class, () -> local.decode(wavPath));
        assertThrows(IllegalStateException.class, () -> local.decode((InputStream) new ByteArrayInputStream(wav)));

        // Closing one engine does not disturb other engines.
        assertEquals(expected, engine.decode(wav));
        assertEquals(expected, Jaudio.decode(wav));

        try (JaudioEngine first = Jaudio.newEngine(); JaudioEngine second = Jaudio.newEngine()) {
            ExecutorService pair = Executors.newFixedThreadPool(2);
            try {
                Future<AudioData> a = pair.submit(() -> first.decode(TestFixtures.bytes("tone.flac")));
                Future<AudioData> b = pair.submit(() -> second.decode(TestFixtures.bytes("tone.mp3")));
                assertEquals("flac", a.get(30, TimeUnit.SECONDS).format());
                assertEquals("mp3", b.get(30, TimeUnit.SECONDS).format());
            } finally {
                pair.shutdownNow();
                assertTrue(pair.awaitTermination(10, TimeUnit.SECONDS));
            }
        }
    }

    private static final class TrackingInputStream extends InputStream {
        private final ByteArrayInputStream delegate;
        final AtomicInteger bytesRead = new AtomicInteger();
        boolean closed;

        TrackingInputStream(byte[] data) {
            this.delegate = new ByteArrayInputStream(data);
        }

        @Override
        public int read() {
            int value = delegate.read();
            if (value >= 0) {
                bytesRead.incrementAndGet();
            }
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) {
            int count = delegate.read(buffer, offset, length);
            if (count > 0) {
                bytesRead.addAndGet(count);
            }
            return count;
        }

        @Override
        public void close() {
            closed = true;
        }
    }
}
