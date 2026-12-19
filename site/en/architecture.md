---
title: Architecture
description: Why jaudio embeds V8 through JNI to reuse @audio/decode, plus the build pipeline, TypedArray data path, threading model and license boundaries.
---

# Architecture

## Why not simply wrap a WASM file in JNI?

`@audio/decode` is an ESM package running in a JavaScript host, not a linkable native library:

- most acoustic decoders are C/C++ compiled to WebAssembly (mpg123, libFLAC, libopus, libvorbis, libopenmpt, WavPack and others);
- WAV, AIFF, CAF, QOA, DSD, TTA and container demuxing are JavaScript;
- format detection, lazy loading, flushing, mono deduplication, sample trimming and WASM memory cleanup all live in upstream JS;
- published packages inline WASM into JS and invoke `WebAssembly.compile/instantiate` at runtime.

Wrapping a single `.wasm` in JNI would force a rewrite of the JS glue and container logic. Reimplementing every decoder in C/Rust would no longer be the upstream result and would drift in format coverage and behaviour.

## Alternatives considered

| Approach | Reuses upstream | Deployment | Trade-off |
|---|---|---|---|
| Hand-written JNI decoders | No | Native library per platform | Workload, format gaps and behavioural drift |
| **JNI + embedded V8 (jaudio)** | **Yes, runs upstream bundle unchanged** | One V8 native library per platform, inside the JVM | Universal jar ~79 MB; bare V8 differs from browser/Node hosts |
| Node child process | Yes | System Node or bundled Node per platform | Process management, IPC serialization and heavier deployment |
| GraalJS / Nashorn / Rhino | Uncertain | Pure JVM or Truffle | Full WebAssembly JS API and upstream browser glue compatibility are unpredictable |
| Rewrite in Java or switch libraries | No | Pure JVM | Diverges from upstream; no mature pure-Java implementations for niche formats |

