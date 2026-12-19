---
title: System Load
description: Hardware, JDK and V8 details of the jaudio benchmark host, with sampled host load, CPU utilisation and JVM heap during stress and concurrency runs.
pageClass: wide-page
aside: false
---

# System Load

This page answers “on what machine and under what load were those benchmarks run?” It puts the environment, host CPU, JVM process CPU, 1-minute load average and JVM heap in one place. Every figure comes from the same checked-in snapshot under `benchmarks/results/`.

## Sampling method

- **Machine info**: CPU model and logical CPUs from macOS `sysctl`/JVM; physical memory from `com.sun.management.OperatingSystemMXBean`; V8 from Javet; JDK from system properties.
- **Host load**: `uptime` supplies 1/5/15-minute values before and after stress and concurrency phases. During a phase, JMX `getSystemLoadAverage()` is sampled every 250 ms. Load averages refresh slowly by definition, so little movement in a short test is expected.
- **CPU utilisation**: `getCpuLoad()` and `getProcessCpuLoad()` every 250 ms. The first is host-wide; the second is the JVM process as a share of all logical CPU capacity. On ten logical CPUs, 10% process CPU is roughly one core equivalent.
- **JVM heap**: `MemoryMXBean` used heap. After stress, the harness runs three explicit `System.gc()` calls with 80 ms pauses before reading. The sampled peak is a 250 ms high-water mark, not an exact allocation peak, and excludes V8/WASM native memory.
- **Environment limits**: process RSS was not collected under this macOS sandbox. The host is a shared development machine without CPU pinning or frequency control. Short concurrency rounds yield only a few valid CPU samples, so trends are more reliable than precise averages.

<SystemLoadReport lang="en" />

## Data files

| File | Contents |
|---|---|
| [environment.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/environment.json) | Benchmark host, JDK, V8, Javet, upstream and harness configuration |
| [stress-results.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/stress-results.json) | Sixteen formats + mixed workload, latency, JVM heap and system samples |
| [concurrency-results.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/concurrency-results.json) | Raw rounds per concurrency level, calibration, shared engine and system samples |

Run `benchmarks/run-benchmarks.sh && node benchmarks/sync-site-data.mjs`, then rebuild the site to refresh every table and number on this page.
