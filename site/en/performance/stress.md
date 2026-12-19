---
title: Stress Test
description: jaudio 4.5.0 measured throughput, latency, integrity checks and JVM heap for decoding 16 formats and encoding 10 formats.
pageClass: wide-page
aside: false
---

# Stress Test

The stress suite covers both decoding and encoding: it checks whether throughput and tail latency stay stable under sustained calls, whether every output remains correct, and whether heap memory returns after GC. Each direction runs on its own `JaudioEngine`, warming up and stressing format by format before a 15-second round-robin mixed workload.

## Shared method

- **Per-format phase**: three warm-up calls per format, then 2,000 ms of continuous calls while recording each call's latency.
- **Mixed phase**: cycles through every format in that direction for 15,000 ms.
- **Correctness**: decodes verify sample rate, channel count and frame count and compare first/last-channel PCM fingerprints. Encodes compare canonical format, exact output size and a full-output byte hash. Ogg Vorbis/Opus carry random stream serials, so encode uses a stable header prefix plus exact size there (explained in the encode report).
- **Latency**: p50/p95/p99/max cover only the `decode`/`encode` call, excluding post-call verification. Throughput and realtime factor include verification.
- **Sampling**: a daemon thread reads JVM and host CPU, load and heap metrics every 250 ms. Grouped summaries and memory details are on [System Load](/en/performance/system-load).

## Decode stress

Fixtures under `src/test/resources/fixtures`: WAV, MP3, FLAC, Ogg Vorbis, Opus, AIFF, CAF, QOA, AMR, GSM, WavPack, TTA, MPC, DSF, DFF and MOD — 16 formats. Length and complexity differ, so read throughput, realtime factor and latency together.

<StressReport lang="en" />

### Decode observations

1. **JS and WASM paths are sub-millisecond to a few milliseconds**: pure-JS WAV/AIFF/CAF median around 0.11–0.19 ms; TTA is the heaviest fixture at 3.66 ms median, about 266.7 decodes/s.
2. **No cumulative slowdown under mixed load**: 11,570 decodes succeeded in 15 seconds with p50 1.009 ms and p99 3.856 ms. Formats share the isolate and its compiled WASM cache.
3. **JVM heap drops after GC**: the decode stress ended around 282.1 MiB on the heap; after explicit GC it was about 9.1 MiB, below the 15.9 MiB seen before the run (heap occupancy depends on GC timing). Native V8/WASM memory is outside this metric.
4. **Background host load was significant**: the environment snapshot saw a 1-minute load around 10.33, and the JVM process averaged only 10.7% of total host CPU capacity during decode stress.

## Encode stress

Input PCM comes from decoding `tone.wav` to 48 kHz stereo, 0.30 seconds (GSM uses decoded 8 kHz mono, 2.0-second `tone.gsm`). All ten core encoders participate. Settings above the component: FLAC `compression=5`, Ogg `quality=5`, Opus/WebM `bitrate=96, application=audio`, the rest upstream defaults.

<EncodeStressReport lang="en" />

### Encode observations

1. **Container/PCM writers are extremely fast**: WAV median 0.109 ms, about 5,371 encodes/s; AIFF/CAF around 0.36 ms. Bit-depth packing and container writing stay inside the JVM with no IPC copies.
2. **WASM compressors sit in the middle**: FLAC compression=5 has a 1.30 ms median (about 714 encodes/s, 214× realtime); Opus/WebM take roughly 3.9–4.1 ms; WavPack 1.64 ms; GSM's 2-second speech input runs at 1,757× realtime.
3. **Ogg Vorbis is the heavy encoder**: libvorbis takes about 27.3 ms median (36 encodes/s), still about 10.8× realtime for 0.3 s stereo, but one in ten mixed calls hits it and lifts p95/p99 to roughly 27–28 ms. Separate format queues or use an engine pool in services.
4. **Integrity is stable**: 3,396 mixed encodes in 15 seconds produced zero errors and about 77 MB of output, 106.2× input-audio realtime. Heap fell back to roughly 9.0 MiB after GC.

See [System Load](/en/performance/system-load) for host/memory data and [Concurrency](/en/performance/concurrency) for scaling.
