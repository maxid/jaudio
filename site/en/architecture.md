---
title: Architecture
description: Why jaudio embeds V8 through JNI to reuse both @audio/decode and @audio/encode, with the dual-bundle pipeline, TypedArray/PCM channel, host shims, threading and license boundaries.
---

# Architecture

jaudio packages two JS/WASM upstreams inside one JVM process: `@audio/decode 4.4.0` turns compressed audio into PCM, and `@audio/encode 1.13.0` turns PCM into compressed audio. In jaudio 4.5.0 both paths share one Javet V8 isolate, engine monitor and lifecycle.

## Why not wrap a WASM binary directly in JNI?

The upstream packages are ESM modules that expect a JavaScript host, not directly linkable native libraries:

- **Decode**: mpg123, libFLAC, libopus, libvorbis, libopenmpt and WavPack compile to WASM; WAV, AIFF, CAF, QOA, DSD, TTA and container demuxing run in JS; format detection, lazy loading, flushing, mono deduplication, sample trimming and memory cleanup are JS too.
- **Encode**: LAME/libFLAC/libopus/libvorbis/WavPack run in WASM, while WAV/AIFF/CAF/QOA/ALAC/MP4/WebM muxing, Opus resampling, tags and cue writing combine JS and WASM.
- Published packages inline WASM into JS and call `WebAssembly.compile/instantiate` at runtime.

Wrapping one `.wasm` would require rewriting all JS glue and container logic. Reimplementing everything in C/Rust would lose upstream fidelity and drift in behaviour.

## Alternatives considered

| Approach | Reuses upstream | Deployment | Trade-off |
|---|---|---|---|
| Hand-written JNI codecs | No | Native library per platform | Workload, format gaps and behavioural drift |
| **JNI + embedded V8 (jaudio)** | **Yes, executes both upstream bundles unchanged** | One V8 native library per platform, inside the JVM | Universal jar about 80 MB; requires bare-V8 host shims |
| Node child process | Yes | System Node or bundled Node per platform | Process management, IPC serialization, heavier deployment and memory |
| GraalJS / Nashorn / Rhino | Uncertain | Pure JVM or Truffle | Full WebAssembly JS API and browser glue compatibility are unpredictable |
| Pure Java rewrite or other codec libraries | No | Pure JVM | Diverges from upstream, niche-format gaps, hard to cover both directions |

