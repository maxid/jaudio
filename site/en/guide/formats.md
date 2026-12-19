---
title: Formats & Licenses
description: The 19 canonical formats in jaudio's default core build, their decoder engines, upstream licenses and the optional full bundle.
---

# Formats & Licenses

The default core build registers **19 canonical format names**. `Jaudio.supportedFormats()` returns the actual set for a build. Format hints are case-insensitive; `null` or blank means auto-detection.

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
| `gsm` | Raw GSM 06.10 frames; **requires** a format hint | — | `@audio/decode-gsm` / libgsm WASM | MIT |
| `wv` | WavPack | `wavpack` | `@audio/decode-wavpack` / libwavpack WASM | BSD-3-Clause |
| `tta` | True Audio lossless | — | `@audio/decode-tta` / pure JS | MIT |
| `mpc` | Musepack SV7 / SV8 | — | `@audio/decode-mpc` / libmpcdec WASM | BSD-3-Clause |
| `dsf`, `dff` | DSD (DSF / DSDIFF) rendered to PCM | — | `@audio/decode-dsd` / pure JS | MIT |
| `mod`, `xm`, `s3m`, `it` | Tracker modules (MOD/XM/S3M/IT/MPTM and more) | — | `@audio/decode-mod` / libopenmpt WASM | BSD-3-Clause |

## What the default build excludes

The core bundle deliberately leaves these upstream decoders out:

- AAC / ALAC / M4A: `@audio/decode-aac` declares GPL-2.0.
- AC-3 and DTS: declared GPL-2.0-or-later.
- APE, E-AC-3 and WMA: declared LGPL-2.1-or-later.
- MP4/MOV/MKV/WebM/AVI demuxers: the packages declare MIT but depend on AAC, AC-3, DTS or E-AC-3 decoders, so they are excluded from the default artifact.

Calling `decode` on those formats throws `UnsupportedFormatException`; it never silently returns empty audio.

## Important: core still includes an LGPL component

The prebuilt upstream packages `@audio/decode-flac`, `@audio/decode-vorbis` and `@audio/decode-opus` contain
`codec-parser@2.5.0`, whose npm metadata explicitly declares **LGPL-3.0-or-later**. The default core artifact is therefore **not a permissive-only combination**.

jaudio handles this by:

- listing declared component licenses with full texts in [THIRD_PARTY_NOTICES.md](https://github.com/maxid/jaudio/blob/main/THIRD_PARTY_NOTICES.md) and inside every jar at `META-INF/THIRD_PARTY_NOTICES.md` and `META-INF/licenses/`;
- keeping GPL and LGPL-2.1 codec packages out of the default artifact;
- recommending that your own compliance review confirms whether LGPL-3.0-or-later obligations fit your distribution. If not, remove those formats from the core allow-list in [scripts/build-js.mjs](https://github.com/maxid/jaudio/blob/main/scripts/build-js.mjs) and build privately.

This page is engineering documentation, not legal advice.

## Optional local full bundle

If your project accepts GPL/LGPL, generate a full bundle with every upstream codec:

```bash
node scripts/build-js.mjs --full --out src/main/resources/io/github/maxid/jaudio/jaudio-bundle.js
mvn -DskipTests package

# restore the repository's default core bundle
node scripts/build-js.mjs && mvn -DskipTests package
```

The full bundle is about 6.4 MB, reports 31 labels from `Jaudio.supportedFormats()`, and was verified with AAC/M4A, ALAC, AC-3, DTS, E-AC-3, APE, WMA, audio tracks from MP4/MOV, WebM/MKV and AVI. It includes GPL-2.0-only, GPL-2.0-or-later, LGPL-2.1-or-later and other terms. It is **not part of the default artifact**; review and satisfy all upstream obligations before distributing it.
