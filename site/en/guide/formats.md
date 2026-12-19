---
title: Formats & Licenses
description: The 19 decode labels and 10 encoders in jaudio's default core build, upstream licenses, exclusions and the optional local full bundle.
---

# Formats & Licenses

jaudio 4.5.0 loads two upstream bundles by default: the decoder side registers **19 canonical format names** and the encoder side registers **10 canonical names**. `Jaudio.supportedFormats()` and `Jaudio.supportedEncodeFormats()` report the actual sets. Hints are case-insensitive; for decoding, `null` or blank means auto-detection.

## Decode formats

| Canonical name | Description | Aliases | Upstream package / engine | Upstream-declared license |
|---|---|---|---|---|
| `mp3` | MPEG Layer III | — | `@audio/decode-mp3` / mpg123 WASM | MIT |
| `flac` | FLAC | — | `@audio/decode-flac` / libFLAC WASM | MIT; bundles `codec-parser` under **LGPL-3.0-or-later** |
| `opus` | Ogg Opus, including multichannel | — | `@audio/decode-opus` / libopus WASM | MIT; bundles `codec-parser` under **LGPL-3.0-or-later** |
| `oga` | Ogg Vorbis | `ogg`, `vorbis` | `@audio/decode-vorbis` / libvorbis WASM | MIT; bundles `codec-parser` under **LGPL-3.0-or-later** |
| `wav` | PCM 8/16/24/32-bit, float32/64, A-law, µ-law, MS/IMA ADPCM | `wave` | `@audio/decode-wav` / pure JS | MIT |
| `qoa` | Quite OK Audio | — | `@audio/decode-qoa` | MIT |
| `aiff` | AIFF / AIFF-C | `aif` | `@audio/decode-aiff` / pure JS | MIT |
| `caf` | Apple Core Audio Format | — | `@audio/decode-caf` / pure JS | MIT |
| `amr` | AMR-NB / AMR-WB | — | `@audio/decode-amr` / opencore-amr WASM | Apache-2.0 |
| `gsm` | Raw GSM 06.10 frames; **requires** a hint | — | `@audio/decode-gsm` / libgsm WASM | MIT |
| `wv` | WavPack | `wavpack` | `@audio/decode-wavpack` / libwavpack WASM | BSD-3-Clause |
| `tta` | True Audio lossless | — | `@audio/decode-tta` / pure JS | MIT |
| `mpc` | Musepack SV7 / SV8 | — | `@audio/decode-mpc` / libmpcdec WASM | BSD-3-Clause |
| `dsf`, `dff` | DSD (DSF / DSDIFF) rendered to PCM | — | `@audio/decode-dsd` / pure JS | MIT |
| `mod`, `xm`, `s3m`, `it` | Tracker modules (MOD/XM/S3M/IT/MPTM and more) | — | `@audio/decode-mod` / libopenmpt WASM | BSD-3-Clause |

## Encode formats

The encoder side keeps upstream `@audio/encode` names. `ogg` (encode) and `oga` (decode label) both mean Ogg Vorbis; jaudio accepts `ogg` / `oga` / `vorbis` hints in either direction, while output objects retain the actual upstream canonical name.

| Canonical name | Upstream encoder / engine | Upstream-declared license | Defaults / capabilities |
|---|---|---|---|
| `wav` | `@audio/encode-wav` / pure JS | MIT | 16-bit default; 16/24/32, tags, markers/regions |
| `aiff` | `@audio/encode-aiff` / pure JS | MIT | 16/24-bit, tags |
| `caf` | `@audio/encode-caf` / pure JS | MIT | 16/32-bit |
| `qoa` | `@audio/encode-qoa` / pure JS | MIT | Lossy lightweight effects |
| `flac` | `@audio/encode-flac` / libFLAC WASM via libflac.js | MIT AND BSD-3-Clause | 16/24-bit, compression 0–8, tags |
| `ogg` | `@audio/encode-ogg` / libvorbis + libogg WASM | MIT AND BSD-3-Clause AND Apache-2.0 | quality 0–10, tags |
| `opus` | `@audio/encode-opus` / libopus WASM | MIT AND BSD-3-Clause | bitrate, application, complexity, OpusTags |
| `webm` | `@audio/encode-webm` / EBML-Matroska muxer + `encode-opus` | MIT (plus `encode-opus` MIT/BSD) | bitrate, application |
| `wv` | `@audio/encode-wavpack` / libwavpack WASM | BSD-3-Clause | 16/24/32-bit, hybrid, lossless/hybrid, APEv2 tags |
| `gsm` | `@audio/encode-gsm` / libgsm WASM | MIT AND TU-Berlin-2.0 | 8000 Hz mono raw frames only |

