---
title: Concurrency Test
description: Thread safety, multi-engine parallel scaling and shared-engine contention for jaudio 4.5.0 decode and encode.
pageClass: wide-page
aside: false
---

# Concurrency Test

jaudio's concurrency model is identical for decode and encode: **one engine is serialized and thread-safe; multiple engines run independently in parallel**. Decode uses a fixed FLAC workload; encode uses FLAC compression of 0.30-second PCM. Both directions are validated separately.

## Method

- **Calibration**: a warmed engine measures average call latency; iterations per thread are chosen so a single-thread round targets about 1.2 seconds (decode ~0.77 ms → 1,566 calls/thread; encode ~1.45 ms → 830 calls/thread).
- **Independent-engine scaling**: 1, 2, 4 and 8 threads. Each thread creates and warms **its own `JaudioEngine`**, starts from a barrier and performs the same iteration count. Engine setup/warm-up is outside timing; each level runs three rounds and reports median wall time, per-thread call latency and system samples.
- **Shared engine**: eight threads call one `JaudioEngine`, each performing one quarter of the independent test's iterations, checking safety, serialization cost and correctness.
- **Correctness**: each decode checks a FLAC PCM fingerprint; each encode compares output format, exact length and full byte hash. Failures/exceptions increment errors.

## Decode concurrency

<ConcurrencyReport lang="en" />

### Reading decode results

- Two threads are near linear (1.88×, 94.0% efficiency); four threads reach 3.75× (93.8%); eight threads reach **8,681.54 decodes/s, 5.19× speedup and 64.9% efficiency**. With 9–16 background load on the shared 10-logical-CPU host, the JVM averaged only about 62.5% of full CPU capacity at eight threads.
- Eight threads sharing one engine completed 3,128 decodes with zero errors at 1,577.18 decodes/s, **94.3%** of a standalone engine. Lock waiting raised p50 from 0.53 ms to 4.12 ms and p99 to 13.28 ms.

## Encode concurrency

Workload is FLAC encoding (`bitDepth=16`, `compression=5`) of decoded `tone.wav` PCM (48 kHz stereo, 0.30 seconds); every output is exactly 9,469 bytes. The same engine/thread/round method is used as for decode.

<EncodeConcurrencyReport lang="en" />

### Reading encode results

- **Two threads reach 1.95× (97.5%); four reach 3.84× (96.0%); eight reach 4,343.10 encodes/s, 5.85× and 73.1% efficiency.** At eight threads the JVM process averaged about 63.8% of total CPU capacity. Scaling is better than decode's concurrent trend, but is still limited by co-tenant load on this shared host; eight is not a universal optimum.
- **One shared engine with eight threads** completed 1,656 FLAC encodes with zero errors at 727.34 encodes/s, **98.0%** of the standalone single-engine baseline. A 1.3 ms encode makes lock waiting raise p50 to 3.98 ms; p95/p99 reach 31.75/37.73 ms, showing requests queue on a shared engine.
- **Production guidance**: lightweight requests can share a high-throughput engine. CPU-bound batches should use a measured engine pool sized to available cores, and rate-limit long calls such as Ogg Vorbis separately. Do not create engines without bound; each initializes a V8 isolate and both bundles.

See [System Load](/en/performance/system-load) for CPU, host-load and heap samples.
