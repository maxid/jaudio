---
layout: home
title: jaudio
titleTemplate: false
hero:
  name: jaudio
  text: Use @audio/decode directly from the JVM
  tagline: Embed V8 in-process through JNI and wrap the upstream JS/WASM audio decoders in a typed, thread-safe, cross-platform Java library. No Node.js installation and no child processes.
  image:
    src: /logo.svg
    alt: jaudio
  actions:
    - theme: brand
      text: Get started
      link: /en/guide/getting-started
    - theme: alt
      text: Benchmarks
      link: /en/performance/
    - theme: alt
      text: 简体中文
      link: /
features:
  - icon: ☕
    title: A real Java API
    details: Immutable AudioData, an AutoCloseable engine and explicit exceptions. Feed byte[], Path or InputStream and receive one float[] PCM channel per channel.
  - icon: 🎧
    title: 19 core formats
    details: MP3, FLAC, Opus, Ogg Vorbis, WAV, AIFF, CAF, QOA, AMR, GSM, WavPack, TTA, MPC, DSD and MOD/XM/S3M/IT trackers.
  - icon: ⚡
    title: In-process speed
    details: Encoded bytes cross JNI as Uint8Array and PCM returns as Float32Array with no base64 or JSON. Mixed stress measured 756 decodes/s and 449× realtime.
  - icon: 🧵
    title: Predictable concurrency
    details: One engine serializes callers safely with zero errors; each JaudioEngine owns an isolate. Eight independent engines measured 5.39× scaling.
  - icon: 🌍
    title: Five platforms, one jar
    details: The universal jar bundles V8 natives for macOS arm64/x64, Linux arm64/x64 and Windows x64. Maven consumers resolve the platform jars automatically.
  - icon: 📊
    title: Reproducible measurements
    details: Stress, concurrency, system-load and JVM-heap results come from the benchmark harness in this repository. The site renders those measured JSON files directly.
---

<div class="home-wrap">
  <div class="home-section">
    <p class="home-kicker">Measured, not marketed</p>
    <h2>Performance and host load, measured</h2>
    <p>Measured on 2026-12-19 on an Apple M1 Max (10 logical CPUs / 64 GiB). The host is a shared development machine and started with a 1-minute load average near 15.9. We publish throughput, latency, CPU utilisation, load averages and JVM heap movement together; see the performance section for methodology and per-format data.</p>
    <PerformanceSummary lang="en" />
    <div class="home-actions">
      <a class="home-action home-action--primary" href="./performance/">Performance overview →</a>
      <a class="home-action" href="./performance/stress.html">Stress test</a>
      <a class="home-action" href="./performance/concurrency.html">Concurrency test</a>
      <a class="home-action" href="./performance/system-load.html">System load</a>
    </div>
  </div>

  <div class="home-section">
    <p class="home-kicker">Why embedded V8</p>
    <h2>Why JNI plus an embedded V8 isolate</h2>
    <p>@audio/decode is JS plus WASM: compiled acoustic decoders live next to JavaScript that handles format detection, demuxing, flushing, mono-channel deduplication and error handling. Wrapping only a WASM binary in JNI would lose all of that. jaudio lets Javet's JNI binding run V8 inside the JVM, executes the pinned upstream bundle unchanged, and reads PCM back through TypedArrays.</p>
    <div class="home-actions">
      <a class="home-action" href="./architecture.html">Read the architecture →</a>
      <a class="home-action" href="./guide/formats.html">Formats and licenses</a>
    </div>
  </div>

  <div class="home-section">
    <p class="home-kicker">Maven coordinates</p>
    <h2>One dependency, or one universal jar</h2>
    <p>jaudio tracks the upstream version: jaudio 4.4.0 wraps @audio/decode 4.4.0. Coordinates are io.github.maxid:jaudio:4.4.0 and the Java package is io.github.maxid.jaudio. Use jaudio-4.4.0-all.jar for zero-dependency deployment, or the regular jar to resolve per-platform Javet artifacts through Maven.</p>
    <div class="home-actions">
      <a class="home-action home-action--primary" href="./guide/getting-started.html">Quick start in 5 minutes →</a>
      <a class="home-action" href="./guide/build.html">Build and release</a>
      <a class="home-action" href="https://github.com/maxid/jaudio">GitHub repository</a>
    </div>
  </div>
</div>
