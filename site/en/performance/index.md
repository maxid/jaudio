---
title: Measured Performance
description: Overview of jaudio 4.4.0 stress, concurrency and system-load measurements.
pageClass: wide-page
aside: false
---

# Measured Performance

This section reports what jaudio 4.4.0 actually did on a real machine, not theoretical peaks. Raw JSON, the benchmark harness and fixtures are all in the repository so you can reproduce them or replace them with your own hardware. Full timing, machine details and methodology are on the [System Load](/en/performance/system-load) page.

<PerformanceSummary lang="en" />

## What each suite answers

<div class="perf-link-grid">
  <a class="perf-link-card" href="./stress.html">
    <span class="perf-link-index">01</span>
    <strong>Stress test →</strong>
    <p>Sixteen formats are stressed for two seconds each, followed by a fifteen-second round-robin mixed workload. Inspect throughput, p50/p95/p99 latency, PCM verification and post-GC JVM heap.</p>
  </a>
  <a class="perf-link-card" href="./concurrency.html">
    <span class="perf-link-index">02</span>
    <strong>Concurrency test →</strong>
    <p>1 / 2 / 4 / 8 independent JaudioEngine instances decode FLAC across three rounds, reporting medians. A separate test has eight threads share one engine.</p>
  </a>
  <a class="perf-link-card" href="./system-load.html">
    <span class="perf-link-index">03</span>
    <strong>System load →</strong>
    <p>CPU model, RAM, OS, JDK, V8 and Javet versions of the Apple M1 Max host, plus pre/post load averages, sampled CPU utilisation and JVM heap.</p>
  </a>
</div>

## Result highlights

| Metric | Measured |
|---|---:|
| Highest per-format sustained throughput | WAV 5,267.7 decodes/s; GSM decoded at 3,306.8× realtime |
| Fifteen-second mixed workload | 11,344 decodes, 756.14 decodes/s, 449.0× realtime |
| Mixed-workload latency | p50 1.041 ms · p95 3.616 ms · p99 3.938 ms |
| Peak concurrency (8 independent engines) | 8,153.13 decodes/s, 5.39× speedup, 67.4% efficiency, 0 errors |
| Shared engine (8 threads) | 1,402.30 decodes/s, 0 errors, calls serialized |
| Host CPU during stress | 35.1% average, 66.9% peak; JVM process averaged 10.6% |
| JVM heap after explicit GC | About 9.1 MiB, below the 15.9 MiB seen before stress |

<div class="perf-disclaimer">
  <strong>How to read these numbers</strong>
  <p>The host is a shared Apple M1 Max development machine, not an isolated benchmark lab. It started the stress run with a 1-minute load average near 15.9 on 10 logical CPUs, indicating co-tenant workloads. Absolute figures are therefore best used for relative comparisons and capacity intuition in the same environment; concurrency scaling reflects the resources actually available on that shared host. Every number comes from the same checked-in snapshot under <code>benchmarks/results/</code>; nothing is hand-edited.</p>
</div>

## Reproduce it

```bash
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs
cd site && npm run build
```

The harness runs on JDK 17 (the library itself still targets Java 11). Use `--format-ms`, `--mixed-ms`, `--rounds` and similar options for a shorter smoke run.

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
