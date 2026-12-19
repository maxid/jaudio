package io.github.maxid.jaudio.benchmarks;

import com.caoccao.javet.interop.V8Host;
import com.caoccao.javet.interop.V8Runtime;
import com.sun.management.OperatingSystemMXBean;
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.EncodeOptions;
import io.github.maxid.jaudio.EncodedAudio;
import io.github.maxid.jaudio.Jaudio;
import io.github.maxid.jaudio.JaudioEngine;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dependency-free benchmark harness for jaudio. Run through benchmarks/run-benchmarks.sh.
 * It writes environment.json, stress-results.json and concurrency-results.json.
 */
@SuppressWarnings("deprecation")
public final class JaudioBenchmarks {
    private static final int[] CONCURRENCY_LEVELS = {1, 2, 4, 8};
    private static final Pattern UPTIME = Pattern.compile(
            "load averages?:\\s*([0-9.]+)[, ]+([0-9.]+)[, ]+([0-9.]+)");
    private static final double[] PERCENTILES = {50, 95, 99};

    private final Path fixtures;
    private final Path output;
    private final int formatMs;
    private final int mixedMs;
    private final int rounds;
    private final int targetMs;
    private final List<FormatCase> formats;

    private JaudioBenchmarks(Path fixtures, Path output, int formatMs, int mixedMs,
                             int rounds, int targetMs) {
        this.fixtures = fixtures;
        this.output = output;
        this.formatMs = formatMs;
        this.mixedMs = mixedMs;
        this.rounds = rounds;
        this.targetMs = targetMs;
        this.formats = Arrays.asList(
                new FormatCase("wav", "tone.wav", null),
                new FormatCase("mp3", "tone.mp3", null),
                new FormatCase("flac", "tone.flac", null),
                new FormatCase("ogg-vorbis", "tone.ogg", null),
                new FormatCase("opus", "tone.opus", null),
                new FormatCase("aiff", "tone.aiff", null),
                new FormatCase("caf", "tone.caf", null),
                new FormatCase("qoa", "tone.qoa", null),
                new FormatCase("amr", "tone-wb.amr", null),
                new FormatCase("gsm", "tone.gsm", "gsm"),
                new FormatCase("wavpack", "stereo16.wv", null),
                new FormatCase("tta", "stereo16.tta", null),
                new FormatCase("mpc", "standard.mpc", null),
                new FormatCase("dsf", "tone.dsf", null),
                new FormatCase("dff", "tone.dff", null),
                new FormatCase("mod", "test.mod", null)
        );
    }

