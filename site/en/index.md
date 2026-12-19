---
layout: home
title: jaudio
titleTemplate: false
hero:
  name: jaudio
  text: Use @audio/decode and @audio/encode from the JVM
  tagline: Embed V8 in-process through JNI and wrap upstream JS/WASM audio decoders and encoders in a typed, thread-safe, cross-platform Java library. Decode audio to PCM, encode PCM to audio, with no Node.js installation and no child processes.
  image:
    src: /logo.svg
    alt: jaudio
  actions:
    - theme: brand
      text: Get started
      link: /en/guide/getting-started
    - theme: alt
      text: Workflows
      link: /en/guide/workflows
    - theme: alt
      text: Benchmarks
      link: /en/performance/
    - theme: alt
      text: 简体中文
      link: /
features:
  - icon: ☕
    title: A real Java codec API
    details: Immutable AudioData / EncodedAudio, an AutoCloseable engine and explicit exceptions. Decode audio to float[] PCM, or encode PCM/AudioData to complete file bytes.
  - icon: 🎧
    title: 19 decode labels + 10 encoders
    details: Decode MP3, FLAC, Opus, Ogg Vorbis, WAV, AIFF, CAF, QOA, AMR, GSM, WavPack, TTA, MPC, DSD and trackers. Encode WAV, AIFF, CAF, QOA, FLAC, Ogg Vorbis, Opus, WebM, WavPack and GSM.
  - icon: ⚡
    title: Bidirectional in-process speed
    details: Bytes cross JNI as Uint8Array and PCM as Float32Array. Mixed stress measured 771 decodes/s (458× realtime) and 226 encodes/s (106× realtime), with zero errors.
  - icon: 🧵
    title: Predictable concurrency
    details: One engine serializes callers safely with zero errors; each JaudioEngine owns an isolate. Eight engines measured 5.19× decode and 5.85× FLAC encode scaling.
  - icon: 🌍
    title: Five platforms, one jar
    details: The universal jar bundles V8 natives for macOS arm64/x64, Linux arm64/x64 and Windows x64. Maven consumers resolve the platform jars automatically.
  - icon: 📊
    title: Reproducible measurements
    details: Stress, concurrency, system-load and JVM-heap results for 16 decoded formats and 10 encoders come from the harness in this repository; the site renders those measured JSON files directly.
---

<div class="home-wrap">
  <div class="home-section">
    <p class="home-kicker">Measured, not marketed</p>
    <h2>Performance and host load, measured</h2>
    <p>Measured on 2026-12-19 on an Apple M1 Max (10 logical CPUs / 64 GiB). The host is a shared development machine whose 1-minute load ranged around 9–16 during decode stress and rose to roughly 16–20 during encode stress. We publish throughput, latency, CPU utilisation, load averages and JVM heap movement for both directions; see the performance section for methodology and per-format data.</p>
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
    <p>@audio/decode and @audio/encode are both JS plus WASM: compiled codecs sit next to JavaScript for format detection, demuxing/muxing, resampling, flushing, channel handling and metadata. Wrapping individual WASM binaries in JNI would lose all of that. jaudio lets Javet's JNI binding run V8 in the JVM, executes both pinned upstream bundles in the same isolate, and moves PCM and encoded bytes through TypedArrays.</p>
    <div class="home-actions">
      <a class="home-action" href="./architecture.html">Read the architecture →</a>
      <a class="home-action" href="./guide/formats.html">Formats and licenses</a>
    </div>
  </div>

  <div class="home-section">
    <p class="home-kicker">Maven coordinates</p>
    <h2>One dependency, or one universal jar</h2>
    <p>jaudio 4.5.0 wraps @audio/decode 4.4.0 and @audio/encode 1.13.0. Coordinates are io.github.maxid:jaudio:4.5.0 and the Java package is io.github.maxid.jaudio. Use jaudio-4.5.0-all.jar for zero-dependency deployment, or the regular jar to resolve per-platform Javet artifacts through Maven.</p>
    <div class="home-actions">
      <a class="home-action home-action--primary" href="./guide/getting-started.html">Quick start in 5 minutes →</a>
      <a class="home-action" href="./guide/workflows.html">Workflows</a>
      <a class="home-action" href="./guide/build.html">Build and release</a>
      <a class="home-action" href="https://github.com/maxid/jaudio">GitHub repository</a>
    </div>
  </div>
</div>
