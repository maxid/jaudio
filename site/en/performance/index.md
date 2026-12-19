---
title: Measured Performance
description: Overview of jaudio 4.5.0 stress, concurrency and system-load measurements for both decoding and encoding.
pageClass: wide-page
aside: false
---

# Measured Performance

This section reports what jaudio 4.5.0 actually did on a real machine for both decoding and encoding: all 19 decode labels and 10 core encoders are covered. Raw JSON, the benchmark harness and fixtures are checked in so you can reproduce them or substitute your own hardware. Timing, machine details and methodology are on the [System Load](/en/performance/system-load) page.

<PerformanceSummary lang="en" />

## Three suites covering both decode and encode

<div class="perf-link-grid">
  <a class="perf-link-card" href="./stress.html">
    <span class="perf-link-index">01</span>
    <strong>Stress test →</strong>
    <p>Decode 16 formats for two seconds each plus a 15-second mixed load; encode 10 formats for two seconds each plus another 15-second mixed load. Inspect throughput, p50/p95/p99, output checks and JVM heap movement.</p>
  </a>
  <a class="perf-link-card" href="./concurrency.html">
    <span class="perf-link-index">02</span>
    <strong>Concurrency test →</strong>
    <p>1 / 2 / 4 / 8 independent JaudioEngine instances decode and encode FLAC in respective suites, with medians over three rounds. A separate test has eight threads share one engine.</p>
  </a>
  <a class="perf-link-card" href="./system-load.html">
    <span class="perf-link-index">03</span>
    <strong>System load →</strong>
    <p>The Apple M1 Max host: CPU, RAM, OS, JDK, V8, Javet and both upstream pins, plus host load, sampled CPU utilisation and JVM heap during decode and encode stress.</p>
  </a>
</div>

## Result highlights

| Metric | Measured |
|---|---:|
| Decode per-format sustained stress | WAV up to 5,941.8 decodes/s; GSM at 3,576.5× realtime |
| 15-second mixed decode | 11,570 decodes, 771.29 decodes/s, 458.0× realtime, 0 errors |
| Mixed decode latency | p50 1.009 ms · p95 3.574 ms · p99 3.856 ms |
| Decode with 8 independent engines (FLAC) | 8,681.54 decodes/s, 5.19× speedup, 64.9% efficiency, 0 errors |
| Decode on a shared engine (8 threads) | 1,577.18 decodes/s, 94.3% of single-engine baseline, 0 errors |
| Encode per-format sustained stress | WAV up to 5,370.7 encodes/s; GSM at 1,756.7× realtime |
| 15-second mixed encode | 3,396 encodes, 226.06 encodes/s, 106.2× realtime, 0 errors |
| Mixed encode latency | p50 1.670 ms · p95 27.169 ms · p99 28.321 ms |
| Encode with 8 independent engines (FLAC) | 4,343.10 encodes/s, 5.85× speedup, 73.1% efficiency, 0 errors |
| Encode on a shared engine (8 threads) | 727.34 encodes/s, 98.0% of single-engine baseline, 0 errors |
| Host CPU during stress | Decode: 30.5% avg / 69.8% peak; encode: 35.3% avg / 69.8% peak |
| JVM heap after explicit GC | Decode 9.1 MiB; encode 9.0 MiB, both below each phase's starting level |

<div class="perf-disclaimer">
  <strong>How to read these numbers</strong>
  <p>The host is a shared 10-logical-CPU Apple M1 Max development machine, not an isolated benchmark lab. Its 1-minute load was about 10.33 when the environment snapshot was taken, fluctuated around 9–16 during decode tests and rose to roughly 16–20 during the encode phase. Absolute values are best used for relative comparison in the same environment; encode concurrency especially reflects co-tenant load. Every number comes from the same checked-in snapshot under <code>benchmarks/results/</code>; nothing is hand-edited.</p>
</div>

## Reproduce it

```bash
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs
cd site && npm run build
```

The harness runs on JDK 17 (the library still targets Java 11). Use `--format-ms`, `--mixed-ms`, `--rounds` and similar flags for shorter runs; `--mode encode` runs both encode suites, while `--mode stress` or `concurrency` selects the corresponding decode suite.

<style scoped>
.perf-link-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin: 22px 0 30px;
}
.perf-link-card {
  display: block;
  padding: 20px;
  border-radius: 16px;
  border: 1px solid var(--vp-c-divider);
  background: var(--vp-c-bg-soft);
  color: var(--vp-c-text-1) !important;
  text-decoration: none !important;
  transition: border-color 0.2s ease, transform 0.2s ease;
}
.perf-link-card:hover {
  border-color: var(--vp-c-brand-2);
  transform: translateY(-2px);
}
.perf-link-index {
  display: inline-block;
  margin-bottom: 14px;
  color: var(--vp-c-brand-1);
  font-family: var(--vp-font-family-mono);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.08em;
}
.dark .perf-link-index { color: #5eead4; }
.perf-link-card strong { display: block; margin-bottom: 8px; font-size: 17px; }
.perf-link-card p { margin: 0 !important; color: var(--vp-c-text-2); font-size: 13px; line-height: 1.75; }
.perf-disclaimer {
  margin: 26px 0 0;
  padding: 18px 20px;
  border-radius: 14px;
  border: 1px solid rgba(245, 158, 11, 0.35);
  background: linear-gradient(145deg, rgba(245, 158, 11, 0.08), var(--vp-c-bg-soft));
}
.perf-disclaimer strong { font-size: 14px; }
.perf-disclaimer p { margin: 6px 0 0 !important; color: var(--vp-c-text-2); font-size: 13px; line-height: 1.75; }
@media (max-width: 820px) {
  .perf-link-grid { grid-template-columns: 1fr; }
}
</style>
