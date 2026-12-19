# jaudio

[简体中文](README.md) | **English** | [Documentation](https://bit.uscan.cn/jaudio/en/) | [中文站点](https://bit.uscan.cn/jaudio/)

**Use [`@audio/decode`](https://github.com/audiojs/decode) JS/WASM audio decoding directly from the JVM.**

jaudio is a cross-platform Java library. It embeds V8 inside the JVM process through [Javet](https://github.com/caoccao/Javet)'s JNI binding and runs the upstream `@audio/decode 4.4.0` decoders. Callers install no Node.js, start no child process and never touch WASM: feed encoded bytes and receive one `float[]` PCM channel per channel.

> **Version policy:** jaudio tracks the wrapped `@audio/decode` version; both are **4.4.0**.
> Maven coordinates: `io.github.maxid:jaudio:4.4.0`. Java package: `io.github.maxid.jaudio`. Repository: [maxid/jaudio](https://github.com/maxid/jaudio).

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.Jaudio;

import java.nio.file.Files;
import java.nio.file.Path;

AudioData audio = Jaudio.decode(Files.readAllBytes(Path.of("song.ogg")));

System.out.printf("%s, %d Hz, %d channels, %d frames (%.2f s)%n",
        audio.format(), audio.sampleRate(), audio.channelCount(),
        audio.frameCount(), audio.durationSeconds());

float[] left = audio.channel(0);              // one-channel copy
float[][] channels = audio.channels();        // deep copy of all channels
float[] interleaved = audio.interleaved();    // frame-interleaved copy
```

## Why JNI plus embedded V8?

Upstream `@audio/decode` is **JS + WASM**, not a C library JNI can link directly. Besides the acoustic decoders compiled to WebAssembly, a large amount of JavaScript handles format detection, container demuxing, stream assembly, channel trimming and errors. Wrapping only a WASM binary would lose that work. jaudio lets an embedded V8 run upstream unchanged:

```text
Java caller
    │  AudioData / JaudioEngine
    ▼
jaudio Java API (io.github.maxid.jaudio)
    │  JNI (Javet 6.0.5)
    ▼
in-process V8 15.9 isolate
    │  jaudio-bundle.js = @audio/decode 4.4.0 + decoders + inline WASM
    ▼
Float32Array channels ──direct TypedArray copy──▶ Java float[] / AudioData
```

- **No Node process**: no child process, pipe, JSON/base64 or inter-process serialization; decoding happens inside the current JVM.
- **Upstream reuse**: decoders, WASM and format detection come from a pinned upstream commit; the bridge only supplies host shims, error collection and result normalization.
- **Efficient data exchange**: encoded bytes enter as `Uint8Array` and PCM returns as `Float32Array`, never as strings.
- **A real Java API**: immutable `AudioData`, an `AutoCloseable` engine and explicit `JaudioException` / `UnsupportedFormatException`.

The full design record, including alternatives, threading and the TypedArray compatibility fix, is on the [English Architecture page](https://bit.uscan.cn/jaudio/en/architecture.html) and in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (Chinese).

## Bilingual documentation site and measured performance

The VitePress site under [`site/`](site) deploys to GitHub Pages through GitHub Actions:

- English site: <https://bit.uscan.cn/jaudio/en/>
- 中文站点：<https://bit.uscan.cn/jaudio/>

It includes quick-start, formats and licenses, architecture, build/release notes and dedicated **stress**, **concurrency** and **system-load** sections rendered from measured JSON results.

> **Deployment URL note:** the GitHub Pages user site under `maxid/maxid.github.io` binds the custom domain `bit.uscan.cn`, and project sites inherit it. GitHub's API reports `https://bit.uscan.cn/jaudio/` as the project URL; `https://maxid.github.io/jaudio/` is redirected by GitHub to that domain. Use the HTTPS custom-domain links above. If the user-site custom domain is removed later, update the site's `SITE` constant and documentation links back to `maxid.github.io/jaudio/`.

Snapshot from 2026-12-19 on an Apple M1 Max (10 logical CPUs / 64 GiB, shared development host):

| Metric | Measured |
|---|---:|
| Per-format sustained stress (16 formats) | WAV up to 5,267.7 decodes/s; GSM at 3,306.8× realtime |
| 15-second mixed workload | 11,344 decodes, 756.14 decodes/s, 449.0× realtime, 0 errors |
| Mixed-workload latency | p50 1.041 ms · p95 3.616 ms · p99 3.938 ms |
| Eight independent engines on FLAC | 8,153.13 decodes/s, 5.39× speedup, 67.4% efficiency, 0 errors |
| Eight threads sharing one engine | 1,402.30 decodes/s, about 92.7% of one standalone engine, 0 errors |
| Host load during stress | Avg 1-minute load 13.64 (started near 15.93); host CPU 35.1% avg, JVM process 10.6% avg |
| JVM heap after explicit GC | About 9.1 MiB, below the 15.9 MiB observed before stress |

Raw results, fixtures and a dependency-free harness live in [`benchmarks/`](benchmarks). Site components import the result JSON directly; the checked-in snapshot is not a live monitor. See the site's performance section for methodology, host load and limits.

## Platforms and runtime

| Item | Support |
|---|---|
| OS / CPU | macOS arm64, macOS x86_64, Linux x86_64, Linux arm64, Windows x86_64 |
| Java | JDK 11 or newer (compiled with `--release 11`; verified on JDK 11 and 17) |
| Decoder runtime | Javet 6.0.5 with embedded V8 15.9, provided through Maven or the universal `-all.jar`; no system Node.js |
| Native loading | Javet extracts the matching V8 library into the JVM temp directory; `java.io.tmpdir` must be writable |

> Javet 6.0.5 has no Windows arm64 desktop V8 artifact. Windows support is x86_64 only.

## Quick start

### Option A: one universal jar

`jaudio-4.4.0-all.jar` (about 79 MB) bundles native libraries for all five platforms, the upstream JS/WASM codecs and license texts. Put it on the classpath and run:

```bash
mvn package -DskipTests
javac -cp target/jaudio-4.4.0-all.jar App.java
java  -cp target/jaudio-4.4.0-all.jar:. App
```

Use `;` as classpath separator on Windows. The jar can also be used as a single library in an IDE or module path.

### Option B: Maven dependency

jaudio is not yet published to Maven Central. Download an artifact from [GitHub Releases](https://github.com/maxid/jaudio/releases) or install locally from the repository root:

```bash
mvn install
```

Then declare:

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.4.0</version>
</dependency>
```

The regular `jaudio-4.4.0.jar` (about 1.1 MB) contains Java classes, the JS bundle and license material. Javet and the five platform native jars resolve transitively. Standard Maven repository publishing can promote the same coordinates.

### Complete example

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.Jaudio;
import io.github.maxid.jaudio.JaudioEngine;
import io.github.maxid.jaudio.UnsupportedFormatException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public class App {
    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]);

        // 1. Auto-detect and decode the complete file
        AudioData audio = Jaudio.decode(input);
        System.out.println(audio);

        // 2. Inspect the signature without decoding PCM
        Optional<String> label = Jaudio.detect(Files.readAllBytes(input));
        System.out.println("detected format: " + label.orElse("unknown"));

        // 3. Raw GSM frames have no header and need a hint
        byte[] rawGsm = Files.readAllBytes(Path.of("raw-gsm.bin"));
        AudioData speech = Jaudio.decode(rawGsm, "gsm");
        float[] pcm = speech.channel(0);

        // 4. Explicit lifecycle or parallel decoding: use independent engines
        try (JaudioEngine engine = Jaudio.newEngine()) {
            AudioData first = engine.decode(Files.readAllBytes(input), "ogg");
            System.out.println(first.sampleRate() + " Hz");
        }

        try {
            Jaudio.decode(new byte[]{1, 2, 3}, "aac");
        } catch (UnsupportedFormatException e) {
            System.out.println("Format is not in this build: " + e.getMessage());
        }
    }
}
```

## Core formats included by default

The default core build registers **19 canonical names**:

| Canonical | Description | Aliases | Upstream package / engine | Upstream-declared license |
|---|---|---|---|---|
| `mp3` | MPEG Layer III | — | `@audio/decode-mp3` / mpg123 WASM | MIT |
| `flac` | FLAC | — | `@audio/decode-flac` / libFLAC WASM | MIT; bundles `codec-parser` as **LGPL-3.0-or-later** |
| `opus` | Ogg Opus, including multichannel | — | `@audio/decode-opus` / libopus WASM | MIT; bundles `codec-parser` as **LGPL-3.0-or-later** |
| `oga` | Ogg Vorbis | `ogg`, `vorbis` | `@audio/decode-vorbis` / libvorbis WASM | MIT; bundles `codec-parser` as **LGPL-3.0-or-later** |
| `wav` | PCM 8/16/24/32-bit, float32/64, A-law, µ-law, MS/IMA ADPCM | `wave` | `@audio/decode-wav` / pure JS | MIT |
| `qoa` | Quite OK Audio | — | `@audio/decode-qoa` | MIT |
| `aiff` | AIFF / AIFF-C | `aif` | `@audio/decode-aiff` / pure JS | MIT |
| `caf` | Apple Core Audio Format | — | `@audio/decode-caf` / pure JS | MIT |
| `amr` | AMR-NB / AMR-WB | — | `@audio/decode-amr` / opencore-amr WASM | Apache-2.0 |
| `gsm` | Raw GSM 06.10 frames; **requires a hint** | — | `@audio/decode-gsm` / libgsm WASM | MIT |
| `wv` | WavPack | `wavpack` | `@audio/decode-wavpack` / libwavpack WASM | BSD-3-Clause |
| `tta` | True Audio lossless | — | `@audio/decode-tta` / pure JS | MIT |
| `mpc` | Musepack SV7 / SV8 | — | `@audio/decode-mpc` / libmpcdec WASM | BSD-3-Clause |
| `dsf`, `dff` | DSD (DSF / DSDIFF) rendered to PCM | — | `@audio/decode-dsd` / pure JS | MIT |
| `mod`, `xm`, `s3m`, `it` | Tracker modules (MOD/XM/S3M/IT/MPTM and more) | — | `@audio/decode-mod` / libopenmpt WASM | BSD-3-Clause |

Format hints are case-insensitive and trimmed. `Jaudio.supportedFormats()` returns the canonical names actually registered in the current build.

**Not included by default**: AAC, ALAC, M4A, MP4/MOV/MKV/WebM/AVI containers, AC-3, DTS, E-AC-3, APE and WMA. Upstream licenses for these are GPL-2.0, GPL-2.0-or-later or LGPL-2.1-or-later, or container packages depend on those decoders. Upstream also bundles `codec-parser` (LGPL-3.0-or-later) into its prebuilt FLAC/Vorbis/Opus packages, so **core is not permissive-only**. Full details and license texts are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

### Optional local full bundle

Projects that accept GPL/LGPL can generate every upstream codec locally:

```bash
node scripts/build-js.mjs --full --out src/main/resources/io/github/maxid/jaudio/jaudio-bundle.js
mvn -DskipTests package
# Restore the default core bundle:
node scripts/build-js.mjs && mvn -DskipTests package
```

The full bundle was verified with AAC/M4A, ALAC, AC-3, DTS, E-AC-3, APE, WMA, audio tracks from MP4/MOV, WebM/MKV and AVI; `Jaudio.supportedFormats()` reports 31 labels. It is a local opt-in artifact, not the default download; satisfy all upstream GPL/LGPL obligations before distributing it.

## API overview

Every public type lives in `io.github.maxid.jaudio`:

| API | Purpose |
|---|---|
| `Jaudio.decode(byte[] / Path / InputStream)` | Detect the format and decode a complete input to `AudioData` |
| `Jaudio.decode(..., String format)` | Force a canonical format or alias, for raw GSM or ambiguous payloads |
| `Jaudio.detect(byte[])` | Return an `Optional<String>` format label |
| `Jaudio.supportedFormats()` | Immutable, sorted canonical names registered in this build |
| `Jaudio.newEngine()` / `new JaudioEngine()` | Create an independent, explicitly closeable engine |
| `AudioData.sampleRate()` / `channelCount()` / `frameCount()` / `durationSeconds()` | Audio properties |
| `AudioData.format()` | Detected label (for example `oga`, `wv`) or requested canonical name |
| `AudioData.channel(int)` / `channels()` / `interleaved()` | Copied PCM for one channel, all channels or interleaved frames |

Semantics:

- **Input**: `byte[]`, `Path` and `InputStream` decode a complete input. Streams are consumed to EOF but never closed. Path/stream overloads declare `IOException`.
- **Output**: contiguous 32-bit float PCM per channel, normally in `[-1.0, 1.0]`; channel order follows upstream (WAV order for surround). DSD filters may briefly exceed 1.0.
- **Immutable results**: `AudioData` never exposes internal arrays; every accessor returns defensive copies.
- **Hints**: `null` or blank means auto-detect. Explicit formats absent from this build immediately throw `UnsupportedFormatException`; auto-detecting a known but excluded format such as M4A maps to the same exception.
- **Errors**: empty input, unknown signatures, corrupted data and a forced wrong decoder throw `JaudioException`. A null input throws `NullPointerException`; a failed file/stream read throws `IOException`.
- **Recovery**: the bridge normalizes decoder errors into plain result objects and always closes V8 references, so one bad input does not poison later calls.

### Threading and lifecycle

- One `JaudioEngine` is thread-safe: calls are serialized by its monitor. For parallel throughput create multiple engines, each owning an independent V8 isolate and WASM cache.
- The static `Jaudio` facade lazily creates a process-wide engine and reuses initialization (about 0.4–0.5 s locally) and compiled WASM. Use `try (JaudioEngine engine = ...)` for deterministic release.
- `close()` is idempotent; calls after close throw `IllegalStateException`. Closing one engine never affects another or the static facade.

## Build, benchmarks and site

```bash
mvn test          # compile and run 30 integration tests
mvn package       # regular jar + five-platform universal -all.jar

mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs

cd site
npm ci
npm run build     # output: site/.vitepress/dist; base path /jaudio/
```

Building Java artifacts needs only **JDK 11+ and Maven 3.8+**. The core bundle is checked in. Regenerating it with `node scripts/build-js.mjs` needs Git, Node.js 18+, npm and first-run network; the script pins `audiojs/decode@58c36d894fb2f59e0d943d61f1b584d2777db7a2`, runs upstream `npm ci` against its lockfile and registers only allow-listed formats. The bridge entry is [scripts/js/bridge-entry.js](scripts/js/bridge-entry.js). `node scripts/check-version.mjs` enforces alignment among the Maven version, upstream version and bridge version.

The benchmark harness in `benchmarks/` is dependency-free and uses JDK 17 management APIs. Outputs land in `benchmarks/results/` as three JSON files: environment, stress and concurrency. Adjust duration with `--format-ms`, `--mixed-ms`, `--rounds` or `--target-ms`.

Project layout:

```text
src/main/java/io/github/maxid/jaudio/    API: Jaudio, JaudioEngine, AudioData, exceptions
src/main/resources/.../jaudio-bundle.js   generated upstream JS/WASM bundle (checked in)
scripts/build-js.mjs                     reproducible bundle builder
scripts/js/bridge-entry.js               Java↔JS bridge entry and bare-V8 host shims
src/test/                                30 integration tests and fixture provenance
benchmarks/                              stress/concurrency harness, measured JSON and sync script
site/                                    bilingual VitePress site, benchmark Vue components and theme
examples/Smoke.java                      standalone universal-jar smoke example
licenses/                                third-party license texts
docs/ARCHITECTURE.md                     architecture and design record (Chinese; English on the site)
```

GitHub Pages deploys through [.github/workflows/pages.yml](.github/workflows/pages.yml) on pushes to `main` or manual dispatch. Pages is enabled for this repository with **GitHub Actions** as its source (a recreated repository must enable Pages again under **Settings → Pages → Source**). The main CI workflow builds the site and checks bundle reproducibility and version alignment.

## Verification

Actually executed in the development environment:

- `mvn clean verify`: all 30 tests pass. Twenty real-fixture decode cases cover 18 of 19 core labels directly (`it` uses an upstream MPTM fixture plus an `it` hint; `s3m` renders 600 seconds / 28.8 million frames with the upstream fixture and is excluded from the fast suite, but was decoded successfully in a standalone universal-jar run). Tests also cover exact sample comparison against a PCM WAV, bit-exact FLAC/AIFF/CAF output, aliases, detection, explicit M4A rejection, malformed input, path/stream overloads, immutability, concurrency and close behaviour.
- Baseline comparison with upstream `@audio/decode 4.4.0` on Node.js 24: sample rate, channels, frame count and per-channel RMS agree. This comparison caught and fixed Javet's `Float32Array.subarray` reading range.
- Standalone `javac`/`java` smoke runs with only `target/jaudio-4.4.0-all.jar` (`examples/Smoke.java`).
- A temporary local Maven repository and an external consumer declaring only `io.github.maxid:jaudio:4.4.0` resolved all five platform artifacts and ran correctly.
- JDK 17 (Tencent Kona) and JDK 11 (Corretto 11.0.28) both run the universal jar.

  | Platform | Verification | Result |
  |---|---|---|
  | macOS arm64 | Native host, JDK 17 and JDK 11, universal jar directly | Pass |
  | macOS x86_64 | Rosetta + Temurin 17 x86_64 JRE, universal jar, multi-format | Pass |
  | Linux arm64 | Docker `eclipse-temurin:17-jre` (linux/arm64), universal jar, multi-format | Pass |
  | Linux x86_64 | Docker `--platform linux/amd64` (OrbStack emulation), universal jar, multi-format | Pass |
  | Windows x86_64 | GitHub Actions `windows-latest` runner executed `mvn verify` and the standalone universal-jar smoke test | Pass |

  CI configures Temurin 11 on Linux x64/arm64, macOS arm64/x64 and Windows x64, plus bundle reproducibility, version alignment and VitePress site build checks. After pushing to `main`, all seven CI jobs (five platforms, bundle reproducibility and bilingual site build) passed, and the GitHub Pages workflow built and deployed successfully. Live Chinese and English home, stress and concurrency pages were fetched over HTTPS and verified.

- Stress, concurrency and system-load benchmarks ran end to end: 16 formats × 2 s plus a 15 s mixed workload (11,344 decodes, 0 errors); 1/2/4/8 independent engines × 3 rounds plus 2,048 calls on a shared engine (0 errors); CPU, load and heap sampled every 250 ms. Raw data is in `benchmarks/results/`.
- The full local bundle was also tested: generated into a temporary resource, built, exercised with the real Java API on M4A, AAC, ALAC, AC-3, DTS, APE, WMA, E-AC-3, MP4 (AAC), WebM (Opus), AVI (MP3) plus a WAV regression (12 fixtures), then the default core bundle was restored and the final build rerun.
- VitePress production build succeeds for 18 bilingual content pages. Chromium screenshots and console checks covered Chinese and English homes, stress/concurrency/system-load pages, a guide page and mobile layouts with zero console errors or failed requests.
- The repository is pushed to `main`, tag `v4.4.0` points at the validated commit, and GitHub Pages is enabled with Source: GitHub Actions and deployed; live resources were verified over HTTPS.

## Current scope and limitations

- **Whole-buffer decoding** only: upstream chunked/streaming decoders, `decode.stream`, tag metadata and picture parsing are not exposed yet.
- **Decode only**: no encoding, resampling, mixing or WAV writing.
- **Memory model**: input, V8 intermediates and Java PCM coexist, so large files need matching JVM/V8 memory. Complete audio returns in one result rather than sharing mutable decoder state across calls.
- **Native extraction**: Javet needs a writable temp directory; restricted read-only-root containers must mount one. On JDK 24+, native-access warnings may require the JDK's `--enable-native-access` option for the unnamed module.
- **Not a security boundary**: decoders parse untrusted bytes inside a V8 isolate, not a process sandbox; isolate high-risk media workloads at the service level.

## License

jaudio's own Java and bridge code uses [Apache License 2.0](LICENSE). Upstream decoders, `codec-parser`, Javet/V8 and test fixtures carry their own terms; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). In particular, the default core FLAC/Vorbis/Opus paths include upstream-bundled `codec-parser` under LGPL-3.0-or-later. Evaluate that against your distribution requirements.
