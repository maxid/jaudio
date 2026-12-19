---
title: Stress Test
description: jaudio 4.4.0 sustained throughput, latency, PCM verification and JVM heap across 16 audio formats and a 15-second mixed workload.
pageClass: wide-page
aside: false
---

# Stress Test

The stress suite checks two things: whether throughput and tail latency remain stable under sustained high-frequency calls, and whether every decode still produces the right samples. One `JaudioEngine` runs the entire suite, first format by format after warm-up, then as a round-robin mixed workload.

## Method

- **Formats**: WAV, MP3, FLAC, Ogg Vorbis, Opus, AIFF, CAF, QOA, AMR, GSM, WavPack, TTA, MPC, DSF, DFF and MOD — 16 in total.
- **Fixtures**: small audio files under `src/test/resources/fixtures`, mostly 0.30-second synthesized sine tones; MOD is 2.04 seconds and GSM is 2.0 seconds. Length and complexity differ, so compare latency and realtime factor together.
- **Per-format phase**: three warm-up decodes per format, then 2,000 ms of continuous decoding while recording every `decode` call latency.
- **Mixed phase**: cycles through all 16 formats for 15,000 ms.
- **Correctness**: every call verifies sample rate, channel count, frame count and a full-float fingerprint of the first and last PCM channels. Any failure or mismatch increments the error count.
- **Latency definition**: p50/p95/p99/max cover only `AudioData decode(...)`; post-call fingerprint verification is excluded. Throughput and realtime factor include verification overhead.
- **Sampling**: a daemon thread reads JVM and host CPU, load and heap metrics every 250 ms. Small sampling overhead may be included in throughput.

<StressReport lang="en" />

## Observations

1. **Both JS and WASM paths are sub-millisecond to a few milliseconds**: pure-JS WAV/AIFF/CAF decode with 0.13–0.21 ms median latency. TTA is the heaviest fixture at 3.66 ms median yet still decodes about 264 times per second.
2. **No cumulative slowdown under mixed load**: 11,344 calls in 15 seconds all succeeded, with p50 1.04 ms and p99 3.94 ms. Formats share the same isolate and its compiled WASM cache.
3. **JVM heap drops after GC**: the heap was about 186 MiB at the end of stress and about 9.1 MiB after explicit GC, below the roughly 16 MiB seen before the run (heap occupancy depends on GC timing). Native V8/WASM memory is outside this metric.
4. **Noticeable background host load**: load averages hovered around 12–16 while the JVM used only a fraction of total host CPU, so these results describe real behaviour with the resources available on this shared development machine.

See [System Load](/en/performance/system-load) for full host metrics and sampling notes, and [Concurrency](/en/performance/concurrency) for parallel scaling.
