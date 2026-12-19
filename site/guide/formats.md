---
title: 格式与许可证
description: jaudio 默认 core 构建支持的 19 种规范格式、解码引擎、上游许可证与可选 full 构建说明。
---

# 格式与许可证

默认 core 构建注册 **19 个规范格式名**。`Jaudio.supportedFormats()` 返回当前构建的真实集合；格式提示不区分大小写，`null` 或空白表示自动探测。

| 规范格式名 | 说明 | 可用别名 | 上游解码包 / 引擎 | 上游声明的许可证 |
|---|---|---|---|---|
| `mp3` | MPEG Layer III | — | `@audio/decode-mp3` / mpg123 WASM | MIT |
| `flac` | FLAC | — | `@audio/decode-flac` / libFLAC WASM | MIT；内嵌 `codec-parser` 为 **LGPL-3.0-or-later** |
| `opus` | Ogg Opus（含多声道） | — | `@audio/decode-opus` / libopus WASM | MIT；内嵌 `codec-parser` 为 **LGPL-3.0-or-later** |
| `oga` | Ogg Vorbis | `ogg`, `vorbis` | `@audio/decode-vorbis` / libvorbis WASM | MIT；内嵌 `codec-parser` 为 **LGPL-3.0-or-later** |
| `wav` | PCM 8/16/24/32-bit、float32/64、A-law、µ-law、MS/IMA ADPCM | `wave` | `@audio/decode-wav` / 纯 JS | MIT |
| `qoa` | Quite OK Audio | — | `@audio/decode-qoa` | MIT |
| `aiff` | AIFF / AIFF-C | `aif` | `@audio/decode-aiff` / 纯 JS | MIT |
| `caf` | Apple Core Audio Format | — | `@audio/decode-caf` / 纯 JS | MIT |
| `amr` | AMR-NB / AMR-WB | — | `@audio/decode-amr` / opencore-amr WASM | Apache-2.0 |
| `gsm` | GSM 06.10 原始帧，**必须**传格式提示 | — | `@audio/decode-gsm` / libgsm WASM | MIT |
| `wv` | WavPack | `wavpack` | `@audio/decode-wavpack` / libwavpack WASM | BSD-3-Clause |
| `tta` | True Audio 无损 | — | `@audio/decode-tta` / 纯 JS | MIT |
| `mpc` | Musepack SV7 / SV8 | — | `@audio/decode-mpc` / libmpcdec WASM | BSD-3-Clause |
| `dsf`, `dff` | DSD（DSF / DSDIFF）转 PCM | — | `@audio/decode-dsd` / 纯 JS | MIT |
| `mod`, `xm`, `s3m`, `it` | tracker 模块（MOD/XM/S3M/IT/MPTM 等） | — | `@audio/decode-mod` / libopenmpt WASM | BSD-3-Clause |

## 默认包不包含什么

默认构建刻意不打包以下上游解码器：

- AAC / ALAC / M4A：`@audio/decode-aac` 声明 GPL-2.0。
- AC-3、DTS：上游声明 GPL-2.0-or-later。
- APE、E-AC-3、WMA：上游声明 LGPL-2.1-or-later。
- MP4/MOV/MKV/WebM/AVI 容器解复用：包本身声明 MIT，但依赖 AAC、AC-3、DTS、E-AC-3 等解码器，因此也不在默认包中。

对这些格式调用 `decode` 会得到 `UnsupportedFormatException`，不会静默返回空音频。

## 重要：默认 core 也包含 LGPL 组件

上游 `@audio/decode-flac`、`@audio/decode-vorbis` 和 `@audio/decode-opus` 的预打包代码内嵌了
`codec-parser@2.5.0`，其 npm 元数据明确声明为 **LGPL-3.0-or-later**。因此 jaudio 的默认 core 包**不是纯宽松许可证组合**。

jaudio 的做法是：

- 在仓库 [THIRD_PARTY_NOTICES.md](https://github.com/maxid/jaudio/blob/main/THIRD_PARTY_NOTICES.md) 和每个 jar 的 `META-INF/THIRD_PARTY_NOTICES.md`、`META-INF/licenses/` 中列出各组件声明许可证并提供正文；
- 不把 GPL 系列或 LGPL-2.1 系列解码器放进默认产物；
- 建议在生产分发前由你方合规流程确认 LGPL-3.0-or-later 义务是否可接受。若不能接受，可从 [scripts/build-js.mjs](https://github.com/maxid/jaudio/blob/main/scripts/build-js.mjs) 的 core 白名单移除相应格式后自行构建。

本页是工程说明，不构成法律意见。

## 可选：本地构建完整 bundle

如果项目可以接受 GPL/LGPL，可生成包含上游全部编解码器的 full bundle：

```bash
node scripts/build-js.mjs --full --out src/main/resources/io/github/maxid/jaudio/jaudio-bundle.js
mvn -DskipTests package

# 恢复仓库默认 core bundle
node scripts/build-js.mjs && mvn -DskipTests package
```

完整 bundle 约 6.4 MB，`Jaudio.supportedFormats()` 返回 31 个标签，已实测可解码 AAC/M4A、ALAC、AC-3、DTS、E-AC-3、APE、WMA、MP4/MOV 视频的音频轨、WebM/MKV 与 AVI。它包含 GPL-2.0-only、GPL-2.0-or-later、LGPL-2.1-or-later 等多种条款，**不是默认交付物**，分发前需自行履行上游许可证义务。