[Javet](https://github.com/caoccao/Javet) 6.0.5 provides JNI bindings to V8 15.9 inside the JVM, including `WebAssembly.compile/instantiate`, TypedArrays, Promises and BigInt, with native jars for common macOS/Linux/Windows architectures. It balances upstream reuse, direct Java calls and zero external Node best.

## Build pipeline

```text
Upstream @audio/decode 4.4.0 (pinned commit)
        │ npm ci + esbuild
        ▼
jaudio-bundle.js  (upstream orchestration + registrations + inline WASM)
        │ checked in as a classpath resource inside the jar
        ▼
JVM ──JNI──▶ Javet V8Runtime ──executes IIFE──▶ globalThis.__jaudioBridge
                                                   │
byte[] ──Uint8Array──▶ @audio/decode ──Float32Array[]──▶ AudioData
```

`scripts/build-js.mjs` pins `audiojs/decode` at `58c36d894fb2f59e0d943d61f1b584d2777db7a2`, installs dependencies from the upstream lockfile, removes `reg(...)` lines outside the core allow-list from `audio-decode.js`, and uses esbuild to inline the bridge entry and every dynamic import into one IIFE. `import.meta.url` is defined as `file:///jaudio/jaudio-bundle.js` solely to satisfy Emscripten path probing.

## Bare-V8 host shims

Javet's V8 mode provides ECMAScript and WebAssembly but neither Node's `process`/`Buffer` nor a browser. Upstream packages are built mostly as browser bundles. Prototype testing showed most decoders work directly, while libopenmpt's Emscripten glue needs:

- `globalThis.window = globalThis`: otherwise environment probing enters the d8 shell branch and touches undefined `os`.
- `performance.now()`: libopenmpt's glue needs a clock.
- `crypto.getRandomValues()`: used during Emscripten setup; jaudio fills it from `Math.random`, which is only for non-cryptographic needs here.

The `TextDecoder` fallback used by upstream prebuilt browser bundles is already present. Shims exist only in the JS bundle entry; Java callers need no Node or browser.

## Java-side data path

1. The `JaudioEngine` constructor creates a `V8Runtime`, executes the bundle and reads `__jaudioBridge.formats` into an immutable set for that engine.
2. Decoding validates input, trims/lowercases and alias-normalizes the format hint. An explicit format absent from this build immediately throws `UnsupportedFormatException`.
3. `runtime.createV8ValueTypedArray(Uint8Array, n)` allocates a V8 view and `fromBytes` copies encoded input once. Bytes and format travel through engine-private global relay variables.
4. Evaluating `__jaudioBridge.decode(...)` returns a `V8ValuePromise`; `V8AwaitMode.RunOnce` drives microtasks while it is pending.
5. The bridge always resolves to `{ok:true,value}` or `{ok:false,error}` instead of throwing JS exceptions across JNI. Java branches on `ok` to read channels or throw a mapped exception.
6. `value.channels` is a `Float32Array[]`. Java calls `toFloats()` per channel, validates sample rate, channel count and equal non-empty frame counts, then constructs immutable `AudioData`.
7. Every V8 reference closes in try-with-resources/finally and relay globals reset to `undefined`, preventing reference-table leaks or long-lived encoded buffers.

### A subtle TypedArray issue

For formats with tail padding such as Vorbis, Opus and DSD, upstream trims valid frames with `channel.subarray(0, samplesDecoded)`.
In Javet 6.0.5, `V8ValueTypedArray.toFloats()` was observed copying the entire backing store: the Opus fixture should yield 14,400 frames but direct reading returned 15,048.

The bridge therefore materializes each channel with `new Float32Array(view)` in `collect()`, producing an offset-zero array of the exact view length. Java's later read now matches upstream in Node.js exactly. The extra JS copy is a necessary correctness cost.

## Threading model and lifecycle

- Javet `V8Runtime` is an isolate-level single-threaded object and cannot be re-entered concurrently. Every external `JaudioEngine` method is `synchronized`, making one instance both serialized and thread-safe.
- Static `Jaudio` holds a process-wide default engine in a lazy holder, reusing first initialization (about 0.4–0.5 s locally) and the compiled WASM cache. Calls are serialized on that instance too.
- Parallelism comes from engines: each `JaudioEngine` owns an isolate and can be used by its own worker. WASM module caches are not shared across isolates.
- `close()` is idempotent and releases the runtime; later calls throw `IllegalStateException`. There are no background threads or processes to cancel. [Concurrency measurements](/en/performance/concurrency) show eight independent engines at 5.39× scaling, while one shared engine retained about 93% of single-engine throughput with zero errors.

## Error and resource safety

- `UnsupportedFormatException` means this build has no decoder. Invalid input, corrupted data or a forced wrong decoder throws `JaudioException`. `NullPointerException` is reserved for broken non-null contracts.
- JS catches every synchronous/asynchronous error and serializes it to plain data. On a mid-decode failure upstream frees its decoder; the bridge holds no cross-call decoder state.
- Each call loads and releases its decoder independently, so failures do not poison the isolate. Development checks after repeated decodes, injected errors and close reported no unrecycled V8 object warnings.
- Stress testing completed 11,344 mixed decodes with zero errors; after explicit GC the JVM heap fell back to about 9.1 MiB. See [stress test](/en/performance/stress) and [system load](/en/performance/system-load).

## License boundaries

The default core allow-list omits GPL and LGPL-2.1 codecs AAC, AC-3, DTS, APE, E-AC-3, WMA and containers depending on them. However, upstream prebuilt FLAC/Vorbis/Opus packages bundle `codec-parser@2.5.0`, declared LGPL-3.0-or-later, so the default artifact is not exclusively permissive. jaudio carries complete third-party notices and license texts inside the jar and discloses this prominently on [Formats & Licenses](/en/guide/formats). Downstreams that cannot accept LGPL may adjust the allow-list and build privately.

## Current scope and trade-offs

- **Whole-buffer decoding**: the public API maps one complete input to one `AudioData`. Upstream chunked/streaming decoders and tag metadata are not yet exposed to Java; doing this well needs incremental handles and lifecycle design rather than half-finished APIs.
- **Memory**: encoded input, V8 intermediates and Java PCM coexist, so large inputs need heap. `AudioData` accessors return copies for immutability; that copy cost is included in call latency.
- **Native libraries and temp directory**: Javet extracts platform libraries to `java.io.tmpdir` and loads them. Read-only-root containers need a writable temp mount.
- **Not a security boundary**: untrusted media still runs inside a V8 isolate, not an OS process sandbox. High-risk workloads should isolate at the service boundary.
