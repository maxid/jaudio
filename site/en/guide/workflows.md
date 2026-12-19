---
title: Encode/Decode Workflows
description: Practical encode/decode scenarios with jaudio — transcoding, lossless archiving, speech, web/game assets, PCM analysis and concurrent services.
---

# Encode/Decode Workflows

jaudio 4.5.0 puts decoding and encoding in the same Java API and the same `JaudioEngine`: one side turns compressed audio into editable `AudioData` (one `float[]` PCM channel per channel), the other encodes `AudioData` or your own PCM into `EncodedAudio` (complete bytes). Both share the V8 isolate and engine lifecycle, so most workflows do not need a second media framework.

## Scenario quick reference

| Goal | Step 1 (decode) | Step 2 (encode) | Suggested format |
|---|---|---|---|
| Transcode or standardize archives | Any core input | `encode(audio, "flac", ...)` | FLAC for lossless; Opus for lossy |
| Browser-playable audio | Read source bytes | `encode(audio, "opus" / "webm", ...)` | Ogg Opus or WebM/Opus |
| Voice notes / call recording | Capture float PCM, or decode legacy speech | `encode(pcm, 8000/48000, "opus" / "gsm", ...)` | Prefer Opus with `voip`; GSM for legacy interop only |
| Game / front-end sound effects | Source file or synthesized PCM | `encode(pcm, rate, "qoa" / "wav", ...)` | QOA saves bytes; WAV has negligible decode cost |
| Lossless masters and distribution | WAV/AIFF/FLAC input | `encode(audio, "flac" / "wv", bitDepth(24))` | FLAC 24-bit; WavPack can go hybrid lossy |
| Feature analysis or PCM editing | `decode` into `float[][]` | Edit PCM in Java, then encode if needed | WAV/FLAC as intermediate |
| High-concurrency media service | One engine per worker | Use bounded queues; keep slow Ogg calls off shared paths | Warm hot formats; opt into full build only where needed |

## 1. Transcoding: decode to PCM, encode to the delivery format

`encode(AudioData, ...)` inherits the decoded sample rate and channel count and never mutates the source PCM:

```java
AudioData pcm = Jaudio.decode(Files.readAllBytes(Path.of("source.mp3")));

EncodedAudio flac = Jaudio.encode(pcm, "flac", EncodeOptions.builder()
        .compression(5)
        .tag("title", "Archive copy")
        .tag("artist", "maxid")
        .build());

Files.write(Path.of("archive.flac"), flac.bytes());
```

The default build can encode decoded MP3, FLAC, Ogg Vorbis, Opus, WAV, AIFF, CAF, QOA, AMR, GSM, WavPack, TTA, MPC, DSD and tracker audio into `wav/aiff/caf/qoa/flac/ogg/opus/webm/wv/gsm`, provided the sample rate and channels fit the target (GSM accepts only 8 kHz mono). MP3, AAC and M4A/ALAC encoding are optional capabilities that need a local full build.

> jaudio does not expose separate resampling or mixing APIs. `AudioData` enters the encoder at its original rate; Opus/WebM handle supported input rates internally as upstream implements it. To change rate or channel layout, process `float[][]` PCM in Java and call `encode(float[][], sampleRate, ...)` with the resulting rate.

## 2. Lossless archiving and masters: bit depth, tags and cue points

Decoders return normalized float PCM; `bitDepth(24)` preserves finer amplitude during encoding:

```java
AudioData master = Jaudio.decode(Files.readAllBytes(Path.of("recording.wav")));

EncodedAudio wav = Jaudio.encode(master, "wav", EncodeOptions.builder()
        .bitDepth(24)
        .tag("title", "Session master")
        .tag("year", 2026)
        .addMarker(48_000, "take 2")
        .addRegion(96_000, 192_000, "chorus")
        .build());
Files.write(Path.of("master.wav"), wav.bytes());

EncodedAudio flac = Jaudio.encode(master, "flac", EncodeOptions.builder()
        .bitDepth(24)
        .compression(8)
        .tag("title", "Session master")
        .build());
```

- WAV/AIFF/CAF/FLAC/WavPack are lossless paths. FLAC supports 16/24-bit and WavPack 16/24/32-bit, with configurable compression.
- WavPack's `hybrid(4)` and related options produce smaller hybrid/lossy files; `highQuality`, `veryHigh`, `fast`, `extraProcessing` and `blockSamples` tune it.
- WAV markers/regions, FLAC comments, OpusTags, APEv2, Ogg comments and AIFF metadata are written through `tag`/`addMarker`/`addRegion`. Exact tag content and character-set handling follow each upstream encoder.

## 3. Speech and real-time communication: prefer Opus, use GSM for legacy interop

```java
// 48 kHz mono float PCM from capture; Opus handles bitrate/application tuning
float[] micPcm = captureMono48k();
EncodedAudio voice = Jaudio.encode(
        new float[][]{micPcm},
        48_000,
        "opus",
        EncodeOptions.builder()
                .bitrate(32)
                .application("voip")
                .complexity(5)
                .tag("title", "voice note")
                .build());
Files.write(Path.of("voice.opus"), voice.bytes());
```

