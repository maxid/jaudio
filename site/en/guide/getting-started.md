---
title: Getting Started
description: Install jaudio 4.5.0 and decode WAV, MP3, FLAC, Opus and other formats to float[] PCM in Java.
---

# Getting Started

jaudio lets Java programs use [`@audio/decode`](https://github.com/audiojs/decode) 4.4.0 and [`@audio/encode`](https://github.com/audiojs/encode) 1.13.0 directly inside the JVM process: decode compressed audio to PCM, and encode PCM back to audio files. No Node.js installation, no child process and no manual WASM loading is required.

> **Version policy:** jaudio uses its own semantic version; `jaudio 4.5.0` bundles `@audio/decode 4.4.0` and `@audio/encode 1.13.0`. Both upstream pins are recorded in `pom.xml` properties `decode.version` / `encode.version` and checked in CI.

## Requirements

- **Java**: JDK 11 or newer. The library is compiled with `--release 11` and was verified on JDK 11 and JDK 17.
- **Platforms**: macOS arm64/x64, Linux arm64/x64 and Windows x64.
- **Temporary directory**: `java.io.tmpdir` must be writable because Javet extracts the platform V8 native library there.

## Add the dependency

### Maven

Before the first Maven Central release, run `mvn install` at the repository root, then declare:

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.5.0</version>
</dependency>
```

### One universal jar

[GitHub Releases](https://github.com/maxid/jaudio/releases) or a local `mvn package` provides `jaudio-4.5.0-all.jar` (about 79 MB). It bundles the five-platform V8 native libraries, the upstream JS/WASM codecs and license texts, so it can be put straight on the classpath:

```bash
javac -cp jaudio-4.5.0-all.jar App.java
java  -cp jaudio-4.5.0-all.jar:. App
```

Use `;` as the classpath separator on Windows.

## First decode

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.Jaudio;

import java.nio.file.Files;
import java.nio.file.Path;

public class App {
    public static void main(String[] args) throws Exception {
        AudioData audio = Jaudio.decode(Files.readAllBytes(Path.of("song.ogg")));

        System.out.printf("%s, %d Hz, %d channels, %d frames (%.2f s)%n",
                audio.format(), audio.sampleRate(), audio.channelCount(),
                audio.frameCount(), audio.durationSeconds());

        float[] left = audio.channel(0);              // one-channel copy
        float[][] channels = audio.channels();        // deep copy of every channel
        float[] interleaved = audio.interleaved();    // frame-interleaved copy
    }
}
```

`decode()` detects the format and decodes the whole file. The returned `AudioData` is immutable: every accessor returns a defensive copy, so mutating a copy cannot change the result.

## Encode to another format

The same `Jaudio` / `JaudioEngine` also encodes `AudioData` or your own planar PCM into `EncodedAudio`:

```java
import io.github.maxid.jaudio.EncodeOptions;
import io.github.maxid.jaudio.EncodedAudio;

// Reuse the AudioData from above, including its sample rate, channels and PCM
EncodedAudio flac = Jaudio.encode(audio, "flac", EncodeOptions.builder()
        .compression(5)
        .tag("title", "converted in Java")
        .build());
Files.write(Path.of("song.flac"), flac.bytes());

// Or encode PCM you generated yourself: float[channel][frame]
EncodedAudio opus = Jaudio.encode(new float[][]{left}, audio.sampleRate(), "opus",
        EncodeOptions.builder().bitrate(96).application("audio").build());
```

Core encodes `wav/aiff/caf/qoa/flac/ogg/opus/webm/wv/gsm`. See the [Encoding Guide](/en/guide/encoding) for the full API, options and constraints, and [Workflows](/en/guide/workflows) for typical pipelines.

## Explicit formats and input sources

Raw GSM frames have no file signature and require an explicit hint. Other payloads without a reliable signature can also be forced:

```java
byte[] rawGsm = Files.readAllBytes(Path.of("voice.gsm"));
AudioData speech = Jaudio.decode(rawGsm, "gsm");
```

Format names are case-insensitive and trimmed; common aliases are normalized:

| Input | Canonical name |
|---|---|
| `ogg`, `vorbis` | `oga` |
| `wavpack` | `wv` |
| `wave` | `wav` |
| `aif` | `aiff` |

`Path` and `InputStream` overloads read the complete input. An `InputStream` is consumed to EOF but never closed. `detect(byte[])` returns only the upstream `audio-type` label without decoding PCM.

## Engines and lifecycle

The static `Jaudio` facade owns a process-wide default engine. Its first call initializes V8 in roughly 0.4–0.5 seconds and then reuses the isolate and compiled WASM cache. Use `JaudioEngine` for deterministic resource release, isolation or parallel throughput:

```java
import io.github.maxid.jaudio.JaudioEngine;

try (JaudioEngine engine = new JaudioEngine()) {
    AudioData first = engine.decode(Files.readAllBytes(Path.of("first.flac")));
    EncodedAudio compressed = engine.encode(first, "opus",
            EncodeOptions.builder().bitrate(64).application("voip").build());
    Files.write(Path.of("first.opus"), compressed.bytes());
}
```

- **One engine is thread-safe**: calls are serialized by the instance monitor. Any number of threads may share a `JaudioEngine`; measurements are on the [concurrency page](/en/performance/concurrency).
- **Add engines for parallelism**: every `JaudioEngine` owns an independent V8 isolate and WASM cache. Give each worker its own engine to scale across cores.
- **Closing**: `close()` is idempotent and later calls throw `IllegalStateException`. Closing one engine does not affect other engines or the static facade.

## API at a glance

Every public type lives in `io.github.maxid.jaudio`:

| API | Purpose |
|---|---|
| `Jaudio.decode(byte[] / Path / InputStream [, String format])` | Detect or force a format and decode a complete input to `AudioData` |
| `Jaudio.encode(AudioData / float[][], [int sampleRate,] String format [, EncodeOptions])` | Encode planar PCM to `EncodedAudio` |
| `Jaudio.detect(byte[])` | Return an `Optional<String>` format label |
| `Jaudio.supportedFormats()` | Immutable, alphabetically sorted canonical names registered in this build |
| `Jaudio.supportedEncodeFormats()` | Encoder names registered in this build (10 in core) |
| `Jaudio.newEngine()` | Create an independent `JaudioEngine` owned by the caller |
| `AudioData.sampleRate()` / `channelCount()` / `frameCount()` / `durationSeconds()` | Basic audio properties |
| `AudioData.format()` | Detected label or requested canonical format |
| `AudioData.channel(int)` / `channels()` / `interleaved()` | Copied PCM for one channel, all channels or interleaved frames |
| `EncodedAudio.format()` / `mimeType()` / `size()` / `bytes()` | Output format, MIME type, byte count and defensive copy |
| `EncodeOptions.builder()` | Bit depth, compression, bitrate, quality, tags, markers/regions and more |

Error contract:

- A format missing from this build throws `UnsupportedFormatException` (a subclass of `JaudioException`). Auto-detecting an excluded container such as M4A or requesting a missing encoder such as `mp3` maps to the same exception.
- Empty input, unknown signatures, malformed data, a forced wrong decoder or an encoder-specific constraint rejected upstream throw `JaudioException`.
- A `null` input throws `NullPointerException`; invalid PCM shape/sampleRate or invalid builder options throw `IllegalArgumentException`; failing `Path`/`InputStream` reads throw `IOException`.

## Next steps

- [Formats and licenses](/en/guide/formats): what the default core bundle contains, why AAC/M4A is opt-in, and the LGPL component notice.
- [Encoding Guide](/en/guide/encoding): encoder API, options, tags and error contract.
- [Encode/Decode Workflows](/en/guide/workflows): transcoding, speech, assets, analysis and concurrent services.
- [Measured performance](/en/performance/): decode and encode stress, concurrency and host-load results.
- [Architecture](/en/architecture): why JNI plus embedded V8, the TypedArray channel and host shims.