[Javet](https://github.com/caoccao/Javet) 6.0.5 provides JNI bindings to V8 15.9 inside the JVM, including WebAssembly, TypedArrays, Promises and BigInt, with native jars for common macOS/Linux/Windows architectures. It best balances upstream reuse, direct Java calls and zero external Node.

## Dual-bundle pipeline

```text
@audio/decode 4.4.0 ──esbuild──▶ jaudio-bundle.js ──▶ __jaudioBridge
                                                         │
encoded bytes ──Uint8Array──▶ V8 decode ──Float32Array[]──▶ AudioData (PCM)
                                                               │
                                            AudioData / float[][] PCM
                                                               │
@audio/encode 1.13.0 ──esbuild──▶ jaudio-encode-bundle.js ──▶ __jaudioEncodeBridge
                                                               │
                              Float32Array[] ──▶ V8 encode ──Uint8Array──▶ EncodedAudio
```

Both bundles are classpath resources checked into the jar and loaded by `JaudioEngine` into the same V8 isolate. `scripts/build-js.mjs`:

1. Pins `audiojs/decode@58c36d894fb2f59e0d943d61f1b584d2777db7a2` and `audiojs/encode@ec691796d760d1f5481d0a7499ff42b75c3e7fc0`, running each upstream's locked `npm ci`.
2. Keeps 19 core `reg(...)` registrations in `audio-decode.js` and 10 allow-listed registrations in `audio-encode.js`; it drops excluded `META_WRITERS` and the `m4a`/`mp4`/ALAC registration block.
3. Bundles each side into one IIFE with esbuild. `import.meta.url` is defined as a virtual `file:///jaudio/…bundle.js` only for Emscripten path probing; dynamic imports are inlined.
4. Writes `jaudio-bundle.js` (core 3.16 MB, containing LGPL `codec-parser`) and `jaudio-encode-bundle.js` (core 1.45 MB) with SHA-256 records. `--full` keeps every registration; `--out-dir`/`--target` stage output elsewhere or rebuild one side.

## Host shims for bare V8

Javet's V8 mode provides ECMAScript and WebAssembly but lacks Node's `process`/`Buffer`/`TextEncoder` and is not a browser. Bridge entries install only what upstream needs; they provide no file, network or DOM capabilities:

- **Decode**: point `window` at `globalThis` so libopenmpt's Emscripten probe does not enter its d8-shell branch and touch missing `os`; add `performance.now()` and `crypto.getRandomValues()` (filled from `Math.random`, for non-cryptographic use only).
- **Encode**: minimal `TextEncoder`/`TextDecoder` UTF-8 implementations for comments and tags; `atob`/`btoa`; `document = { currentScript: null, title: '' }` for libFLAC's Emscripten probe; a small `Buffer` (`from` base64/UTF-8, `alloc`, `concat`, `isBuffer`) so wasm-media-encoders' Ogg Vorbis loader can decode its inline data URI.
- Guards (`typeof … === 'undefined'`) let both bundles coexist in one isolate. All WASM is inline binary data; nothing is loaded from disk or the network.

## Java-side data channels

### Decode

1. Validate the open engine, non-empty input and optional format hint, normalizing aliases/case.
2. `createV8ValueTypedArray(Uint8Array, n)` + `fromBytes` copies encoded bytes once; private globals and the hint invoke `__jaudioBridge.decode(...)`.
3. A `V8ValuePromise` settles while `RunOnce` drives microtasks. The bridge always resolves to `{ok,value}` or `{ok,error}`; JS exceptions never cross JNI.
4. `value.channels` is `Float32Array[]`; Java copies each channel with `toFloats()`, validates sample rate, channel count and equal non-empty frame counts, then builds immutable `AudioData`.
5. Every V8 reference closes in finally and relay globals reset to `undefined`.

### Encode

1. Validate planar `float[][]` (at least one channel, every channel non-empty and equal length) and positive `sampleRate`. The `AudioData` overload uses its sample rate and internal channel view without mutating PCM.
2. An immutable builder produces `EncodeOptions`; Java serializes options safely to JSON (adding `sampleRate`), covering tags, bit depth, compression, bitrate, markers/regions and more.
3. Java allocates one `Float32Array(frames)` per channel and fills it with `fromFloats`, places the typed arrays in a `V8ValueArray`, and invokes `__jaudioEncodeBridge.encode(format, channels, optionsJson)` through private globals.
4. JS awaits `encode[format](channels, options)` and runs `new Uint8Array(output)`, detaching into an exact-length, offset-zero array independent of WASM memory. It returns `{ok, value, format, mimeType}`.
5. Java reads it with `toBytes()`, validates non-empty output and builds immutable `EncodedAudio` with canonical format, MIME and a byte copy. V8 references and globals are cleared in finally.

### Two TypedArray details

- **Reading Float32Array**: upstream trims Vorbis/Opus/DSD padding with `subarray(0, samplesDecoded)`; Javet 6.0.5 `toFloats()` copies the whole backing store (the Opus fixture read 15,048 frames instead of 14,400 valid ones). The bridge materializes the view with `new Float32Array(view)` in `collect()`, matching Node exactly.
- **Writing back Uint8Array**: encoder output in Node/browsers may be a view into WASM memory; the bridge first copies with `new Uint8Array(output)`, then Java reads the exact bytes via `toBytes()`, avoiding offset or buffer-reuse truncation.

## Threading model and lifecycle

- Javet `V8Runtime` is a single-threaded isolate. Every external `JaudioEngine` method is `synchronized`; decode and encode share one monitor, making one engine serialized and thread-safe.
- Static `Jaudio` keeps a process-wide engine in a lazy holder, reusing initialization and WASM caches (first call about 0.4–0.5 s).
- Parallelism comes from engines: each `JaudioEngine` owns an isolate and loads both bundles; WASM caches are not shared across isolates.
- `close()` is idempotent and releases the runtime; subsequent `encode`, `decode`, `detect` calls throw `IllegalStateException`. No background threads or child processes exist, so there is nothing to cancel.
- [Concurrency results](/en/performance/concurrency): eight independent engines reached 8,681.54 decodes/s for FLAC decode (5.19×) and 4,343.10 encodes/s for FLAC encode (5.85×). Eight threads sharing one engine retained about 94% and 98% of single-engine throughput respectively, with zero errors. One 27 ms Ogg Vorbis encode blocks other callers of that engine, so batch encoding deserves an engine pool.

## Error and resource safety

- `UnsupportedFormatException` means this build lacks the requested decoder or encoder; malformed Java structures/options throw `IllegalArgumentException`, null contracts throw `NullPointerException`, and upstream encoder/decoder rejections throw `JaudioException` from pure-data bridge errors.
- Each call loads and releases its own decoder/encoder; failures do not poison the isolate. Forty-two integration tests cover round trips, tags, bit depths, aliases, recovery, immutability and concurrency; the engine remains usable after errors.
- Stress runs completed 11,570 mixed decodes and 3,396 mixed encodes with zero errors. After explicit GC the JVM heap fell to about 9.1 MiB and 9.0 MiB respectively, with no persistent growth observed; V8/WASM native memory is outside that metric.
- Encoder output is a complete byte value object. Java arrays are owned after copying, and `EncodedAudio.bytes()` returns a defensive clone.

## License boundaries

- Default **decode** core excludes GPL/LGPL-2.1 decoders and their containers, but upstream prebuilt FLAC/Vorbis/Opus packages bundle **LGPL-3.0-or-later** `codec-parser@2.5.0`; the default artifact is not permissive-only.
- Default **encode** core excludes LAME (LGPL-2.0-or-later), FFmpeg AAC (LGPL-2.1-or-later), optional FDK-AAC (no patent grant) and the dependent M4A/MP4/ALAC code; it carries only MIT/BSD/Apache/TU-Berlin-declared encoder packages. The whole jar must still be assessed with decode's LGPL component.
- `META-INF/THIRD_PARTY_NOTICES.md` and `META-INF/licenses/` inside the jar carry complete notices and license texts. `--full` produces local bundles with GPL/LGPL/FDK components and is not a default artifact.

## Current scope and trade-offs

- **Whole-buffer API**: `decode` maps a complete encoded buffer to `AudioData`; `encode` maps complete PCM to `EncodedAudio`. Upstream chunk/streaming codecs, metadata reading, binary pictures and tag-only rewrite are not exposed yet.
- **Memory**: encoding keeps input PCM, V8 `Float32Array` copies, WASM encoder state and output bytes alive together. A 0.30 s 48 kHz stereo fixture is only about 115 KiB of PCM, but long masters need memory sized by frame count.
- **Resampling**: no separate resample/mix API; `sampleRate` describes the input. Opus/WebM resample internally upstream; other formats require processing PCM in Java and passing the new rate.
- **Native libraries and temp directory**: Javet extracts native libraries into `java.io.tmpdir`, which must be writable.
- **Not a security boundary**: untrusted media runs inside a V8 isolate, not an OS sandbox. Isolate high-risk inputs at a process/service boundary.