## What the default build excludes

To keep GPL / LGPL-2.1 / FDK components out of the default artifact, core omits:

- **Decode side**: AAC/ALAC (`@audio/decode-aac`, GPL-2.0), AC-3/DTS (GPL-2.0-or-later), APE/E-AC-3/WMA (LGPL-2.1-or-later), and their dependent MP4/MOV/MKV/WebM/AVI container demuxers.
- **Encode side**: `@audio/encode-mp3` (LAME, LGPL-2.0-or-later), `@audio/encode-aac` (FFmpeg AAC, LGPL-2.1-or-later), optional `@audio/encode-aac-fdk` (Fraunhofer FDK license, no patent grant), and `@audio/encode-mp4` plus ALAC routed through it because they depend on the AAC/MP3 encoders.

Calling `decode` / `encode` on these formats throws `UnsupportedFormatException`; nothing silently returns empty bytes.

## Important: not an all-permissive bundle

- **Decode core contains an LGPL component**: upstream prebuilt `@audio/decode-flac`, `@audio/decode-vorbis` and `@audio/decode-opus` bundle `codec-parser@2.5.0`, whose npm metadata explicitly declares **LGPL-3.0-or-later**. The default jar is therefore not a permissive-only combination, even though encode core itself carries no copyleft encoder.
- **Encode core** declares MIT, BSD-3-Clause, Apache-2.0 and libgsm's TU-Berlin-2.0 notice. `@audio/encode-ogg` bundles wasm-media-encoders, three `@swc/helpers` functions, libogg and libvorbis notices; `@audio/encode-flac` bundles the libflac.js declaration; `@audio/encode-gsm` bundles the libgsm notice.
- jaudio lists components and full texts in repository [THIRD_PARTY_NOTICES.md](https://github.com/maxid/jaudio/blob/main/THIRD_PARTY_NOTICES.md) and inside each jar at `META-INF/THIRD_PARTY_NOTICES.md` and `META-INF/licenses/`.
- Whether the LGPL-3.0-or-later component and other notices fit your distribution is your compliance decision. If not, edit the core allow-list in [scripts/build-js.mjs](https://github.com/maxid/jaudio/blob/main/scripts/build-js.mjs) and build privately. This page is not legal advice.

## Optional local full bundle

If your project accepts GPL/LGPL and FDK terms, regenerate the full decode and encode bundles:

```bash
node scripts/build-js.mjs --full
mvn -DskipTests package

# restore default core bundles and repackage
node scripts/build-js.mjs && mvn -DskipTests package
```

`--out-dir <dir>` writes elsewhere; `--target decode` or `--target encode` rebuilds one side. The full decode bundle is about 6.4 MB and encode about 3.2 MB (including optional FDK-AAC installed by npm):

- `Jaudio.supportedFormats()` reports **31** labels; verified with AAC/M4A, ALAC, AC-3, DTS, E-AC-3, APE, WMA, MP4/MOV audio tracks, WebM/MKV and AVI.
- `Jaudio.supportedEncodeFormats()` reports **14** names, adding `mp3`, `aac`, `m4a`, `mp4`; use `codec("alac")` with `m4a`/`mp4` for ALAC (ALAC is not a separate method name).
- The full build includes GPL-2.0-only, GPL-2.0-or-later, LGPL-2.1-or-later, LGPL-2.0-or-later (LAME), LGPL-2.1-or-later (FFmpeg AAC), Fraunhofer FDK, LGPL-3.0-or-later, BSD, Apache, MIT and TU-Berlin terms. It is **not the default artifact**, and FDK-AAC explicitly grants no patent license. Review and satisfy every upstream obligation before distributing it.