    public static void main(String[] args) throws Exception {
        String mode = "all";
        Path fixtures = Paths.get("src/test/resources/fixtures");
        Path output = Paths.get("benchmarks/results");
        int formatMs = 2000;
        int mixedMs = 15000;
        int rounds = 3;
        int targetMs = 1200;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--mode": mode = args[++i]; break;
                case "--fixtures": fixtures = Paths.get(args[++i]); break;
                case "--out": output = Paths.get(args[++i]); break;
                case "--format-ms": formatMs = Integer.parseInt(args[++i]); break;
                case "--mixed-ms": mixedMs = Integer.parseInt(args[++i]); break;
                case "--rounds": rounds = Integer.parseInt(args[++i]); break;
                case "--target-ms": targetMs = Integer.parseInt(args[++i]); break;
                default: throw new IllegalArgumentException("Unknown argument: " + arg);
            }
        }
        JaudioBenchmarks bench = new JaudioBenchmarks(fixtures, output, formatMs, mixedMs, rounds, targetMs);
        Files.createDirectories(output);
        if (mode.equals("all") || mode.equals("environment")) {
            Map<String, Object> env = bench.collectEnvironment();
            writeJson(output.resolve("environment.json"), env);
            System.out.println("[environment] " + env.get("cpuModel") + " / " + env.get("logicalProcessors")
                    + " logical CPUs / " + env.get("osName") + " / " + env.get("javaVersion"));
        }
        if (mode.equals("all") || mode.equals("stress")) {
            Map<String, Object> stress = bench.runStress();
            writeJson(output.resolve("stress-results.json"), stress);
        }
        if (mode.equals("all") || mode.equals("concurrency")) {
            Map<String, Object> concurrency = bench.runConcurrency();
            writeJson(output.resolve("concurrency-results.json"), concurrency);
        }
        if (mode.equals("all") || mode.equals("encode-stress") || mode.equals("encode")) {
            Map<String, Object> encodeStress = bench.runEncodeStress();
            writeJson(output.resolve("encode-stress-results.json"), encodeStress);
        }
        if (mode.equals("all") || mode.equals("encode-concurrency") || mode.equals("encode")) {
            Map<String, Object> encodeConcurrency = bench.runEncodeConcurrency();
            writeJson(output.resolve("encode-concurrency-results.json"), encodeConcurrency);
        }
    }

    // ------------------------------------------------------------------------------------
    // Environment

    private Map<String, Object> collectEnvironment() throws Exception {
        Map<String, Object> env = map();
        env.put("generatedAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        env.put("jaudioVersion", implementationVersion());
        env.put("osName", System.getProperty("os.name"));
        env.put("osVersion", System.getProperty("os.version"));
        env.put("osArch", System.getProperty("os.arch"));
        env.put("cpuModel", cpuModel());
        env.put("logicalProcessors", Runtime.getRuntime().availableProcessors());
        env.put("physicalMemoryBytes", operatingSystem().getTotalPhysicalMemorySize());
        env.put("freePhysicalMemoryAtStartBytes", operatingSystem().getFreePhysicalMemorySize());
        env.put("javaVersion", System.getProperty("java.version"));
        env.put("javaVendor", System.getProperty("java.vendor"));
        env.put("javaVm", System.getProperty("java.vm.name"));
        env.put("jvmMaxHeapBytes", Runtime.getRuntime().maxMemory());
        env.put("javetVersion", V8Host.getV8Instance().getJavetVersion());
        String v8;
        try (V8Runtime runtime = V8Host.getV8Instance().createV8Runtime()) {
            v8 = runtime.getVersion();
        }
        env.put("v8Version", v8);
        env.put("upstreamPackage", "@audio/decode");
        env.put("upstreamVersion", "4.4.0");
        env.put("upstreamCommit", "58c36d894fb2f59e0d943d61f1b584d2777db7a2");
        env.put("encodeUpstream", mapOf(
                "package", "@audio/encode",
                "version", "1.13.0",
                "commit", "ec691796d760d1f5481d0a7499ff42b75c3e7fc0"));
        env.put("loadAveragesBefore", loadAverages());
        env.put("benchmarkConfig", mapOf(
                "stressFormatDurationMs", formatMs,
                "stressMixedDurationMs", mixedMs,
                "concurrencyRounds", rounds,
                "concurrencyTargetMs", targetMs,
                "samplerIntervalMs", 250
        ));
        return env;
    }

    private static String implementationVersion() {
        Package pkg = Jaudio.class.getPackage();
        String version = pkg == null ? null : pkg.getImplementationVersion();
        return version == null ? "4.5.0" : version;
    }

    private static String cpuModel() {
        String brand = commandOutput("sysctl", "-n", "machdep.cpu.brand_string");
        if (brand != null && !brand.isEmpty()) {
            return brand;
        }
        String lscpu = commandOutput("lscpu");
        if (lscpu != null) {
            for (String line : lscpu.split("\\R")) {
                if (line.startsWith("Model name:")) {
                    return line.substring("Model name:".length()).trim();
                }
            }
        }
        return System.getProperty("os.arch", "unknown");
    }

    // ------------------------------------------------------------------------------------
    // Stress test

    private Map<String, Object> runStress() throws Exception {
        System.out.println("[stress] preparing fixtures and warming up...");
        List<PreparedCase> cases = new ArrayList<>();
        for (FormatCase fc : formats) {
            byte[] bytes = Files.readAllBytes(fixtures.resolve(fc.fixture));
            cases.add(new PreparedCase(fc, bytes));
        }
        List<Double> loadBefore = loadAverages();
        Map<String, Object> stress = map();
        stress.put("generatedAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        stress.put("config", mapOf(
                "formatDurationMs", formatMs,
                "mixedDurationMs", mixedMs,
                "warmupDecodesPerFormat", 3,
                "samplerIntervalMs", 500
        ));
        stress.put("loadAveragesBefore", loadBefore);

        long heapStart = usedHeapBytes();
        long rssStart = rssBytes();
        boolean rssAvailable = rssStart > 0;
        long committedStart = operatingSystem().getCommittedVirtualMemorySize();
        long freePhysicalStart = operatingSystem().getFreePhysicalMemorySize();
        SystemSampler sampler = new SystemSampler(250, rssAvailable);
        sampler.start();
        List<Map<String, Object>> formatResults = new ArrayList<>();
        try (JaudioEngine engine = new JaudioEngine()) {
            for (PreparedCase pc : cases) {
                for (int w = 0; w < 3; w++) {
                    decodeAndCheck(engine, pc);
                }
            }

            for (PreparedCase pc : cases) {
                Map<String, Object> result = measureFormat(engine, pc);
                formatResults.add(result);
                System.out.printf(Locale.ROOT, "[stress] %-12s %7.1f decodes/s  p50 %.3f ms  p99 %.3f ms  %.1fx realtime%n",
                        pc.fc.format, result.get("decodesPerSecond"), result.get("p50LatencyMs"),
                        result.get("p99LatencyMs"), result.get("audioSecondsPerSecond"));
            }
            Map<String, Object> mixed = measureMixed(engine, cases);
            stress.put("mixed", mixed);
            System.out.printf(Locale.ROOT, "[stress] mixed        %7.1f decodes/s  %d decodes  %d errors%n",
                    mixed.get("decodesPerSecond"), mixed.get("decodes"), mixed.get("errors"));
        }
        sampler.stop();
        long heapEnd = usedHeapBytes();
        long rssEnd = rssBytes();
        long committedEnd = operatingSystem().getCommittedVirtualMemorySize();
        long freePhysicalEnd = operatingSystem().getFreePhysicalMemorySize();
        stress.put("formats", formatResults);
        stress.put("system", sampler.summary());
        stress.put("loadAveragesAfter", loadAverages());
        Map<String, Object> memory = mapOf(
                "heapUsedStartBytes", heapStart,
                "heapUsedEndBytes", heapEnd,
                "heapUsedAfterGcBytes", heapAfterGcBytes(),
                "processCommittedVirtualMemoryStartBytes", committedStart,
                "processCommittedVirtualMemoryEndBytes", committedEnd,
                "systemFreePhysicalMemoryStartBytes", freePhysicalStart,
                "systemFreePhysicalMemoryEndBytes", freePhysicalEnd
        );
        if (rssAvailable) {
            memory.put("rssStartBytes", rssStart);
            memory.put("rssEndBytes", rssEnd);
            memory.put("rssPeakSampledBytes", sampler.peakRssBytes());
        }
        stress.put("memory", memory);
        return stress;
    }

    private Map<String, Object> measureFormat(JaudioEngine engine, PreparedCase pc) throws Exception {
        long[] latencies = new long[256];
        int count = 0;
        int errors = 0;
        long loopStart = System.nanoTime();
        long limitNs = TimeUnit.MILLISECONDS.toNanos(formatMs);
        while (System.nanoTime() - loopStart < limitNs) {
            if (count == latencies.length) {
                latencies = Arrays.copyOf(latencies, latencies.length * 2);
            }
            long t0 = System.nanoTime();
            AudioData audio = engine.decode(pc.bytes, pc.fc.hint);
            long t1 = System.nanoTime();
            latencies[count++] = t1 - t0;
            if (!verify(audio, pc.fingerprint)) {
                errors++;
            }
        }
        long wallNs = System.nanoTime() - loopStart;
        double wallSec = wallNs / 1_000_000_000.0;
        long[] used = Arrays.copyOf(latencies, count);
        Map<String, Object> result = baseStats(used, wallNs, errors);
        result.put("format", pc.fc.format);
        result.put("fixture", pc.fc.fixture);
        result.put("inputBytes", pc.bytes.length);
        result.put("sampleRate", pc.fingerprint.sampleRate);
        result.put("channels", pc.fingerprint.channels);
        result.put("frames", pc.fingerprint.frames);
        result.put("audioSecondsPerDecode", round(pc.fingerprint.durationSeconds(), 4));
        result.put("decodesPerSecond", round(count / wallSec, 2));
        result.put("audioSecondsPerSecond", round(count * pc.fingerprint.durationSeconds() / wallSec, 1));
        result.put("encodedMBps", round(count * (double) pc.bytes.length / 1_000_000.0 / wallSec, 3));
        return result;
    }

    private Map<String, Object> measureMixed(JaudioEngine engine, List<PreparedCase> cases) {
        long[] latencies = new long[1024];
        int count = 0;
        int errors = 0;
        double audioSeconds = 0.0;
        long inputBytes = 0;
        Map<String, Integer> counts = new LinkedHashMap<>();
        long start = System.nanoTime();
        long limitNs = TimeUnit.MILLISECONDS.toNanos(mixedMs);
        int cursor = 0;
        while (System.nanoTime() - start < limitNs) {
            PreparedCase pc = cases.get(cursor++ % cases.size());
            if (count == latencies.length) {
                latencies = Arrays.copyOf(latencies, latencies.length * 2);
            }
            long t0 = System.nanoTime();
            AudioData audio = engine.decode(pc.bytes, pc.fc.hint);
            long t1 = System.nanoTime();
            latencies[count++] = t1 - t0;
            if (!verify(audio, pc.fingerprint)) {
                errors++;
            }
            counts.merge(pc.fc.format, 1, Integer::sum);
            audioSeconds += pc.fingerprint.durationSeconds();
            inputBytes += pc.bytes.length;
        }
        long wallNs = System.nanoTime() - start;
        double wallSec = wallNs / 1_000_000_000.0;
        Map<String, Object> result = baseStats(Arrays.copyOf(latencies, count), wallNs, errors);
        result.put("durationMs", round(wallNs / 1_000_000.0, 1));
        result.put("decodes", count);
        result.put("decodesPerSecond", round(count / wallSec, 2));
        result.put("audioSeconds", round(audioSeconds, 2));
        result.put("audioSecondsPerSecond", round(audioSeconds / wallSec, 1));
        result.put("encodedBytes", inputBytes);
        result.put("encodedMBps", round(inputBytes / 1_000_000.0 / wallSec, 3));
        result.put("countsByFormat", counts);
        return result;
    }

    private static Map<String, Object> baseStats(long[] latencyNs, long wallNs, int errors) {
        long[] sorted = latencyNs.clone();
        Arrays.sort(sorted);
        double mean = 0.0;
        long sumNs = 0;
        for (long value : latencyNs) {
            sumNs += value;
        }
        mean = latencyNs.length == 0 ? 0.0 : sumNs / (double) latencyNs.length / 1_000_000.0;
        Map<String, Object> r = map();
        r.put("iterations", latencyNs.length);
        r.put("errors", errors);
        r.put("wallMs", round(wallNs / 1_000_000.0, 1));
        r.put("meanLatencyMs", round(mean, 4));
        r.put("p50LatencyMs", round(percentileMs(sorted, 50), 4));
        r.put("p95LatencyMs", round(percentileMs(sorted, 95), 4));
        r.put("p99LatencyMs", round(percentileMs(sorted, 99), 4));
        r.put("maxLatencyMs", round(sorted.length == 0 ? 0.0 : sorted[sorted.length - 1] / 1_000_000.0, 4));
        return r;
    }

    private static double percentileMs(long[] sorted, double percentile) {
        if (sorted.length == 0) {
            return 0.0;
        }
        int index = (int) Math.ceil(percentile / 100.0 * sorted.length) - 1;
        index = Math.max(0, Math.min(sorted.length - 1, index));
        return sorted[index] / 1_000_000.0;
    }

    // ------------------------------------------------------------------------------------
    // Concurrency test

    private Map<String, Object> runConcurrency() throws Exception {
        byte[] bytes = Files.readAllBytes(fixtures.resolve("tone.flac"));
        List<Double> loadBefore = loadAverages();
        Fingerprint expected;
        double singleDecodeMeanMs;
        int perThreadIterations;
        try (JaudioEngine engine = new JaudioEngine()) {
            AudioData first = engine.decode(bytes);
            expected = Fingerprint.of(first);
            for (int i = 0; i < 8; i++) {
                decodeAndCheck(engine, new PreparedCase(new FormatCase("flac", "tone.flac", null), bytes));
            }
            int samples = 25;
            long t0 = System.nanoTime();
            for (int i = 0; i < samples; i++) {
                AudioData audio = engine.decode(bytes);
                if (!verify(audio, expected)) {
                    throw new IllegalStateException("FLAC calibration decode returned unexpected PCM");
                }
            }
            singleDecodeMeanMs = (System.nanoTime() - t0) / 1e6 / samples;
        }
        perThreadIterations = (int) Math.max(20, Math.min(5000,
                Math.round(targetMs / Math.max(0.05, singleDecodeMeanMs))));
        System.out.printf(Locale.ROOT,
                "[concurrency] flac calibration %.3f ms/decode -> %d iterations per thread, %d rounds%n",
                singleDecodeMeanMs, perThreadIterations, rounds);

        Map<String, Object> concurrency = map();
        concurrency.put("generatedAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        concurrency.put("fixture", "tone.flac");
        concurrency.put("decodedFormat", "flac");
        concurrency.put("loadAveragesBefore", loadBefore);
        concurrency.put("calibration", mapOf(
                "singleDecodeMeanMs", round(singleDecodeMeanMs, 4),
                "perThreadIterations", perThreadIterations,
                "targetPerThreadMs", targetMs,
                "rounds", rounds,
                "availableProcessors", Runtime.getRuntime().availableProcessors()
        ));

        List<Map<String, Object>> configs = new ArrayList<>();
        double baseline = 0.0;
        for (int threads : CONCURRENCY_LEVELS) {
            if (threads > 1 && threads > Runtime.getRuntime().availableProcessors()) {
                continue;
            }
            List<Map<String, Object>> roundResults = new ArrayList<>();
            for (int round = 0; round < rounds; round++) {
                Map<String, Object> rr = runConcurrentRound(threads, perThreadIterations, bytes, expected);
                roundResults.add(rr);
                System.out.printf(Locale.ROOT, "[concurrency] %d thread(s) round %d: %.2f decodes/s, wall %.1f ms%n",
                        threads, round + 1, rr.get("decodesPerSecond"), rr.get("wallMs"));
            }
            Map<String, Object> cfg = summarizeConfig(threads, perThreadIterations, roundResults);
            if (threads == 1) {
                baseline = (Double) cfg.get("medianDecodesPerSecond");
            }
            cfg.put("baselineDecodesPerSecond", round(baseline, 2));
            cfg.put("speedup", round((Double) cfg.get("medianDecodesPerSecond") / baseline, 2));
            cfg.put("efficiencyPercent", round((Double) cfg.get("speedup") / threads * 100.0, 1));
            configs.add(cfg);
        }
        concurrency.put("configs", configs);

        int sharedIterations = Math.max(10, perThreadIterations / 4);
        Map<String, Object> shared = runSharedEngineRound(8, sharedIterations, bytes, expected);
        shared.put("perThreadIterations", sharedIterations);
        concurrency.put("sharedEngine", shared);
        System.out.printf(Locale.ROOT, "[concurrency] shared engine 8 threads: %.2f decodes/s, %d errors%n",
                shared.get("decodesPerSecond"), shared.get("errors"));
        concurrency.put("loadAveragesAfter", loadAverages());
        return concurrency;
    }

    private Map<String, Object> runConcurrentRound(int threads, int iterations, byte[] bytes,
                                                   Fingerprint expected) throws Exception {
        List<JaudioEngine> engines = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int t = 0; t < threads; t++) {
                engines.add(new JaudioEngine());
            }
            for (JaudioEngine engine : engines) {
                for (int w = 0; w < 4; w++) {
                    if (!verify(engine.decode(bytes), expected)) {
                        throw new IllegalStateException("Warm-up FLAC decode returned unexpected PCM");
                    }
                }
            }
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger errors = new AtomicInteger();
            List<Future<long[]>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final JaudioEngine engine = engines.get(t);
                futures.add(pool.submit(() -> {
                    long[] latencies = new long[iterations];
                    ready.countDown();
                    start.await();
                    for (int i = 0; i < iterations; i++) {
                        long t0 = System.nanoTime();
                        AudioData audio = engine.decode(bytes);
                        long t1 = System.nanoTime();
                        latencies[i] = t1 - t0;
                        if (!verify(audio, expected)) {
                            errors.incrementAndGet();
                        }
                    }
                    return latencies;
                }));
            }
            ready.await(30, TimeUnit.SECONDS);
            SystemSampler sampler = new SystemSampler(250, false);
            sampler.start();
            long t0 = System.nanoTime();
            start.countDown();
            long[] all = new long[threads * iterations];
            int offset = 0;
            for (Future<long[]> future : futures) {
                long[] partial = future.get(120, TimeUnit.SECONDS);
                System.arraycopy(partial, 0, all, offset, partial.length);
                offset += partial.length;
            }
            long wallNs = System.nanoTime() - t0;
            sampler.stop();
            Map<String, Object> result = baseStats(all, wallNs, errors.get());
            result.put("threads", threads);
            result.put("decodesPerSecond", round(all.length / (wallNs / 1_000_000_000.0), 2));
            result.put("system", sampler.summary());
            result.put("loadAveragesAfter", loadAverages());
            return result;
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
            for (JaudioEngine engine : engines) {
                engine.close();
            }
        }
    }

    private Map<String, Object> summarizeConfig(int threads, int iterations,
                                                List<Map<String, Object>> roundResults) {
        List<Double> throughputs = new ArrayList<>();
        List<Double> wallMs = new ArrayList<>();
        List<Double> p50s = new ArrayList<>();
        List<Double> p95s = new ArrayList<>();
        List<Double> p99s = new ArrayList<>();
        List<Double> cpuAvg = new ArrayList<>();
        List<Double> cpuMax = new ArrayList<>();
        List<Double> procAvg = new ArrayList<>();
        List<Double> procMax = new ArrayList<>();
        List<Double> loadAvg = new ArrayList<>();
        int errors = 0;
        for (Map<String, Object> round : roundResults) {
            throughputs.add((Double) round.get("decodesPerSecond"));
            wallMs.add((Double) round.get("wallMs"));
            p50s.add((Double) round.get("p50LatencyMs"));
            p95s.add((Double) round.get("p95LatencyMs"));
            p99s.add((Double) round.get("p99LatencyMs"));
            errors += (Integer) round.get("errors");
            @SuppressWarnings("unchecked")
            Map<String, Object> system = (Map<String, Object>) round.get("system");
            addIfNumber(cpuAvg, system.get("avgSystemCpuPercent"));
            addIfNumber(cpuMax, system.get("maxSystemCpuPercent"));
            addIfNumber(procAvg, system.get("avgProcessCpuPercent"));
            addIfNumber(procMax, system.get("maxProcessCpuPercent"));
            addIfNumber(loadAvg, system.get("avgLoad1m"));
        }
        Map<String, Object> cfg = map();
        cfg.put("threads", threads);
        cfg.put("perThreadIterations", iterations);
        cfg.put("totalDecodesPerRound", threads * iterations);
        cfg.put("rounds", roundResults);
        cfg.put("medianDecodesPerSecond", round(median(throughputs), 2));
        cfg.put("minDecodesPerSecond", round(Collections.min(throughputs), 2));
        cfg.put("maxDecodesPerSecond", round(Collections.max(throughputs), 2));
        cfg.put("medianWallMs", round(median(wallMs), 1));
        cfg.put("medianP50LatencyMs", round(median(p50s), 4));
        cfg.put("medianP95LatencyMs", round(median(p95s), 4));
        cfg.put("medianP99LatencyMs", round(median(p99s), 4));
        cfg.put("errors", errors);
        cfg.put("avgSystemCpuPercent", round(mean(cpuAvg), 1));
        cfg.put("maxSystemCpuPercent", round(max(cpuMax), 1));
        cfg.put("avgProcessCpuPercent", round(mean(procAvg), 1));
        cfg.put("maxProcessCpuPercent", round(max(procMax), 1));
        cfg.put("avgLoad1mDuring", round(mean(loadAvg), 2));
        return cfg;
    }

    private Map<String, Object> runSharedEngineRound(int threads, int iterations, byte[] bytes,
                                                     Fingerprint expected) throws Exception {
        JaudioEngine engine = new JaudioEngine();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int w = 0; w < 8; w++) {
                if (!verify(engine.decode(bytes), expected)) {
                    throw new IllegalStateException("Warm-up FLAC decode returned unexpected PCM");
                }
            }
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger errors = new AtomicInteger();
            List<Future<long[]>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                futures.add(pool.submit(() -> {
                    long[] latencies = new long[iterations];
                    ready.countDown();
                    start.await();
                    for (int i = 0; i < iterations; i++) {
                        long t0 = System.nanoTime();
                        AudioData audio = engine.decode(bytes);
                        long t1 = System.nanoTime();
                        latencies[i] = t1 - t0;
                        if (!verify(audio, expected)) {
                            errors.incrementAndGet();
                        }
                    }
                    return latencies;
                }));
            }
            ready.await(30, TimeUnit.SECONDS);
            SystemSampler sampler = new SystemSampler(250, false);
            sampler.start();
            long t0 = System.nanoTime();
            start.countDown();
            long[] all = new long[threads * iterations];
            int offset = 0;
            for (Future<long[]> future : futures) {
                long[] partial = future.get(120, TimeUnit.SECONDS);
                System.arraycopy(partial, 0, all, offset, partial.length);
                offset += partial.length;
            }
            long wallNs = System.nanoTime() - t0;
            sampler.stop();
            Map<String, Object> result = baseStats(all, wallNs, errors.get());
            result.put("threads", threads);
            result.put("totalDecodes", all.length);
            result.put("decodesPerSecond", round(all.length / (wallNs / 1_000_000_000.0), 2));
            result.put("system", sampler.summary());
            result.put("loadAveragesAfter", loadAverages());
            return result;
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
            engine.close();
        }
    }

    // ------------------------------------------------------------------------------------
    // Encode stress + concurrency

    private Map<String, Object> runEncodeStress() throws Exception {
        System.out.println("[encode-stress] preparing PCM inputs and warming up...");
        List<EncodeWorkload> workloads;
        try (JaudioEngine setup = new JaudioEngine()) {
            workloads = prepareEncodeWorkloads(setup);
        }
        List<Double> loadBefore = loadAverages();
        long heapStart = usedHeapBytes();
        long rssStart = rssBytes();
        boolean rssAvailable = rssStart > 0;
        long committedStart = operatingSystem().getCommittedVirtualMemorySize();
        long freePhysicalStart = operatingSystem().getFreePhysicalMemorySize();
        Map<String, Object> result = map();
        result.put("generatedAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        result.put("config", mapOf(
                "formatDurationMs", formatMs,
                "mixedDurationMs", mixedMs,
                "warmupEncodesPerFormat", 3,
                "samplerIntervalMs", 250
        ));
        result.put("loadAveragesBefore", loadBefore);

        SystemSampler sampler = new SystemSampler(250, rssAvailable);
        sampler.start();
        List<Map<String, Object>> formatResults = new ArrayList<>();
        try (JaudioEngine engine = new JaudioEngine()) {
            for (EncodeWorkload workload : workloads) {
                for (int w = 0; w < 3; w++) {
                    encodeAndCheck(engine, workload);
                }
            }
            for (EncodeWorkload workload : workloads) {
                Map<String, Object> measured = measureEncodeFormat(engine, workload);
                formatResults.add(measured);
                System.out.printf(Locale.ROOT,
                        "[encode-stress] %-6s %7.1f encodes/s  p50 %.3f ms  p99 %.3f ms  %.1fx realtime  %d bytes%n",
                        workload.format, measured.get("encodesPerSecond"), measured.get("p50LatencyMs"),
                        measured.get("p99LatencyMs"), measured.get("audioSecondsPerSecond"),
                        measured.get("outputBytes"));
            }
            Map<String, Object> mixed = measureEncodeMixed(engine, workloads);
            result.put("mixed", mixed);
            System.out.printf(Locale.ROOT, "[encode-stress] mixed  %7.1f encodes/s  %d encodes  %d errors%n",
                    mixed.get("encodesPerSecond"), mixed.get("encodes"), mixed.get("errors"));
        }
        sampler.stop();
        long heapEnd = usedHeapBytes();
        long rssEnd = rssBytes();
        long committedEnd = operatingSystem().getCommittedVirtualMemorySize();
        long freePhysicalEnd = operatingSystem().getFreePhysicalMemorySize();
        result.put("encodeFormats", formatResults);
        result.put("system", sampler.summary());
        result.put("loadAveragesAfter", loadAverages());
        Map<String, Object> memory = mapOf(
                "heapUsedStartBytes", heapStart,
                "heapUsedEndBytes", heapEnd,
                "heapUsedAfterGcBytes", heapAfterGcBytes(),
                "processCommittedVirtualMemoryStartBytes", committedStart,
                "processCommittedVirtualMemoryEndBytes", committedEnd,
                "systemFreePhysicalMemoryStartBytes", freePhysicalStart,
                "systemFreePhysicalMemoryEndBytes", freePhysicalEnd
        );
        if (rssAvailable) {
            memory.put("rssStartBytes", rssStart);
            memory.put("rssEndBytes", rssEnd);
            memory.put("rssPeakSampledBytes", sampler.peakRssBytes());
        }
        result.put("memory", memory);
        return result;
    }

    private List<EncodeWorkload> prepareEncodeWorkloads(JaudioEngine engine) throws Exception {
        AudioData stereo = engine.decode(Files.readAllBytes(fixtures.resolve("tone.wav")));
        AudioData gsm = engine.decode(Files.readAllBytes(fixtures.resolve("tone.gsm")), "gsm");
        float[][] stereoPcm = stereo.channels();
        float[][] gsmPcm = gsm.channels();
        int stereoRate = stereo.sampleRate();
        int gsmRate = gsm.sampleRate();
        return new ArrayList<>(Arrays.asList(
                new EncodeWorkload("wav", "tone.wav decoded to PCM", stereoPcm, stereoRate, EncodeOptions.defaults()),
                new EncodeWorkload("aiff", "tone.wav decoded to PCM", stereoPcm, stereoRate, EncodeOptions.defaults()),
                new EncodeWorkload("caf", "tone.wav decoded to PCM", stereoPcm, stereoRate, EncodeOptions.defaults()),
                new EncodeWorkload("qoa", "tone.wav decoded to PCM", stereoPcm, stereoRate, EncodeOptions.defaults()),
                new EncodeWorkload("flac", "tone.wav decoded to PCM", stereoPcm, stereoRate,
                        EncodeOptions.builder().compression(5).build()),
                new EncodeWorkload("ogg", "tone.wav decoded to PCM", stereoPcm, stereoRate,
                        EncodeOptions.builder().quality(5).build()),
                new EncodeWorkload("opus", "tone.wav decoded to PCM", stereoPcm, stereoRate,
                        EncodeOptions.builder().bitrate(96).application("audio").build()),
                new EncodeWorkload("webm", "tone.wav decoded to PCM", stereoPcm, stereoRate,
                        EncodeOptions.builder().bitrate(96).application("audio").build()),
                new EncodeWorkload("wv", "tone.wav decoded to PCM", stereoPcm, stereoRate, EncodeOptions.defaults()),
                new EncodeWorkload("gsm", "tone.gsm decoded to PCM", gsmPcm, gsmRate, EncodeOptions.defaults())
        ));
    }

    private Map<String, Object> measureEncodeFormat(JaudioEngine engine, EncodeWorkload workload) {
        long[] latencies = new long[64];
        int count = 0;
        int errors = 0;
        long loopStart = System.nanoTime();
        long limitNs = TimeUnit.MILLISECONDS.toNanos(formatMs);
        while (System.nanoTime() - loopStart < limitNs) {
            if (count == latencies.length) {
                latencies = Arrays.copyOf(latencies, latencies.length * 2);
            }
            long t0 = System.nanoTime();
            EncodedAudio encoded = engine.encode(workload.pcm, workload.sampleRate, workload.format, workload.options);
            long t1 = System.nanoTime();
            latencies[count++] = t1 - t0;
            if (!verify(encoded, workload)) {
                errors++;
            }
        }
        long wallNs = System.nanoTime() - loopStart;
        double wallSec = wallNs / 1_000_000_000.0;
        long[] used = Arrays.copyOf(latencies, count);
        Map<String, Object> result = baseStats(used, wallNs, errors);
        result.put("format", workload.format);
        result.put("inputFixture", workload.inputLabel);
        result.put("sampleRate", workload.sampleRate);
        result.put("channels", workload.pcm.length);
        result.put("frames", workload.frames());
        result.put("audioSecondsPerEncode", round(workload.durationSeconds(), 4));
        result.put("outputBytes", workload.fingerprint.size);
        result.put("encodesPerSecond", round(count / wallSec, 2));
        result.put("audioSecondsPerSecond", round(count * workload.durationSeconds() / wallSec, 1));
        result.put("encodedMBps", round(count * (double) workload.fingerprint.size / 1_000_000.0 / wallSec, 3));
        return result;
    }

    private Map<String, Object> measureEncodeMixed(JaudioEngine engine, List<EncodeWorkload> workloads) {
        long[] latencies = new long[512];
        int count = 0;
        int errors = 0;
        double audioSeconds = 0.0;
        long encodedBytes = 0;
        Map<String, Integer> counts = new LinkedHashMap<>();
        long start = System.nanoTime();
        long limitNs = TimeUnit.MILLISECONDS.toNanos(mixedMs);
        int cursor = 0;
        while (System.nanoTime() - start < limitNs) {
            EncodeWorkload workload = workloads.get(cursor++ % workloads.size());
            if (count == latencies.length) {
                latencies = Arrays.copyOf(latencies, latencies.length * 2);
            }
            long t0 = System.nanoTime();
            EncodedAudio encoded = engine.encode(workload.pcm, workload.sampleRate, workload.format, workload.options);
            long t1 = System.nanoTime();
            latencies[count++] = t1 - t0;
            if (!verify(encoded, workload)) {
                errors++;
            }
            counts.merge(workload.format, 1, Integer::sum);
            audioSeconds += workload.durationSeconds();
            encodedBytes += encoded.size();
        }
        long wallNs = System.nanoTime() - start;
        double wallSec = wallNs / 1_000_000_000.0;
        Map<String, Object> result = baseStats(Arrays.copyOf(latencies, count), wallNs, errors);
        result.put("durationMs", round(wallNs / 1_000_000.0, 1));
        result.put("encodes", count);
        result.put("encodesPerSecond", round(count / wallSec, 2));
        result.put("audioSeconds", round(audioSeconds, 2));
        result.put("audioSecondsPerSecond", round(audioSeconds / wallSec, 1));
        result.put("encodedBytes", encodedBytes);
        result.put("encodedMBps", round(encodedBytes / 1_000_000.0 / wallSec, 3));
        result.put("countsByFormat", counts);
        return result;
    }

    private Map<String, Object> runEncodeConcurrency() throws Exception {
        EncodeWorkload workload;
        try (JaudioEngine setup = new JaudioEngine()) {
            AudioData pcm = setup.decode(Files.readAllBytes(fixtures.resolve("tone.wav")));
            workload = new EncodeWorkload("flac", "tone.wav decoded to PCM", pcm.channels(), pcm.sampleRate(),
                    EncodeOptions.builder().compression(5).build());
        }
        List<Double> loadBefore = loadAverages();
        double singleEncodeMeanMs;
        int perThreadIterations;
        try (JaudioEngine engine = new JaudioEngine()) {
            encodeAndCheck(engine, workload);
            for (int i = 0; i < 5; i++) {
                encodeAndCheck(engine, workload);
            }
            int samples = 12;
            long t0 = System.nanoTime();
            for (int i = 0; i < samples; i++) {
                EncodedAudio encoded = engine.encode(workload.pcm, workload.sampleRate, workload.format, workload.options);
                if (!verify(encoded, workload)) {
                    throw new IllegalStateException("FLAC encode calibration returned unexpected bytes");
                }
            }
            singleEncodeMeanMs = (System.nanoTime() - t0) / 1e6 / samples;
        }
        perThreadIterations = (int) Math.max(20, Math.min(5000,
                Math.round(targetMs / Math.max(0.05, singleEncodeMeanMs))));
        System.out.printf(Locale.ROOT,
                "[encode-concurrency] flac calibration %.3f ms/encode -> %d iterations per thread, %d rounds%n",
                singleEncodeMeanMs, perThreadIterations, rounds);

        Map<String, Object> concurrency = map();
        concurrency.put("generatedAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        concurrency.put("workload", "whole-file FLAC encode of decoded tone.wav PCM");
        concurrency.put("fixture", "tone.wav");
        concurrency.put("encodedFormat", "flac");
        concurrency.put("encoderOptions", "compression=5, bitDepth=16");
        concurrency.put("loadAveragesBefore", loadBefore);
        concurrency.put("calibration", mapOf(
                "singleEncodeMeanMs", round(singleEncodeMeanMs, 4),
                "perThreadIterations", perThreadIterations,
                "targetPerThreadMs", targetMs,
                "rounds", rounds,
                "availableProcessors", Runtime.getRuntime().availableProcessors()
        ));
        List<Map<String, Object>> configs = new ArrayList<>();
        double baseline = 0.0;
        for (int threads : CONCURRENCY_LEVELS) {
            if (threads > 1 && threads > Runtime.getRuntime().availableProcessors()) {
                continue;
            }
            List<Map<String, Object>> roundResults = new ArrayList<>();
            for (int round = 0; round < rounds; round++) {
                Map<String, Object> rr = runEncodeConcurrentRound(threads, perThreadIterations, workload);
                roundResults.add(rr);
                System.out.printf(Locale.ROOT, "[encode-concurrency] %d thread(s) round %d: %.2f encodes/s, wall %.1f ms%n",
                        threads, round + 1, rr.get("encodesPerSecond"), rr.get("wallMs"));
            }
            Map<String, Object> cfg = summarizeEncodeConfig(threads, perThreadIterations, roundResults);
            if (threads == 1) {
                baseline = (Double) cfg.get("medianEncodesPerSecond");
            }
            cfg.put("baselineEncodesPerSecond", round(baseline, 2));
            cfg.put("speedup", round((Double) cfg.get("medianEncodesPerSecond") / baseline, 2));
            cfg.put("efficiencyPercent", round((Double) cfg.get("speedup") / threads * 100.0, 1));
            configs.add(cfg);
        }
        concurrency.put("configs", configs);

        int sharedIterations = Math.max(10, perThreadIterations / 4);
        Map<String, Object> shared = runEncodeSharedEngineRound(8, sharedIterations, workload);
        shared.put("perThreadIterations", sharedIterations);
        concurrency.put("sharedEngine", shared);
        System.out.printf(Locale.ROOT, "[encode-concurrency] shared engine 8 threads: %.2f encodes/s, %d errors%n",
                shared.get("encodesPerSecond"), shared.get("errors"));
        concurrency.put("loadAveragesAfter", loadAverages());
        return concurrency;
    }

    private Map<String, Object> runEncodeConcurrentRound(int threads, int iterations,
                                                         EncodeWorkload workload) throws Exception {
        List<JaudioEngine> engines = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int t = 0; t < threads; t++) {
                engines.add(new JaudioEngine());
            }
            for (JaudioEngine engine : engines) {
                for (int w = 0; w < 4; w++) {
                    encodeAndCheck(engine, workload);
                }
            }
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger errors = new AtomicInteger();
            List<Future<long[]>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final JaudioEngine engine = engines.get(t);
                futures.add(pool.submit(() -> {
                    long[] latencies = new long[iterations];
                    ready.countDown();
                    start.await();
                    for (int i = 0; i < iterations; i++) {
                        long t0 = System.nanoTime();
                        EncodedAudio encoded = engine.encode(workload.pcm, workload.sampleRate,
                                workload.format, workload.options);
                        long t1 = System.nanoTime();
                        latencies[i] = t1 - t0;
                        if (!verify(encoded, workload)) {
                            errors.incrementAndGet();
                        }
                    }
                    return latencies;
                }));
            }
            ready.await(30, TimeUnit.SECONDS);
            SystemSampler sampler = new SystemSampler(250, false);
            sampler.start();
            long t0 = System.nanoTime();
            start.countDown();
            long[] all = new long[threads * iterations];
            int offset = 0;
            for (Future<long[]> future : futures) {
                long[] partial = future.get(180, TimeUnit.SECONDS);
                System.arraycopy(partial, 0, all, offset, partial.length);
                offset += partial.length;
            }
            long wallNs = System.nanoTime() - t0;
            sampler.stop();
            Map<String, Object> result = baseStats(all, wallNs, errors.get());
            result.put("threads", threads);
            result.put("encodesPerSecond", round(all.length / (wallNs / 1_000_000_000.0), 2));
            result.put("system", sampler.summary());
            result.put("loadAveragesAfter", loadAverages());
            return result;
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
            for (JaudioEngine engine : engines) {
                engine.close();
            }
        }
    }

    private Map<String, Object> summarizeEncodeConfig(int threads, int iterations,
                                                      List<Map<String, Object>> roundResults) {
        List<Double> throughputs = new ArrayList<>();
        List<Double> wallMs = new ArrayList<>();
        List<Double> p50s = new ArrayList<>();
        List<Double> p95s = new ArrayList<>();
        List<Double> p99s = new ArrayList<>();
        List<Double> cpuAvg = new ArrayList<>();
        List<Double> cpuMax = new ArrayList<>();
        List<Double> procAvg = new ArrayList<>();
        List<Double> procMax = new ArrayList<>();
        List<Double> loadAvg = new ArrayList<>();
        int errors = 0;
        for (Map<String, Object> round : roundResults) {
            throughputs.add((Double) round.get("encodesPerSecond"));
            wallMs.add((Double) round.get("wallMs"));
            p50s.add((Double) round.get("p50LatencyMs"));
            p95s.add((Double) round.get("p95LatencyMs"));
            p99s.add((Double) round.get("p99LatencyMs"));
            errors += (Integer) round.get("errors");
            @SuppressWarnings("unchecked")
            Map<String, Object> system = (Map<String, Object>) round.get("system");
            addIfNumber(cpuAvg, system.get("avgSystemCpuPercent"));
            addIfNumber(cpuMax, system.get("maxSystemCpuPercent"));
            addIfNumber(procAvg, system.get("avgProcessCpuPercent"));
            addIfNumber(procMax, system.get("maxProcessCpuPercent"));
            addIfNumber(loadAvg, system.get("avgLoad1m"));
        }
        Map<String, Object> cfg = map();
        cfg.put("threads", threads);
        cfg.put("perThreadIterations", iterations);
        cfg.put("totalEncodesPerRound", threads * iterations);
        cfg.put("rounds", roundResults);
        cfg.put("medianEncodesPerSecond", round(median(throughputs), 2));
        cfg.put("minEncodesPerSecond", round(Collections.min(throughputs), 2));
        cfg.put("maxEncodesPerSecond", round(Collections.max(throughputs), 2));
        cfg.put("medianWallMs", round(median(wallMs), 1));
        cfg.put("medianP50LatencyMs", round(median(p50s), 4));
        cfg.put("medianP95LatencyMs", round(median(p95s), 4));
        cfg.put("medianP99LatencyMs", round(median(p99s), 4));
        cfg.put("errors", errors);
        cfg.put("avgSystemCpuPercent", round(mean(cpuAvg), 1));
        cfg.put("maxSystemCpuPercent", round(max(cpuMax), 1));
        cfg.put("avgProcessCpuPercent", round(mean(procAvg), 1));
        cfg.put("maxProcessCpuPercent", round(max(procMax), 1));
        cfg.put("avgLoad1mDuring", round(mean(loadAvg), 2));
        return cfg;
    }

    private Map<String, Object> runEncodeSharedEngineRound(int threads, int iterations,
                                                           EncodeWorkload workload) throws Exception {
        JaudioEngine engine = new JaudioEngine();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int w = 0; w < 8; w++) {
                encodeAndCheck(engine, workload);
            }
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger errors = new AtomicInteger();
            List<Future<long[]>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                futures.add(pool.submit(() -> {
                    long[] latencies = new long[iterations];
                    ready.countDown();
                    start.await();
                    for (int i = 0; i < iterations; i++) {
                        long t0 = System.nanoTime();
                        EncodedAudio encoded = engine.encode(workload.pcm, workload.sampleRate,
                                workload.format, workload.options);
                        long t1 = System.nanoTime();
                        latencies[i] = t1 - t0;
                        if (!verify(encoded, workload)) {
                            errors.incrementAndGet();
                        }
                    }
                    return latencies;
                }));
            }
            ready.await(30, TimeUnit.SECONDS);
            SystemSampler sampler = new SystemSampler(250, false);
            sampler.start();
            long t0 = System.nanoTime();
            start.countDown();
            long[] all = new long[threads * iterations];
            int offset = 0;
            for (Future<long[]> future : futures) {
                long[] partial = future.get(180, TimeUnit.SECONDS);
                System.arraycopy(partial, 0, all, offset, partial.length);
                offset += partial.length;
            }
            long wallNs = System.nanoTime() - t0;
            sampler.stop();
            Map<String, Object> result = baseStats(all, wallNs, errors.get());
            result.put("threads", threads);
            result.put("totalEncodes", all.length);
            result.put("encodesPerSecond", round(all.length / (wallNs / 1_000_000_000.0), 2));
            result.put("system", sampler.summary());
            result.put("loadAveragesAfter", loadAverages());
            return result;
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
            engine.close();
        }
    }

    private static EncodedAudio encodeAndCheck(JaudioEngine engine, EncodeWorkload workload) {
        EncodedAudio encoded = engine.encode(workload.pcm, workload.sampleRate, workload.format, workload.options);
        if (workload.fingerprint == null) {
            workload.fingerprint = EncodedFingerprint.of(encoded);
            return encoded;
        }
        if (workload.deterministic == null) {
            // Ogg and Ogg Opus carry a random stream serial number (byte 14); everything
            // else in the core encoder set is byte-deterministic. Learn the mode during
            // warm-up, then verify either the full hash or the stable envelope.
            workload.deterministic = verifyExact(encoded, workload.fingerprint);
            if (!workload.deterministic && !verifyEnvelope(encoded, workload.fingerprint)) {
                throw new IllegalStateException("Encode verification failed for " + workload.format);
            }
            return encoded;
        }
        if (!verify(encoded, workload)) {
            throw new IllegalStateException("Encode verification failed for " + workload.format);
        }
        return encoded;
    }

    private static boolean verify(EncodedAudio encoded, EncodeWorkload workload) {
        EncodedFingerprint expected = workload.fingerprint;
        if (expected == null) {
            return false;
        }
        return Boolean.FALSE.equals(workload.deterministic)
                ? verifyEnvelope(encoded, expected)
                : verifyExact(encoded, expected);
    }

    private static boolean verifyExact(EncodedAudio encoded, EncodedFingerprint expected) {
        return expected != null && encoded.format().equals(expected.format)
                && encoded.size() == expected.size
                && Arrays.hashCode(encoded.bytes()) == expected.signature;
    }

    private static boolean verifyEnvelope(EncodedAudio encoded, EncodedFingerprint expected) {
        if (expected == null || !encoded.format().equals(expected.format) || encoded.size() != expected.size) {
            return false;
        }
        byte[] bytes = encoded.bytes();
        for (int i = 0; i < expected.head.length; i++) {
            if (bytes[i] != expected.head[i]) {
                return false;
            }
        }
        return true;
    }

    private static final class EncodedFingerprint {
        final String format;
        final int size;
        final int signature;
        final byte[] head;

        EncodedFingerprint(String format, int size, int signature, byte[] head) {
            this.format = format;
            this.size = size;
            this.signature = signature;
            this.head = head;
        }

        static EncodedFingerprint of(EncodedAudio encoded) {
            byte[] bytes = encoded.bytes();
            // Prefix before Ogg's random serial at byte 14; other envelopes are deterministic.
            byte[] head = Arrays.copyOf(bytes, Math.min(14, bytes.length));
            return new EncodedFingerprint(encoded.format(), encoded.size(), Arrays.hashCode(bytes), head);
        }
    }

    private static final class EncodeWorkload {
        final String format;
        final String inputLabel;
        final float[][] pcm;
        final int sampleRate;
        final EncodeOptions options;
        EncodedFingerprint fingerprint;
        Boolean deterministic;

        EncodeWorkload(String format, String inputLabel, float[][] pcm, int sampleRate, EncodeOptions options) {
            this.format = format;
            this.inputLabel = inputLabel;
            this.pcm = pcm;
            this.sampleRate = sampleRate;
            this.options = options;
        }

        int frames() {
            return pcm[0].length;
        }

        double durationSeconds() {
            return frames() / (double) sampleRate;
        }
    }

    // ------------------------------------------------------------------------------------
    // Decode validation

    private static AudioData decodeAndCheck(JaudioEngine engine, PreparedCase pc) {
        AudioData audio = engine.decode(pc.bytes, pc.fc.hint);
        if (pc.fingerprint == null) {
            pc.fingerprint = Fingerprint.of(audio);
        } else if (!verify(audio, pc.fingerprint)) {
            throw new IllegalStateException("Decode verification failed for " + pc.fc.fixture);
        }
        return audio;
    }

    private static boolean verify(AudioData audio, Fingerprint expected) {
        if (audio.sampleRate() != expected.sampleRate || audio.channelCount() != expected.channels
                || audio.frameCount() != expected.frames) {
            return false;
        }
        return expected.signature == signature(audio);
    }

    private static long signature(AudioData audio) {
        long hash = Arrays.hashCode(audio.channel(0));
        hash = 31 * hash + Arrays.hashCode(audio.channel(audio.channelCount() - 1));
        return hash;
    }

    private static final class Fingerprint {
        final int sampleRate;
        final int channels;
        final int frames;
        final long signature;

        Fingerprint(int sampleRate, int channels, int frames, long signature) {
            this.sampleRate = sampleRate;
            this.channels = channels;
            this.frames = frames;
            this.signature = signature;
        }

        static Fingerprint of(AudioData audio) {
            return new Fingerprint(audio.sampleRate(), audio.channelCount(), audio.frameCount(), signature(audio));
        }

        double durationSeconds() {
            return frames / (double) sampleRate;
        }
    }

    private static final class FormatCase {
        final String format;
        final String fixture;
        final String hint;

        FormatCase(String format, String fixture, String hint) {
            this.format = format;
            this.fixture = fixture;
            this.hint = hint;
        }
    }

    private static final class PreparedCase {
        final FormatCase fc;
        final byte[] bytes;
        Fingerprint fingerprint;

        PreparedCase(FormatCase fc, byte[] bytes) {
            this.fc = fc;
            this.bytes = bytes;
        }
    }

    // ------------------------------------------------------------------------------------
    // System sampling

    private static final class Sample {
        final long atMs;
        final double systemCpuPercent;
        final double processCpuPercent;
        final double load1m;
        final long heapUsedBytes;
        final long rssBytes;

        Sample(long atMs, double systemCpuPercent, double processCpuPercent, double load1m,
               long heapUsedBytes, long rssBytes) {
            this.atMs = atMs;
            this.systemCpuPercent = systemCpuPercent;
            this.processCpuPercent = processCpuPercent;
            this.load1m = load1m;
            this.heapUsedBytes = heapUsedBytes;
            this.rssBytes = rssBytes;
        }
    }

    private static final class SystemSampler {
        private final long intervalMs;
        private final boolean includeRss;
        private final long startedAt = System.nanoTime();
        private final List<Sample> samples = new CopyOnWriteArrayList<>();
        private ScheduledExecutorService executor;

        SystemSampler(long intervalMs, boolean includeRss) {
            this.intervalMs = intervalMs;
            this.includeRss = includeRss;
        }

        void start() {
            OperatingSystemMXBean os = operatingSystem();
            os.getCpuLoad();
            os.getProcessCpuLoad();
            executor = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "jaudio-benchmark-sampler");
                thread.setDaemon(true);
                return thread;
            });
            executor.scheduleAtFixedRate(this::sample, intervalMs, intervalMs, TimeUnit.MILLISECONDS);
        }

        private void sample() {
            try {
                OperatingSystemMXBean os = operatingSystem();
                double system = os.getCpuLoad();
                double process = os.getProcessCpuLoad();
                double load = os.getSystemLoadAverage();
                long rss = includeRss ? rssBytes() : -1L;
                samples.add(new Sample(
                        (System.nanoTime() - startedAt) / 1_000_000L,
                        system < 0 ? Double.NaN : system * 100.0,
                        process < 0 ? Double.NaN : process * 100.0,
                        load < 0 ? Double.NaN : load,
                        usedHeapBytes(),
                        rss
                ));
            } catch (Throwable ignored) {
                // Sampling must never break the benchmark under test.
            }
        }

        void stop() {
            if (executor != null) {
                executor.shutdownNow();
                try {
                    executor.awaitTermination(2, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }

        long peakRssBytes() {
            long peak = 0;
            for (Sample sample : samples) {
                peak = Math.max(peak, sample.rssBytes);
            }
            return peak;
        }

        Map<String, Object> summary() {
            List<Double> system = new ArrayList<>();
            List<Double> process = new ArrayList<>();
            List<Double> load = new ArrayList<>();
            List<Double> heap = new ArrayList<>();
            List<Double> rss = new ArrayList<>();
            for (Sample s : samples) {
                addIfFinite(system, s.systemCpuPercent);
                addIfFinite(process, s.processCpuPercent);
                addIfFinite(load, s.load1m);
                heap.add((double) s.heapUsedBytes);
                if (s.rssBytes > 0) {
                    rss.add((double) s.rssBytes);
                }
            }
            Map<String, Object> m = map();
            m.put("samples", samples.size());
            m.put("avgSystemCpuPercent", round(mean(system), 1));
            m.put("maxSystemCpuPercent", round(max(system), 1));
            m.put("avgProcessCpuPercent", round(mean(process), 1));
            m.put("maxProcessCpuPercent", round(max(process), 1));
            m.put("avgLoad1m", round(mean(load), 2));
            m.put("maxLoad1m", round(max(load), 2));
            m.put("avgHeapUsedBytes", Math.round(mean(heap)));
            m.put("maxHeapUsedBytes", Math.round(max(heap)));
            if (!rss.isEmpty()) {
                m.put("avgRssBytes", Math.round(mean(rss)));
                m.put("maxRssBytes", Math.round(max(rss)));
            }
            return m;
        }
    }

    // ------------------------------------------------------------------------------------
    // Host utilities

    private static OperatingSystemMXBean operatingSystem() {
        return (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    }

    private static long usedHeapBytes() {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        return heap.getUsed();
    }

    private static long heapAfterGcBytes() {
        for (int i = 0; i < 3; i++) {
            System.gc();
            try {
                Thread.sleep(80);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return usedHeapBytes();
    }

    private static long rssBytes() {
        String out = commandOutput("ps", "-o", "rss=", "-p", String.valueOf(ProcessHandle.current().pid()));
        if (out == null) {
            return -1L;
        }
        try {
            return Long.parseLong(out.trim()) * 1024L;
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private static List<Double> loadAverages() {
        String out = commandOutput("uptime");
        if (out != null) {
            Matcher m = UPTIME.matcher(out);
            if (m.find()) {
                return Arrays.asList(Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)),
                        Double.parseDouble(m.group(3)));
            }
        }
        double avg = ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();
        if (avg >= 0) {
            return Collections.singletonList(round(avg, 2));
        }
        return Collections.emptyList();
    }

    private static String commandOutput(String... command) {
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            return process.exitValue() == 0 ? out.trim() : null;
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------------------------
    // Stats + JSON

    private static double median(List<Double> values) {
        if (values.isEmpty()) {
            return 0.0;
        }
        List<Double> copy = new ArrayList<>(values);
        Collections.sort(copy);
        int n = copy.size();
        return n % 2 == 1 ? copy.get(n / 2) : (copy.get(n / 2 - 1) + copy.get(n / 2)) / 2.0;
    }

    private static double mean(List<Double> values) {
        if (values.isEmpty()) {
            return 0.0;
        }
        double sum = 0.0;
        for (double value : values) {
            sum += value;
        }
        return sum / values.size();
    }

    private static double max(List<Double> values) {
        return values.isEmpty() ? 0.0 : Collections.max(values);
    }

    private static void addIfNumber(List<Double> target, Object value) {
        if (value instanceof Number) {
            target.add(((Number) value).doubleValue());
        }
    }

    private static void addIfFinite(List<Double> target, double value) {
        if (!Double.isNaN(value) && !Double.isInfinite(value)) {
            target.add(value);
        }
    }

    private static double round(double value, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }

    private static Map<String, Object> map() {
        return new LinkedHashMap<>();
    }

    private static Map<String, Object> mapOf(Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            m.put((String) pairs[i], pairs[i + 1]);
        }
        return m;
    }

    private static void writeJson(Path path, Object value) throws IOException {
        Files.write(path, (json(value, 0) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    private static String json(Object value, int indent) {
        StringBuilder sb = new StringBuilder();
        appendJson(sb, value, indent);
        return sb.toString();
    }

    private static void appendJson(StringBuilder sb, Object value, int indent) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String) {
            appendString(sb, (String) value);
        } else if (value instanceof Boolean) {
            sb.append(value);
        } else if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                sb.append("null");
            } else if (value instanceof Double || value instanceof Float) {
                sb.append(value);
            } else {
                sb.append(value);
            }
        } else if (value instanceof Map<?, ?>) {
            Map<?, ?> m = (Map<?, ?>) value;
            if (m.isEmpty()) {
                sb.append("{}");
                return;
            }
            sb.append("{\n");
            int i = 0;
            for (Map.Entry<?, ?> entry : m.entrySet()) {
                indent(sb, indent + 2);
                appendString(sb, String.valueOf(entry.getKey()));
                sb.append(": ");
                appendJson(sb, entry.getValue(), indent + 2);
                if (++i < m.size()) {
                    sb.append(',');
                }
                sb.append('\n');
            }
            indent(sb, indent);
            sb.append('}');
        } else if (value instanceof List<?>) {
            List<?> list = (List<?>) value;
            if (list.isEmpty()) {
                sb.append("[]");
                return;
            }
            sb.append("[\n");
            for (int i = 0; i < list.size(); i++) {
                indent(sb, indent + 2);
                appendJson(sb, list.get(i), indent + 2);
                if (i + 1 < list.size()) {
                    sb.append(',');
                }
                sb.append('\n');
            }
            indent(sb, indent);
            sb.append(']');
        } else {
            appendString(sb, String.valueOf(value));
        }
    }

    private static void indent(StringBuilder sb, int spaces) {
        for (int i = 0; i < spaces; i++) {
            sb.append(' ');
        }
    }

    private static void appendString(StringBuilder sb, String value) {
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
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
