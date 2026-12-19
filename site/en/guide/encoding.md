---
title: Encoding Guide
description: Use the embedded @audio/encode 1.13.0 in jaudio 4.5.0 to encode float[] PCM or AudioData to WAV, FLAC, Opus, WebM and more.
---

# Encoding Guide

Starting with jaudio 4.5.0, one engine provides both decoding and encoding. The encoder side embeds [`@audio/encode`](https://github.com/audiojs/encode) 1.13.0 inside the JVM and shares the Javet V8 isolate with `@audio/decode`. It needs no Node.js installation or external encoder.

## Requirements and dependency

Requirements match [Getting Started](/en/guide/getting-started): JDK 11+, a writable `java.io.tmpdir`, and macOS arm64/x64, Linux arm64/x64 or Windows x64. Version `4.5.0` bundles `@audio/decode 4.4.0` and `@audio/encode 1.13.0`.

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.5.0</version>
</dependency>
```

Artifacts are `jaudio-4.5.0-all.jar` (about 80 MB universal) and `jaudio-4.5.0.jar` (regular Maven jar).

## First encode

Input is **planar float PCM**: one `float[]` per channel, all non-empty and equal length. `sampleRate` comes from the method argument or from `AudioData`. Output is an immutable `EncodedAudio` value object.

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.EncodeOptions;
import io.github.maxid.jaudio.EncodedAudio;
import io.github.maxid.jaudio.Jaudio;

import java.nio.file.Files;
import java.nio.file.Path;

// Decoded AudioData goes straight into an encoder; rate and channel count are inherited
AudioData pcm = Jaudio.decode(Files.readAllBytes(Path.of("master.wav")));

EncodedAudio flac = Jaudio.encode(pcm, "flac", EncodeOptions.builder()
        .compression(5)
        .tag("title", "My master")
        .tag("artist", "maxid")
        .build());

Files.write(Path.of("master.flac"), flac.bytes());
System.out.println(flac.format() + " / " + flac.mimeType() + " / " + flac.size() + " bytes");
```

You can also encode PCM you produced yourself:

```java
int sampleRate = 48000;
float[] left = new float[sampleRate];   // mono PCM from a synth, capture or business logic
float[] right = new float[sampleRate];
// ... fill with samples in [-1.0, 1.0]

EncodedAudio opus = Jaudio.encode(
        new float[][]{left, right},
        sampleRate,
        "opus",
        EncodeOptions.builder().bitrate(96).application("audio").build());
```

`EncodedAudio` is immutable: `format()` is the canonical upstream encoder name, `mimeType()` the MIME type, `size()` the byte count and `bytes()` returns a defensive copy.

## Encoders in the default build

The default core encode bundle registers **10 canonical names**: `wav`, `aiff`, `caf`, `qoa`, `flac`, `ogg`, `opus`, `webm`, `wv`, `gsm`. Names are case-insensitive and trimmed. Aliases `wave → wav`, `aif → aiff`, `oga`/`vorbis → ogg` and `wavpack → wv` are normalized.

> Naming difference: upstream encoding calls Ogg Vorbis `ogg`, while upstream decoding detects the same file as `oga`. jaudio keeps each upstream's canonical name and accepts `oga`/`ogg`/`vorbis` as hint aliases in both directions.

| Encoder | Typical use | Key options | Notes |
|---|---|---|---|
| `wav` | Lossless master, interchange | `bitDepth` 16/24/32, tags, markers/regions | PCM, pure JS, fastest |
| `aiff` | Apple lossless interchange | `bitDepth` 16/24, tags | Pure JS |
| `caf` | Core Audio lossless | `bitDepth` 16/32 | Pure JS |
| `qoa` | Game SFX, fast lossy | defaults | Pure JS, fast with high compression |
| `flac` | Lossless archive, streaming | `bitDepth` 16/24, `compression` 0–8, tags | libFLAC WASM |
| `ogg` | General lossy music | `quality` 0–10, tags | libvorbis WASM |
| `opus` | Speech, podcast, real-time | `bitrate`, `application` audio/voip/lowdelay, `complexity`, tags | libopus WASM |
| `webm` | Opus in a web container | `bitrate`, `application` | EBML/Matroska muxer + libopus |
| `wv` | Lossless/hybrid archive | `bitDepth` 16/24/32, `hybrid`, tags | libwavpack WASM |
| `gsm` | Legacy raw speech frames | 8 kHz mono only | libgsm WASM, raw 33-byte frames without a header |

`Jaudio.supportedEncodeFormats()` returns the set actually registered in a build. MP3 (LAME, LGPL-2.0-or-later), AAC (FFmpeg AAC, LGPL-2.1-or-later, optional FDK-AAC), M4A/MP4 and ALAC are excluded by default. A local full encode bundle adds `mp3`, `aac`, `m4a`, `mp4`, where `m4a`/`mp4` accept `codec("alac")`. See [Formats & Licenses](/en/guide/formats).

## EncodeOptions

`EncodeOptions` is immutable and built with `EncodeOptions.builder()`. An empty builder leaves upstream defaults in place. Sample rate comes from the PCM input, not from options.

| Method | Encoders | Meaning |
|---|---|---|
| `bitrate(int kbps)` | opus, webm (plus mp3/aac/mp4 in the full bundle) | Target bitrate in kbps |
| `quality(double 0–10)` | ogg (plus mp3 in the full bundle) | VBR quality |
| `bitDepth(16/24/32)` | wav, aiff, caf, flac, wv | Bit depth; each encoder validates its supported values |
| `compression(0–8)` | flac | Compression level: higher is smaller and slower |
| `application("audio" / "voip" / "lowdelay")` | opus, webm | Encoding tuning target |
| `complexity(0–10)` | opus | libopus encoder effort |
| `hybrid(Double)` | wv | WavPack hybrid mode (<24 = bits/sample, ≥24 = kbps) |
| `highQuality` / `veryHigh` / `fast` / `extraProcessing` / `blockSamples` | wv | Fine WavPack tuning |
| `tag(key, value)` / `meta(Map)` | wav, flac, ogg, opus, wv, aiff (and m4a in full) | Text/numeric/boolean tags; binary pictures are not exposed |
| `addMarker` / `addRegion` | wav | Cue markers and labeled regions |
| `profile("lc" / "he" / "hev2")`, `codec(...)`, `addChapter(...)` | aac/m4a/mp4 in the full bundle | Options can be built in core but need matching encoders |

The builder rejects obviously invalid values immediately with `IllegalArgumentException` (`quality(11)`, `bitDepth(8)`, `compression(9)`, blank tag keys, negative markers). Encoder-specific constraints (GSM is 8000 Hz mono only, FLAC rejects 32-bit) are validated upstream and surface as `JaudioException`.

## Metadata and cue points

```java
EncodedAudio wav = Jaudio.encode(pcm, "wav", EncodeOptions.builder()
        .tag("title", "jáudio")
        .tag("artist", "maxid")
        .tag("year", 2026)
        .addMarker(44100, "verse")
        .addRegion(88200, 88200, "chorus")
        .build());
```

Tags cross into V8 through safely escaped JSON, including Unicode and quotes. WAV markers/regions use its cue/list structures; FLAC writes Vorbis Comments, Opus writes OpusTags, WavPack writes APEv2 and Ogg Vorbis writes its comment header. Tag support follows upstream: QOA and GSM carry no tags.

## API at a glance

Static `Jaudio` and instance `JaudioEngine` expose the same overloads:

| API | Purpose |
|---|---|
| `encode(AudioData audio, String format [, EncodeOptions options])` | Encode using `audio.sampleRate()` and every channel |
| `encode(float[][] channels, int sampleRate, String format [, EncodeOptions options])` | Encode planar PCM; returns `EncodedAudio` |
| `supportedEncodeFormats()` | Immutable, sorted canonical encoder names in this build |
| `EncodedAudio.format()` / `mimeType()` / `size()` / `bytes()` | Output format, MIME, byte count and defensive copy |
| `EncodeOptions.builder()` / `defaults()` | Build options |

Errors and lifecycle:

- A missing encoder (for example `mp3` in the default bundle) throws `UnsupportedFormatException`, listing available encoders in the message.
- Upstream encoding failures (parameters outside a format's capability, unsupported bit depth) throw `JaudioException`.
- Null PCM/format arguments throw `NullPointerException`; empty channels, mismatched lengths, empty frames, non-positive `sampleRate` or invalid builder values throw `IllegalArgumentException`.
- Decode and encode share one `JaudioEngine`: one engine is thread-safe and serializes calls; after `close()` both APIs throw `IllegalStateException`. Use multiple engines for parallel throughput.

## Next steps

- [Encode/Decode Workflows](/en/guide/workflows): transcoding, speech archiving, asset generation and parallel pipelines.
- [Measured Performance](/en/performance/): encode stress results and 1/2/4/8-engine concurrent FLAC encoding.
- [Formats & Licenses](/en/guide/formats): default/full encoders, licenses and local full-build command.
