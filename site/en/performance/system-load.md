---
title: System Load
description: Hardware, JDK and V8 info for the jaudio 4.5.0 benchmark host, with sampled host load, CPU utilisation and JVM heap during decode and encode stress and concurrency.
pageClass: wide-page
aside: false
---

# System Load

This page answers “on what machine and under what load were the decode and encode benchmarks run?” It collects the environment, host load during both stress suites, JVM/host CPU utilisation, CPU behaviour by concurrency level and JVM heap. Every figure comes from the same checked-in snapshot under `benchmarks/results/` (environment sampled at 2026-12-19T09:17:34Z).

## Sampling method

- **Machine info**: CPU model and logical CPUs from macOS `sysctl`/JVM; physical memory from `com.sun.management.OperatingSystemMXBean`; V8 from Javet; JDK from system properties; both upstream versions are recorded in `environment.json` and pinned in `pom.xml`.
- **Host load**: `uptime` supplies 1/5/15-minute values before and after phases. During a phase, JMX `getSystemLoadAverage()` is sampled every 250 ms. Load averages refresh slowly by definition, so little movement in a short test is expected.
- **CPU utilisation**: `getCpuLoad()` and `getProcessCpuLoad()` every 250 ms. The first is host-wide; the second is the JVM process as a share of all logical CPU capacity. On ten logical CPUs, 10% process CPU is roughly one core equivalent.
- **JVM heap**: `MemoryMXBean` used heap. After each stress suite the harness runs three explicit `System.gc()` calls with 80 ms pauses before reading. The sampled peak is a 250 ms high-water mark, not an exact allocation peak, and excludes V8/WASM native memory.
- **Environment limits**: process RSS was not collected under this macOS sandbox. The host is a shared development machine without CPU pinning or frequency control. Short concurrency rounds yield only a few valid CPU samples, so trends are more reliable than precise averages.

<SystemLoadReport lang="en" />

## Data files

| File | Contents |
|---|---|
| [environment.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/environment.json) | Host, JDK, V8, Javet, decode/encode upstream pins and harness config |
| [stress-results.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/stress-results.json) | Decode 16 formats + mixed load, latency, JVM heap and system samples |
| [concurrency-results.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/concurrency-results.json) | Raw rounds for decode concurrency, calibration, shared engine and system samples |
| [encode-stress-results.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/encode-stress-results.json) | Encode 10 formats + mixed load, output bytes, latency, JVM heap and system samples |
| [encode-concurrency-results.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/encode-concurrency-results.json) | Raw rounds for encode concurrency, calibration, shared engine and system samples |

Run `benchmarks/run-benchmarks.sh && node benchmarks/sync-site-data.mjs`, then rebuild the site to refresh every table and number here. Source: [benchmarks](https://github.com/maxid/jaudio/tree/main/benchmarks).
