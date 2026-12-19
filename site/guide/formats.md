---
title: 格式与许可证
description: jaudio 默认 core 构建支持的 19 个解码标签与 10 个编码器、上游许可证、排他范围与本地 full 构建说明。
---

# 格式与许可证

jaudio 4.5.0 默认 core 构建同时加载两个上游 bundle：解码侧注册 **19 个规范格式名**，编码侧注册 **10 个规范名称**。`Jaudio.supportedFormats()` 与 `Jaudio.supportedEncodeFormats()` 分别返回实际集合；格式提示不区分大小写，解码的 `null`/空白表示自动探测。

## 解码格式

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

## 编码格式

编码侧采用上游 `@audio/encode` 的规范名。`ogg`（编码）与 `oga`（解码标签）指向 Ogg Vorbis；jaudio 两个方向都接受 `ogg` / `oga` / `vorbis` 作为提示别名，输出对象保留实际上游规范名。

| 规范格式名 | 上游编码包 / 引擎 | 上游声明许可证 | 默认选项 / 能力 |
|---|---|---|---|
| `wav` | `@audio/encode-wav` / 纯 JS | MIT | 16-bit 默认；可设 16/24/32、标签、markers/regions |
| `aiff` | `@audio/encode-aiff` / 纯 JS | MIT | 16/24-bit、标签 |
| `caf` | `@audio/encode-caf` / 纯 JS | MIT | 16/32-bit |
| `qoa` | `@audio/encode-qoa` / 纯 JS | MIT | 有损轻量音效 |
| `flac` | `@audio/encode-flac` / libFLAC WASM via libflac.js | MIT AND BSD-3-Clause | 16/24-bit、compression 0–8、标签 |
| `ogg` | `@audio/encode-ogg` / libvorbis + libogg WASM | MIT AND BSD-3-Clause AND Apache-2.0 | quality 0–10、标签 |
| `opus` | `@audio/encode-opus` / libopus WASM | MIT AND BSD-3-Clause | bitrate、application、complexity、OpusTags |
| `webm` | `@audio/encode-webm` / EBML-Matroska muxer + `encode-opus` | MIT（依赖 `encode-opus` 的 MIT/BSD） | bitrate、application |
| `wv` | `@audio/encode-wavpack` / libwavpack WASM | BSD-3-Clause | 16/24/32-bit、hybrid、无损/混合、APEv2 标签 |
| `gsm` | `@audio/encode-gsm` / libgsm WASM | MIT AND TU-Berlin-2.0 | 仅 8000 Hz 单声道原始帧 |

## 默认包不包含什么

为了避免把 GPL / LGPL-2.1 系列与 FDK 组件带入默认产物，core 构建刻意不打包：

- **解码侧**：AAC/ALAC（`@audio/decode-aac`，GPL-2.0）、AC-3/DTS（GPL-2.0-or-later）、APE/E-AC-3/WMA（LGPL-2.1-or-later）；以及依赖这些解码器的 MP4/MOV/MKV/WebM/AVI 容器解复用包。
- **编码侧**：`@audio/encode-mp3`（LAME，LGPL-2.0-or-later）、`@audio/encode-aac`（FFmpeg AAC，LGPL-2.1-or-later）、可选 `@audio/encode-aac-fdk`（Fraunhofer FDK 许可，不授予专利许可）、依赖 AAC/MP3 的 `@audio/encode-mp4` 与经其路由的 `@audio/encode-alac`。

对这些格式调用 `decode` / `encode` 会得到 `UnsupportedFormatException`，不会静默返回空字节。

## 重要：许可证不是“全部宽松”

- **解码 core 含 LGPL 组件**：上游 `@audio/decode-flac`、`@audio/decode-vorbis`、`@audio/decode-opus` 的预构建代码内嵌了 `codec-parser@2.5.0`，npm 元数据明确声明为 **LGPL-3.0-or-later**。因此整个默认 jar 不是纯宽松许可证组合，即使编码 core 包本身不包含 copyleft 编码器。
- **编码 core** 的声明为 MIT、BSD-3-Clause、Apache-2.0 与 libgsm 的 TU-Berlin-2.0 声明；其中 `@audio/encode-ogg` 内嵌 wasm-media-encoders、`@swc/helpers` 与 libogg/libvorbis 的许可证正文，`@audio/encode-flac` 内嵌 libflac.js 声明，`@audio/encode-gsm` 内嵌 libgsm 声明。
- jaudio 在仓库 [THIRD_PARTY_NOTICES.md](https://github.com/maxid/jaudio/blob/main/THIRD_PARTY_NOTICES.md) 与每个 jar 的 `META-INF/THIRD_PARTY_NOTICES.md`、`META-INF/licenses/` 中列出组件声明并提供正文。
- 是否接受 LGPL-3.0-or-later 及各项声明由你方发布场景判断；不接受时可在 [scripts/build-js.mjs](https://github.com/maxid/jaudio/blob/main/scripts/build-js.mjs) 的 core 白名单中移除相应格式自行构建。本页不构成法律意见。

## 可选：本地构建完整 bundle

如果项目可以接受 GPL/LGPL 与 FDK 条款，可重新生成解码与编码的完整 bundle：

```bash
node scripts/build-js.mjs --full
mvn -DskipTests package

# 恢复仓库默认 core bundle 并重新打包
node scripts/build-js.mjs && mvn -DskipTests package
```

也可用 `--out-dir <目录>` 将完整 bundle 输出到别处；`--target decode` 或 `--target encode` 可只重建一侧。完整解码 bundle 约 6.4 MB、编码 bundle 约 3.2 MB（含随可选依赖安装的 FDK-AAC）：

- `Jaudio.supportedFormats()` 返回 **31** 个标签，已实测解码 AAC/M4A、ALAC、AC-3、DTS、E-AC-3、APE、WMA、MP4/MOV 视频音轨、WebM/MKV 与 AVI。
- `Jaudio.supportedEncodeFormats()` 返回 **14** 个名称：增加 `mp3`、`aac`、`m4a`、`mp4`；`m4a`/`mp4` 可通过 `codec("alac")` 编码 ALAC（ALAC 不是独立方法名）。
- 完整构建包含 GPL-2.0-only、GPL-2.0-or-later、LGPL-2.1-or-later、LGPL-2.0-or-later（LAME）、LGPL-2.1-or-later（FFmpeg AAC）、Fraunhofer FDK、LGPL-3.0-or-later、BSD、Apache、MIT 与 TU-Berlin 等多项条款，**不是默认交付物**，且 FDK-AAC 明确不授予专利许可；分发前必须自行评估并履行全部上游义务。