- `application("voip")` tunes for speech; `bitrate(24..64)` covers common voice tiers, while music can use higher bitrates and `audio`.
- Ogg Opus output decodes directly back through the default decoder as `opus`. `webm` encodes a WebM/Opus container, but default core does **not** include the WebM demuxer; use a full build to decode WebM/MKV/MP4 back in Java.
- GSM 06.10 is 8 kHz mono only, 13 kbit/s raw 33-byte frames. Encoding `gsm` produces no RIFF/Ogg header, so decode must pass a hint: `Jaudio.decode(bytes, "gsm")`.

## 4. Web and game assets: choose the container for the player

```java
int rate = 44_100;
float[][] sfx = { synthEffect(rate) };       // planar mono PCM

EncodedAudio qoa = Jaudio.encode(sfx, rate, "qoa");                   // small, ultra-fast to decode
EncodedAudio flac = Jaudio.encode(sfx, rate, "flac");                 // lossless asset
EncodedAudio wav = Jaudio.encode(sfx, rate, "wav",
        EncodeOptions.builder().bitDepth(16).build());                // zero decode cost
```

- **QOA** is a fast pure-JS lossy format: in the measured mixed workload its median encode latency was about 2.1 ms and decode about 0.43 ms, a good fit for short effects.
- **Ogg Opus** encoded 0.30 s of stereo PCM in roughly 3.9 ms on this host; good when bytes matter for web audio.
- **Ogg Vorbis** offers rich quality/bitrate tuning but took about 27 ms median to encode here, the heaviest core encoder. Give offline batches their own engines.
- **WebM** encoding includes EBML/Matroska muxing. If a browser requires WebM but you also want to read the result back with jaudio core, encode `opus` (Ogg container) instead or enable the full build.

## 5. Analysis, editing and re-encoding

Decoded output is plain Java arrays, so you can apply gain, trim, concatenate or extract features before optionally encoding:

```java
AudioData source = Jaudio.decode(Files.readAllBytes(Path.of("input.flac")));
float[][] channels = source.channels();          // deep copy, safe to modify

// Example: apply gain and trim to the first second
int frames = Math.min(source.frameCount(), source.sampleRate());
float[][] edited = new float[channels.length][frames];
for (int c = 0; c < channels.length; c++) {
    for (int i = 0; i < frames; i++) {
        edited[c][i] = channels[c][i] * 0.8f;
    }
}

EncodedAudio out = Jaudio.encode(edited, source.sampleRate(), "flac",
        EncodeOptions.builder().bitDepth(24).build());
Jaudio.encode(edited, source.sampleRate(), "wav",
        EncodeOptions.builder().tag("comment", "edited in Java").build());
```

For detection, visualization or statistics alone, call `decode` or `detect` without encoding. Encode only when handing results to another system.

## 6. Server concurrency and capacity planning

Encoding shares the same concurrency model as decoding:

- **One engine suits mixed traffic**: calls are serialized safely. A single engine completed 3,396 encodes with zero errors in a 15-second mixed stress run; however, one 27 ms Ogg encode occupies that engine and queues other requests behind it.
- **Use an engine pool for CPU-bound batch transcoding**: each worker owns an independent `JaudioEngine`. Eight engines encoded FLAC at 4,343 encodes/s, 5.85× the single-engine baseline (73.1% efficiency on a shared 10-logical-CPU host); eight decode engines reached 5.19×. Do not create engines without bound; size the pool from measured cores and memory.
- **Fastest formats differ by direction**: decode WAV/AIFF/CAF fastest; encode WAV fastest, GSM/FLAC/WavPack in the middle and Ogg Vorbis slowest. For mixed traffic watch p95/p99, not only average throughput.
- **Lifecycle**: engines retain native V8 resources and WASM caches. Build a pool at application start and close each engine on shutdown. Static `Jaudio` suits simple tools or one-shot tasks.

Methodology, per-format data and host load are on the [Measured Performance](/en/performance/) pages.

## Common limits and troubleshooting

| Symptom / limit | Explanation |
|---|---|
| `UnsupportedFormatException` mentions `mp3` / `m4a` | This is the default core build; create a full build as described in [Formats & Licenses](/en/guide/formats), or choose an available encoder |
| Decode returns `oga`, encode returns `ogg` | Canonical names differ between upstream projects; both directions accept `ogg`/`oga`/`vorbis` aliases |
| GSM encode/decode fails | Encoding accepts 8000 Hz mono only; decoding raw frames requires the `"gsm"` hint |
| `JaudioException` mentions bit depth or sample rate | That encoder does not support the requested value; adjust `EncodeOptions` or process PCM first |
| Want album-art pictures | `EncodeOptions.meta` currently accepts text, finite numbers and booleans, not binary picture fields |
| Want streaming capture and send | The current API maps a complete PCM buffer to complete `EncodedAudio`; upstream chunk/stream modes are not exposed yet. Batch large media and bound memory in your application |
