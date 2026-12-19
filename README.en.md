# jaudio

[简体中文](README.md) | **English** | [Documentation](https://bit.uscan.cn/jaudio/en/) | [中文站点](https://bit.uscan.cn/jaudio/)

**Use [`@audio/decode`](https://github.com/audiojs/decode) and [`@audio/encode`](https://github.com/audiojs/encode) JS/WASM codecs directly from the JVM.**

jaudio is a cross-platform Java library. It embeds V8 15.9 inside the JVM through [Javet](https://github.com/caoccao/Javet)'s JNI binding and runs upstream `@audio/decode 4.4.0` and `@audio/encode 1.13.0` in one isolate. Callers install no Node.js, start no child process and never load WASM manually:

- **Decode**: `byte[]` / `Path` / `InputStream` → immutable `AudioData` (one `float[]` PCM channel per channel).
- **Encode**: `AudioData` or your own `float[][]` PCM → immutable `EncodedAudio` (complete bytes, canonical format and MIME).

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.EncodeOptions;
import io.github.maxid.jaudio.EncodedAudio;
import io.github.maxid.jaudio.Jaudio;

import java.nio.file.Files;
import java.nio.file.Path;

AudioData pcm = Jaudio.decode(Files.readAllBytes(Path.of("song.mp3")));

EncodedAudio flac = Jaudio.encode(pcm, "flac", EncodeOptions.builder()
        .compression(5)
        .tag("title", "Archive copy")
        .tag("artist", "maxid")
        .build());
Files.write(Path.of("archive.flac"), flac.bytes());
```

## Version and coordinates

- **jaudio release**: `4.5.0`, the feature release that keeps `@audio/decode 4.4.0` compatibility and adds `@audio/encode 1.13.0`. From here jaudio uses its own semantic version; both upstream pins live in `pom.xml` properties `decode.version` / `encode.version`.
- **Maven coordinates**: `io.github.maxid:jaudio:4.5.0`.
- **Java package**: `io.github.maxid.jaudio`.
- **Automatic module name**: `io.github.maxid.jaudio`.
- **Repository**: [maxid/jaudio](https://github.com/maxid/jaudio) · **bilingual docs**: [English](https://bit.uscan.cn/jaudio/en/) / [中文](https://bit.uscan.cn/jaudio/).

## Why JNI plus embedded V8?

Both upstreams are **JS + WASM**, not directly linkable C libraries: acoustic codecs compile to WebAssembly, while format detection, demuxing/muxing, Opus resampling, flushing, channel handling, tags and error handling live in JS. Wrapping one `.wasm` in JNI would lose all of that; rewriting every codec would diverge from upstream.

jaudio bundles pinned upstream commits as classpath IIFEs and loads `__jaudioBridge` and `__jaudioEncodeBridge` in one `V8Runtime`:

```text
encoded bytes ──Uint8Array──▶ __jaudioBridge.decode ──Float32Array[]──▶ AudioData
                                                                     │
                                                AudioData / float[][] PCM
                                                                     ▼
EncodedAudio ◀──Uint8Array── __jaudioEncodeBridge.encode ◀──Float32Array[]
```

Bytes and PCM cross JNI as TypedArrays with no base64/JSON PCM payloads, and every V8 reference closes in `finally`. Alternatives, the dual-bundle pipeline, host shims and the TypedArray compatibility fix are documented in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (Chinese) and the [English Architecture page](https://bit.uscan.cn/jaudio/en/architecture.html).

> Earlier feedback asked to match `@audio/codec`, which does not exist on npm or in the audiojs GitHub organization; the decode-only release was aligned to `@audio/decode 4.4.0`. Adding encode to that release would republish the same GAV, and the two upstream versions now differ, so `4.5.0` is jaudio's own release version with `@audio/decode 4.4.0` and `@audio/encode 1.13.0` pinned separately and checked by `scripts/check-version.mjs`.

## Bilingual site and measured performance

The VitePress 1.6.4 site lives under [`site/`](site) and deploys to GitHub Pages through GitHub Actions:

- English: <https://bit.uscan.cn/jaudio/en/>
- 中文：<https://bit.uscan.cn/jaudio/>
- Navigation: quick start, encoding guide, encode/decode workflows, formats and licenses, build/release, architecture and measured performance.
- Performance pages are Vue components driven by checked-in result JSON and cover **both decode and encode**: stress, concurrency and system load.

> **Deployment URL note:** the GitHub Pages user site `maxid/maxid.github.io` binds the custom domain `bit.uscan.cn`, which project sites inherit. GitHub's API reports `https://bit.uscan.cn/jaudio/` as this project's URL; `https://maxid.github.io/jaudio/` is redirected by GitHub to that domain. Use the HTTPS custom-domain links above. If the user-site custom domain is removed later, update the site's `SITE` constant and README links back to `maxid.github.io/jaudio/`.

### Measured snapshot

Measured on 2026-12-19 on an Apple M1 Max (10 logical CPUs / 64 GiB, shared development host):

| Metric | Measured |
|---|---:|
| Per-format sustained decode stress | WAV up to 5,941.8 decodes/s; GSM at 3,576.5× realtime |
| 15-second mixed decode | 11,570 decodes, 771.29 decodes/s, 458.0× realtime, 0 errors |
| Mixed decode latency | p50 1.009 ms · p95 3.574 ms · p99 3.856 ms |
| Decode with 8 independent engines (FLAC) | 8,681.54 decodes/s, 5.19× speedup, 64.9% efficiency, 0 errors |
| Decode on a shared engine (8 threads) | 1,577.18 decodes/s, 94.3% of single-engine baseline, 0 errors |
| Per-format sustained encode stress | WAV up to 5,370.7 encodes/s; GSM at 1,756.7× realtime |
| 15-second mixed encode | 3,396 encodes, 226.06 encodes/s, 106.2× realtime, 0 errors |
| Mixed encode latency | p50 1.670 ms · p95 27.169 ms · p99 28.321 ms |
| Encode with 8 independent engines (FLAC) | 4,343.10 encodes/s, 5.85× speedup, 73.1% efficiency, 0 errors |
| Encode on a shared engine (8 threads) | 727.34 encodes/s, 98.0% of single-engine baseline, 0 errors |
| Host CPU during stress | Decode: 30.5% avg / 69.8% peak; encode: 35.3% avg / 69.8% peak |
| JVM heap after explicit GC | Decode 9.1 MiB; encode 9.0 MiB, both below each phase's starting level |

Background host load was high: 1-minute load ranged around 9–16 during decode stress and rose to roughly 16–20 during encode tests. Use absolute values for relative comparison within the same environment; Ogg Vorbis encoding is the slow outlier (about 27 ms median) and explains the mixed tail latency. Raw JSON is under [`benchmarks/results/`](benchmarks/results); methodology is in [`benchmarks/README.md`](benchmarks/README.md) (Chinese) and the [English performance section](https://bit.uscan.cn/jaudio/en/performance/).

## Platforms and runtime

| Item | Support |
|---|---|
| OS / CPU | macOS arm64, macOS x86_64, Linux x86_64, Linux arm64, Windows x86_64 |
| Java | JDK 11 or newer (`--release 11`; verified on JDK 11 and JDK 17) |
| Decode runtime | Javet 6.0.5 embedded V8 15.9 + `@audio/decode 4.4.0` bundle |
| Encode runtime | The same Javet V8 isolate + `@audio/encode 1.13.0` bundle |
| Native loading | Javet extracts the platform V8 library into the JVM temp directory; `java.io.tmpdir` must be writable |

> Javet 6.0.5 has no Windows arm64 desktop V8 artifact; Windows support is x86_64 only.

## Quick start

### Option A: one universal jar

`jaudio-4.5.0-all.jar` (about 80 MB) bundles all five-platform V8 natives, both upstream JS/WASM bundles and license material:

```bash
mvn package -DskipTests
javac -cp target/jaudio-4.5.0-all.jar App.java
java  -cp target/jaudio-4.5.0-all.jar:. App
```

Use `;` as classpath separator on Windows.

### Option B: Maven dependency

`pom.xml` includes the `nexus-central-release` profile for Maven Central; deployment and Portal confirmation are performed manually by the maintainer, as described in [docs/releasing.md](docs/releasing.md). Until `4.5.0` resolves from Central, download from [GitHub Releases](https://github.com/maxid/jaudio/releases) or run `mvn install` first:

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.5.0</version>
</dependency>
```

The regular `jaudio-4.5.0.jar` (about 1.7 MB) contains Java classes, both bundles and license material; Maven resolves Javet and the five platform jars transitively.

### Decode and encode example

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.EncodeOptions;
import io.github.maxid.jaudio.EncodedAudio;
import io.github.maxid.jaudio.Jaudio;
import io.github.maxid.jaudio.JaudioEngine;
import io.github.maxid.jaudio.UnsupportedFormatException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public class App {
    public static void main(String[] args) throws Exception {
        // 1. Decode a file to PCM; format is detected automatically
        AudioData audio = Jaudio.decode(Files.readAllBytes(Path.of("song.ogg")));
        System.out.printf("%s, %d Hz, %d channels, %d frames%n",
                audio.format(), audio.sampleRate(), audio.channelCount(), audio.frameCount());

        // 2. Inspect the signature without decoding PCM
        Optional<String> label = Jaudio.detect(Files.readAllBytes(Path.of("song.ogg")));

        // 3. Encode to FLAC, inheriting sample rate and channels from AudioData
        EncodedAudio flac = Jaudio.encode(audio, "flac", EncodeOptions.builder()
                .compression(5).tag("title", "song").tag("artist", "maxid").build());
        Files.write(Path.of("song.flac"), flac.bytes());
        System.out.println(flac.format() + " / " + flac.mimeType() + " / " + flac.size());

        // 4. Encode your own planar PCM: float[channel][frame]
        float[][] stereo = audio.channels();
        EncodedAudio opus = Jaudio.encode(stereo, audio.sampleRate(), "opus",
                EncodeOptions.builder().bitrate(96).application("audio").build());

        // 5. Raw GSM frames need a decode hint; explicit engine lifecycle
        try (JaudioEngine engine = new JaudioEngine()) {
            AudioData speech = engine.decode(Files.readAllBytes(Path.of("raw-gsm.bin")), "gsm");
            Files.write(Path.of("voice.gsm"), engine.encode(speech, "gsm").bytes());
        }

        try {
            Jaudio.encode(stereo, 44100, "mp3");   // default core has no MP3 encoder
        } catch (UnsupportedFormatException e) {
            System.out.println(e.getMessage());
        }
    }
}
```

## Formats in the default build

### Decode: 19 canonical names

`Jaudio.supportedFormats()` returns the actual set. Hints are case-insensitive; `null`/blank means auto-detect. Aliases: `ogg`/`vorbis → oga`, `wavpack → wv`, `wave → wav`, `aif → aiff`.

| Canonical | Description | Upstream package / engine | Upstream-declared license |
|---|---|---|---|
| `mp3` | MPEG Layer III | `@audio/decode-mp3` / mpg123 WASM | MIT |
| `flac` | FLAC | `@audio/decode-flac` / libFLAC WASM | MIT; bundles `codec-parser` as **LGPL-3.0-or-later** |
| `opus` | Ogg Opus, including multichannel | `@audio/decode-opus` / libopus WASM | MIT; bundles `codec-parser` as **LGPL-3.0-or-later** |
| `oga` | Ogg Vorbis | `@audio/decode-vorbis` / libvorbis WASM | MIT; bundles `codec-parser` as **LGPL-3.0-or-later** |
| `wav` | PCM 8/16/24/32-bit, float32/64, A-law, µ-law, MS/IMA ADPCM | `@audio/decode-wav` / pure JS | MIT |
| `qoa` | Quite OK Audio | `@audio/decode-qoa` | MIT |
| `aiff` | AIFF / AIFF-C | `@audio/decode-aiff` / pure JS | MIT |
| `caf` | Apple Core Audio Format | `@audio/decode-caf` / pure JS | MIT |
| `amr` | AMR-NB / AMR-WB | `@audio/decode-amr` / opencore-amr WASM | Apache-2.0 |
| `gsm` | Raw GSM 06.10 frames; **decode requires a hint** | `@audio/decode-gsm` / libgsm WASM | MIT |
| `wv` | WavPack | `@audio/decode-wavpack` / libwavpack WASM | BSD-3-Clause |
| `tta` | True Audio lossless | `@audio/decode-tta` / pure JS | MIT |
| `mpc` | Musepack SV7 / SV8 | `@audio/decode-mpc` / libmpcdec WASM | BSD-3-Clause |
| `dsf`, `dff` | DSD (DSF / DSDIFF) rendered to PCM | `@audio/decode-dsd` / pure JS | MIT |
| `mod`, `xm`, `s3m`, `it` | Tracker modules (MOD/XM/S3M/IT/MPTM and more) | `@audio/decode-mod` / libopenmpt WASM | BSD-3-Clause |

### Encode: 10 canonical names

`Jaudio.supportedEncodeFormats()` returns the actual set. Encoder names follow upstream, so Ogg Vorbis encodes as `ogg` while decode reports `oga`; both directions accept `ogg`/`oga`/`vorbis` aliases. Other aliases: `wave → wav`, `aif → aiff`, `wavpack → wv`.

| Canonical | Engine | Upstream-declared license | Capabilities / common options |
|---|---|---|---|
| `wav` | `@audio/encode-wav` / pure JS | MIT | 16-bit default; `bitDepth` 16/24/32, tags, markers/regions; fastest |
| `aiff` | `@audio/encode-aiff` / pure JS | MIT | 16/24-bit, tags |
| `caf` | `@audio/encode-caf` / pure JS | MIT | 16/32-bit |
| `qoa` | `@audio/encode-qoa` / pure JS | MIT | Lossy lightweight effects |
| `flac` | `@audio/encode-flac` / libFLAC WASM via libflac.js | MIT AND BSD-3-Clause | 16/24-bit, `compression` 0–8, tags |
| `ogg` | `@audio/encode-ogg` / libvorbis + libogg WASM | MIT AND BSD-3-Clause AND Apache-2.0 | `quality` 0–10, tags; slowest core encoder |
| `opus` | `@audio/encode-opus` / libopus WASM | MIT AND BSD-3-Clause | `bitrate`, `application` audio/voip/lowdelay, `complexity`, OpusTags |
| `webm` | `@audio/encode-webm` / EBML-Matroska muxer + `encode-opus` | MIT (MIT/BSD `encode-opus`) | `bitrate`, `application`; WebM/Opus container |
| `wv` | `@audio/encode-wavpack` / libwavpack WASM | BSD-3-Clause | 16/24/32-bit, `hybrid` lossy mode, APEv2 tags |
| `gsm` | `@audio/encode-gsm` / libgsm WASM | MIT AND TU-Berlin-2.0 | 8000 Hz mono raw frames only |

**Missing from default core**: on the decode side AAC/ALAC/M4A, MP4/MOV/MKV/WebM/AVI containers, AC-3/DTS/APE/E-AC-3/WMA; on the encode side MP3 (LAME LGPL-2.0-or-later), AAC (FFmpeg AAC LGPL-2.1-or-later, optional FDK-AAC), M4A/MP4 and ALAC routed through it. Calling `decode`/`encode` on them throws `UnsupportedFormatException`.

### License notes and local full build

- Default **decode** core avoids GPL/LGPL-2.1 decoders, but upstream FLAC/Vorbis/Opus packages bundle **LGPL-3.0-or-later** `codec-parser@2.5.0`; the default jar is not permissive-only.
- Default **encode** core excludes copyleft and FDK encoders; its declared licenses are MIT/BSD-3-Clause/Apache-2.0/TU-Berlin-2.0. The whole default jar must still be assessed together with decode's LGPL component.
- Component lists and full texts live in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and inside the jar at `META-INF/THIRD_PARTY_NOTICES.md` and `META-INF/licenses/`.

If your project accepts GPL/LGPL/FDK terms, generate full bundles locally:

```bash
node scripts/build-js.mjs --full
mvn -DskipTests package

# restore default core bundles and repackage
node scripts/build-js.mjs && mvn -DskipTests package
```

`--out-dir <dir>` stages output elsewhere; `--target decode|encode` builds one side. Full decode is about 6.4 MB and `Jaudio.supportedFormats()` reports **31** labels. Full encode is about 3.2 MB (including FDK-AAC installed as an optional npm dependency) and `Jaudio.supportedEncodeFormats()` reports **14** names (adding `mp3`, `aac`, `m4a`, `mp4`; choose ALAC with `codec("alac")` on `m4a`/`mp4`). Full builds include GPL-2.0-only, GPL-2.0-or-later, LGPL-2.0-or-later (LAME), LGPL-2.1-or-later (FFmpeg AAC, APE/E-AC-3/WMA), LGPL-3.0-or-later and Fraunhofer FDK (which explicitly grants no patent license) terms. They are **not default artifacts**; review and satisfy every upstream obligation before distributing them.

## API overview

Every public type lives in `io.github.maxid.jaudio`:

| API | Purpose |
|---|---|
| `Jaudio.decode(byte[] / Path / InputStream [, String format])` | Auto-detect or force a decoder; decode a complete input to `AudioData` |
| `Jaudio.encode(AudioData audio, String format [, EncodeOptions options])` | Encode using the audio's sample rate and channels |
| `Jaudio.encode(float[][] channels, int sampleRate, String format [, EncodeOptions options])` | Encode your own planar PCM |
| `Jaudio.detect(byte[])` | `Optional<String>` format label without decoding |
| `Jaudio.supportedFormats()` / `supportedEncodeFormats()` | Immutable sorted names actually registered in this build |
| `Jaudio.newEngine()` / `new JaudioEngine()` | Independent `AutoCloseable` engine with both APIs |
| `AudioData.sampleRate()` / `channelCount()` / `frameCount()` / `durationSeconds()` / `format()` | PCM properties and detected label |
| `AudioData.channel(int)` / `channels()` / `interleaved()` | Defensive PCM copies |
| `EncodedAudio.format()` / `mimeType()` / `size()` / `bytes()` | Canonical encoder name, MIME, byte count and defensive byte copy |
| `EncodeOptions.builder()` / `defaults()` | Bit depth, compression, bitrate, quality, application, complexity, hybrid, tags, markers, regions, chapters and more |

`EncodeOptions` holds options other than the input sample rate. It supports `bitrate`, `quality(0–10)`, `bitDepth(16/24/32)`, `compression(0–8)`, `application(audio/voip/lowdelay)`, `complexity(0–10)`, `hybrid`, advanced WavPack settings, `tag`/`meta` (strings, finite numbers, booleans; no binary pictures), `addMarker`/`addRegion`, `addChapter`, and full-build `profile`/`codec`. Invalid builder values throw `IllegalArgumentException`; format-specific limits (GSM is 8000 Hz mono only, FLAC rejects 32-bit) are checked upstream and surface as `JaudioException`.

Semantics:

- `byte[]`, `Path` and `InputStream` decode complete files; streams are read to EOF but never closed.
- `AudioData` and `EncodedAudio` are immutable; accessors return copies and encoded output is non-empty.
- Missing formats or encoders (e.g. `mp3` in default core) throw `UnsupportedFormatException`; empty input, unknown signatures, malformed data or options rejected upstream throw `JaudioException`.
- Null contracts throw `NullPointerException`; empty/mismatched PCM, non-positive sample rates and invalid builder values throw `IllegalArgumentException`; file/stream read failures throw `IOException`.

See the online [Encoding Guide](https://bit.uscan.cn/jaudio/en/guide/encoding.html) and [Encode/Decode Workflows](https://bit.uscan.cn/jaudio/en/guide/workflows.html).

### Threading and lifecycle

- Decode, encode and detect on one `JaudioEngine` share its monitor and are serialized safely. With eight threads sharing one engine, decode retained 94.3% and FLAC encode 98.0% of their standalone single-engine baselines, all with zero errors; lock waiting is the cost.
- For parallel throughput create multiple engines: each owns an isolate and WASM caches for both bundles. Eight independent engines measured 5.19× for decode and 5.85× for encode.
- `close()` is idempotent and releases the runtime; later encode/decode/detect calls throw `IllegalStateException` without affecting other engines or static `Jaudio`.
- One Ogg Vorbis encode takes about 27 ms and blocks other callers of the same engine; batch transcoding should use an engine pool and format-aware throttling.

## Build, benchmarks and site

```bash
mvn test          # 42 integration tests
mvn package       # regular jar + five-platform universal -all.jar

mvn -DskipTests package
benchmarks/run-benchmarks.sh   # decode/encode stress + concurrency + environment/system samples
node benchmarks/sync-site-data.mjs

cd site
npm ci
npm run build     # VitePress output: site/.vitepress/dist, base=/jaudio/
```

Building Java artifacts needs only JDK 11+ and Maven 3.8+. Rebuild one bundle with `node scripts/build-js.mjs --target decode|encode`; it needs Git, Node.js 18+, npm and first-run network, pins `audiojs/decode@58c36d894fb2f59e0d943d61f1b584d2777db7a2` and `audiojs/encode@ec691796d760d1f5481d0a7499ff42b75c3e7fc0`, and installs each upstream's locked npm tree.

`benchmarks/results/` holds five files: `environment.json`, `stress-results.json`, `concurrency-results.json`, `encode-stress-results.json`, `encode-concurrency-results.json`. The harness has no third-party dependencies, runs on JDK 17 and samples CPU/load/heap via JMX every 250 ms. `--mode encode` runs only encode suites; `--format-ms`/`--mixed-ms`/`--rounds`/`--target-ms` shorten runs. Vue components import synced JSON at build time, so published pages are a checked-in snapshot, not a live monitor.

```text
src/main/java/io/github/maxid/jaudio/        API: Jaudio, JaudioEngine, AudioData, EncodedAudio, EncodeOptions, exceptions
src/main/resources/io/github/maxid/jaudio/   jaudio-bundle.js + jaudio-encode-bundle.js (checked-in core bundles)
scripts/build-js.mjs                         reproducible dual-upstream builder (--full/--target/--out-dir)
scripts/js/                                  two bridge entries and bare-V8 host shims
scripts/check-version.mjs                    release + both upstream pin consistency check
scripts/release/                             read-only Central preflight and post-publish artifact verification
src/test/                                    42 tests and tiny fixtures with provenance
benchmarks/                                  harness source, five result JSON files, sync script
site/                                        VitePress bilingual site, Vue benchmark components and snapshots
examples/Smoke.java                          standalone universal-jar smoke example
licenses/                                    third-party license texts (decode/encode/Javet)
docs/ARCHITECTURE.md                         Chinese architecture and design record
docs/releasing.md                            Central release policy, human deployment handoff and rollback
```

### Version consistency

`node scripts/check-version.mjs` verifies:

1. `pom.xml` project `<version>` == `site/package.json` `version` (`4.5.0`);
2. `pom.xml` `<decode.version>4.4.0</decode.version>` == `DECODE.version` == `scripts/js/bridge-entry.js` `version`;
3. `<encode.version>1.13.0</encode.version>` == `ENCODE.version` == `scripts/js/encode-bridge-entry.js` `version`;
4. both pinned upstream commit SHAs in the builder.

### GitHub Pages and CI

- [`.github/workflows/pages.yml`](.github/workflows/pages.yml) runs on pushes to `main` or `workflow_dispatch`, uses Node.js 22 for `npm ci && npm run build`, uploads `site/.vitepress/dist` and deploys with `actions/deploy-pages`; the inherited custom domain serves it at `https://bit.uscan.cn/jaudio/`. Pages is enabled for this repository with Source: GitHub Actions; a recreated repository must enable it again under Settings → Pages.
- [`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs a Temurin 11 `mvn verify` and universal-jar smoke matrix on Linux x64/arm64, macOS arm64/x64 and Windows x64, plus Node 22 jobs for bundle reproducibility, version alignment and VitePress site build, and a JDK 17 Central release artifact preview that skips GPG and verifies POM/regular jar/sources/javadoc generation without an `-all.jar`.

## Verification

Executed and passing locally and in CI:

- `mvn clean verify`: **all 42 tests pass**. Thirty decode/API tests cover 20 real-fixture cases, exact WAV samples, bit-exact FLAC/AIFF/CAF, aliases, M4A rejection, malformed input, path/stream overloads, immutability, concurrency and close; twelve encode tests cover WAV/AIFF/CAF/FLAC/WavPack 16/24-bit round trips, WavPack hybrid, QOA, GSM, Ogg Vorbis, Opus, WebM/OpusHead, `AudioData`→FLAC, aliases, missing-encoder rejection, invalid PCM/options, tags/markers/regions, immutability, concurrent encode and closed-engine rejection.
- Encode round trips are checked through the independent decode bundle for sample rate, channels, frame count, PCM error and container magic/OpusHead. Tests also cover out-of-range builder arguments and upstream GSM/FLAC constraint errors.
- Full benchmark run: decode 16 formats × 2 s + 15 s mixed (11,570 calls, 0 errors) and decode concurrency at 1/2/4/8 engines × 3 rounds + shared engine; encode 10 formats × 2 s + 15 s mixed (3,396 calls, 0 errors) and encode concurrency across 3 rounds + shared engine; 250 ms host/JVM CPU, load and heap samples.
- The universal jar (`examples/Smoke.java`) decoded and completed a FLAC encode round trip on macOS arm64, macOS x86_64 (Rosetta), Linux arm64 and Linux x86_64 (Docker). JDK 11 (Corretto 11.0.28) and JDK 17 (Tencent Kona) both run it.
- A Maven consumer declaring only `io.github.maxid:jaudio:4.5.0` compiled and ran, resolving all five platform artifacts transitively.
- Optional full build verified locally: 12 extra/regression decode fixtures succeeded (M4A/AAC/ALAC/AC-3/DTS/APE/WMA/E-AC-3/MP4/WebM/AVI/WAV); encode additionally produced MP3, AAC/HE-AAC, M4A(AAC/ALAC/FLAC) and MP4(Opus). Default core bundles were restored and rebuilt afterwards.
- Maven Central release preview: `mvn -P nexus-central-release -Dgpg.skip=true clean verify` passed all 42 tests and produced `jaudio-4.5.0.jar`, `-sources.jar` and `-javadoc.jar`, with `maven-shade-plugin` skipped in the profile (no `-all.jar`). A broken Javadoc link was fixed. Real GPG signing (the passphrase is entered by the maintainer), `mvn deploy` and Central Portal Publish confirmation remain human actions; see [docs/releasing.md](docs/releasing.md).
- Site: `npm ci` (Node 22/npm 10) and `npm run build` (Node 22 and 24) succeed; Chromium desktop/mobile screenshots with Chinese/English homes, guides and performance pages show zero console errors or failed requests; production HTML internal references and document links validate.
- GitHub Actions: after pushing this release commit, the five-platform CI matrix (including Windows x64, macOS arm64/x64 and Linux arm64/x64), site, bundle and version jobs, the tag `v4.5.0` run and Pages build/deploy are verified against Actions and the live site.

## Current scope and limitations

- **Whole-buffer API**: `decode` is complete encoded buffer → `AudioData`; `encode` is complete PCM → `EncodedAudio`. Upstream chunked/streaming codecs, metadata reading, binary pictures and tag-only rewriting are not exposed yet.
- **Memory**: decode keeps input, V8 intermediates and Java PCM alive together; encode keeps PCM, Float32Array copies, WASM state and output bytes. Large assets need matching heap and application-level batching.
- **Sample rate**: no independent resampling or mixing API. Opus/WebM internal resampling follows upstream; other formats require processing PCM in Java and passing the resulting rate.
- **Constraints**: GSM accepts 8000 Hz mono only; Ogg Vorbis is the slowest core encoder; default core cannot decode WebM/MP4 or encode MP3/AAC.
- **Native loading and security**: Javet needs a writable `java.io.tmpdir`; a V8 isolate is not an OS process sandbox, so isolate high-risk untrusted media at a service boundary.

## License

jaudio's own Java and bridge code is [Apache License 2.0](LICENSE). Upstream decoders/encoders, `codec-parser`, Javet/V8 and fixtures use different terms; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Default core decode paths include upstream-bundled LGPL-3.0-or-later `codec-parser`; optional full encode builds additionally involve LAME LGPL-2.0-or-later, FFmpeg AAC LGPL-2.1-or-later and Fraunhofer FDK terms. Evaluate them for your distribution.
