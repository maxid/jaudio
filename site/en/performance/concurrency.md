---
title: Concurrency Test
description: Measured multi-engine scaling, shared-engine thread safety and contention overhead in jaudio 4.4.0.
pageClass: wide-page
aside: false
---

# Concurrency Test

jaudio's concurrency model is “one engine is serialized and thread-safe; multiple engines run independently in parallel”. This suite validates both paths.

## Method

- **Workload**: repeated decoding of the same 0.30-second FLAC fixture, `tone.flac`.
- **Calibration**: a warmed single engine measured 1.1697 ms per decode on average; per-thread iterations are chosen so one round targets about 1.2 seconds per thread (1,026 decodes/thread here).
- **Independent-engine scaling**: 1, 2, 4 and 8 threads. Each thread creates and warms its own `JaudioEngine`, then all start from a barrier and perform the same iteration count. We record wall time, per-thread call latency and system samples.
- **Rounds**: three rounds per concurrency level, median reported. Engine creation and warm-up are outside timing.
- **Correctness**: every call checks a full PCM fingerprint of the FLAC output; mismatches or exceptions count as errors.
- **Shared engine**: eight threads call one `JaudioEngine` concurrently, each performing one quarter of the independent test's iterations, to validate thread safety, serialization cost and error freedom.

<ConcurrencyReport lang="en" />

## Reading the results

- **Two threads are close to linear**: median throughput rose 2.03× over one engine, which is linear within shared-host noise; four threads reached 3.84× (96.0% efficiency).
- **Eight threads reached 5.39× / 67.4% efficiency**: calls do run concurrently, but the host already carries background load, and simultaneous V8/WASM execution is also limited by memory bandwidth, caches and performance/efficiency-core scheduling. JVM process CPU averaged 59.9%–66.5% of total 10-logical-CPU capacity; the process did not have eight cores to itself.
- **A shared engine neither crashes nor mixes data**: eight threads completed 2,048 calls with zero errors at 1,402.30 decodes/s, about 92.7% of a standalone engine. Lock waiting raised per-call median latency from 0.53 ms to 4.65 ms, the direct cost of serialization.
- **Production guidance**: a web service can share one high-throughput engine across requests; CPU-bound batch workloads can build a pool of independent engines sized to available cores and validated under load. Eight engines is a scaling illustration, not a universal optimum.

See [System Load](/en/performance/system-load) for CPU, host-load and memory samples.
