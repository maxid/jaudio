---
title: 编码指南
description: 使用 jaudio 4.5.0 内嵌的 @audio/encode 1.13.0，将 float[] PCM 或 AudioData 编码为 WAV、FLAC、Opus、WebM 等格式。
---

# 编码指南

从 jaudio 4.5.0 开始，同一个引擎同时提供解码与编码。编码侧在 JVM 进程内嵌入 [`@audio/encode`](https://github.com/audiojs/encode) 1.13.0，与 `@audio/decode` 共享 Javet V8 Isolate，不需要 Node.js 或外部编码器。

## 环境与依赖

环境要求与[快速开始](/guide/getting-started)完全一致：JDK 11+、可写 `java.io.tmpdir`，支持 macOS arm64/x64、Linux arm64/x64、Windows x64。版本 `4.5.0` 同时封装 `@audio/decode 4.4.0` 与 `@audio/encode 1.13.0`。

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.5.0</version>
</dependency>
```

通用 jar 为 `jaudio-4.5.0-all.jar`（约 80 MB），普通 jar 为 `jaudio-4.5.0.jar`。

## 第一次编码

输入是 **planar float PCM**：一个 `float[]` 对应一个声道，所有声道必须等长且非空；`sampleRate` 由参数或 `AudioData` 提供。输出是完整的 `EncodedAudio` 值对象。

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.EncodeOptions;
import io.github.maxid.jaudio.EncodedAudio;
import io.github.maxid.jaudio.Jaudio;

import java.nio.file.Files;
import java.nio.file.Path;

// 解码得到的 AudioData 可以直接送入编码器，采样率与声道数自动沿用
AudioData pcm = Jaudio.decode(Files.readAllBytes(Path.of("master.wav")));

EncodedAudio flac = Jaudio.encode(pcm, "flac", EncodeOptions.builder()
        .compression(5)
        .tag("title", "My master")
        .tag("artist", "maxid")
        .build());

Files.write(Path.of("master.flac"), flac.bytes());
System.out.println(flac.format() + " / " + flac.mimeType() + " / " + flac.size() + " bytes");
```

也可以直接编码自己生成的 PCM：

```java
int sampleRate = 48000;
float[] left = new float[sampleRate];   // 由合成器、采集或业务逻辑产生的单声道 PCM
float[] right = new float[sampleRate];
// ... 填充 [-1.0, 1.0] 范围内的样本

EncodedAudio opus = Jaudio.encode(
        new float[][]{left, right},
        sampleRate,
        "opus",
        EncodeOptions.builder().bitrate(96).application("audio").build());
```

`EncodedAudio` 不可变：`format()` 返回上游编码器规范名，`mimeType()` 返回 MIME，`size()` 返回字节数，`bytes()` 返回副本。

## 默认支持的编码器

默认 core 编码 bundle 注册 **10 个规范名称**：`wav`、`aiff`、`caf`、`qoa`、`flac`、`ogg`、`opus`、`webm`、`wv`、`gsm`。格式名不区分大小写；别名 `wave → wav`、`aif → aiff`、`oga`/`vorbis → ogg`、`wavpack → wv` 会被规范化。

> 命名差异：编码上游使用 `ogg` 表示 Ogg Vorbis，而解码上游把同一文件识别为 `oga`。jaudio 保留各自上游规范名，并在两个方向都接受 `oga`/`ogg`/`vorbis` 作为提示别名。

| 编码器 | 典型用途 | 关键选项 | 说明 |
|---|---|---|---|
| `wav` | 无损母带、中间交换 | `bitDepth` 16/24/32、标签、markers/regions | PCM，纯 JS，最快 |
| `aiff` | Apple 无损交换 | `bitDepth` 16/24、标签 | 纯 JS |
| `caf` | Core Audio 无损 | `bitDepth` 16/32 | 纯 JS |
| `qoa` | 游戏音效、快速有损 | 默认参数 | 纯 JS，速度快、压缩率高 |
| `flac` | 无损归档、流媒体 | `bitDepth` 16/24、`compression` 0–8、标签 | libFLAC WASM |
| `ogg` | 通用有损音乐 | `quality` 0–10、标签 | libvorbis WASM |
| `opus` | 语音、播客、实时通信 | `bitrate`、`application` audio/voip/lowdelay、`complexity`、标签 | libopus WASM |
| `webm` | Web/浏览器播放的 Opus 容器 | `bitrate`、`application` | EBML/Matroska muxer + libopus |
| `wv` | 无损/混合有损归档 | `bitDepth` 16/24/32、`hybrid`、标签 | libwavpack WASM |
| `gsm` | 传统语音原始帧 | 仅 8 kHz 单声道 | libgsm WASM，输出无文件头的 33 字节帧 |

`Jaudio.supportedEncodeFormats()` 返回当前构建真实注册的集合。MP3（LAME，LGPL-2.0-or-later）、AAC（FFmpeg AAC，LGPL-2.1-or-later，可选 FDK-AAC）、M4A/MP4 与 ALAC 默认不包含；完整编码 bundle 另含 `mp3`、`aac`、`m4a`、`mp4`，其中 `m4a`/`mp4` 可用 `codec("alac")` 选择 ALAC。详见[格式与许可证](/guide/formats)。

## EncodeOptions

`EncodeOptions` 不可变，由 `EncodeOptions.builder()` 创建；不设置任何字段即使用各编码器默认值。样本率由输入决定，不属于 options。

| 方法 | 适用编码器 | 说明 |
|---|---|---|
| `bitrate(int kbps)` | opus、webm（完整包还含 mp3/aac/mp4） | 目标码率，单位 kbps |
| `quality(double 0–10)` | ogg（完整包还含 mp3） | VBR 质量 |
| `bitDepth(16/24/32)` | wav、aiff、caf、flac、wv | 位深；具体支持值由编码器校验 |
| `compression(0–8)` | flac | 压缩级别，越高越小越慢 |
| `application("audio" / "voip" / "lowdelay")` | opus、webm | 编码优化目标 |
| `complexity(0–10)` | opus | libopus 编码复杂度 |
| `hybrid(Double)` | wv | WavPack 混合有损（<24 为 bps，≥24 为 kbps） |
| `highQuality` / `veryHigh` / `fast` / `extraProcessing` / `blockSamples` | wv | WavPack 精细调优 |
| `tag(key, value)` / `meta(Map)` | wav、flac、ogg、opus、wv、aiff（及完整包 m4a） | 文本/数值/布尔标签；不暴露二进制图片字段 |
| `addMarker` / `addRegion` | wav | 采样点标记与带长度区域 |
| `profile("lc" / "he" / "hev2")`、`codec(...)`、`addChapter(...)` | 完整包 aac/m4a/mp4 | 默认 core 中可构建但无对应编码器 |

构建器会对明显非法的取值立即抛 `IllegalArgumentException`（如 `quality(11)`、`bitDepth(8)`、`compression(9)`、空标签键、负 marker）；编码器特有约束（如 GSM 只接受 8000 Hz 单声道、FLAC 不接受 32-bit）由上游校验并以 `JaudioException` 返回。

## 元数据与标记

```java
EncodedAudio wav = Jaudio.encode(pcm, "wav", EncodeOptions.builder()
        .tag("title", "jáudio")
        .tag("artist", "maxid")
        .tag("year", 2026)
        .addMarker(44100, "verse")
        .addRegion(88200, 88200, "chorus")
        .build());
```

标签通过 JSON 安全转义进入 V8，支持 Unicode 与引号。WAV 的 markers/regions 写入 cue/list 结构；FLAC 写 Vorbis Comment；Opus 写 OpusTags；WavPack 写 APEv2；Ogg Vorbis 写评论头。标签支持范围遵循上游，例如 QOA 与 GSM 不承载标签。

## API 速览

静态入口 `Jaudio` 与实例 `JaudioEngine` 提供相同重载：

| API | 说明 |
|---|---|
| `encode(AudioData audio, String format [, EncodeOptions options])` | 使用 `audio.sampleRate()` 与所有声道编码 |
| `encode(float[][] channels, int sampleRate, String format [, EncodeOptions options])` | 编码 planar PCM；返回 `EncodedAudio` |
| `supportedEncodeFormats()` | 当前构建的规范编码格式名（字母序、不可变） |
| `EncodedAudio.format()` / `mimeType()` / `size()` / `bytes()` | 输出格式、MIME、字节数与副本 |
| `EncodeOptions.builder()` / `defaults()` | 创建选项 |

错误与生命周期：

- 本构建没有的编码器（如默认包请求 `mp3`）抛 `UnsupportedFormatException`，消息会列出可用编码器。
- 上游编码失败（参数超出该格式能力、无效位深等）抛 `JaudioException`。
- `null` PCM/格式字段抛 `NullPointerException`；空声道、声道长度不一致、空帧、非正 `sampleRate` 或非法 builder 取值抛 `IllegalArgumentException`。
- 编解码共用同一个 `JaudioEngine`：同一引擎线程安全、调用串行化；关闭后所有 encode/decode 调用抛 `IllegalStateException`。并行吞吐使用多个引擎。

## 下一步

- [编解码使用场景](/guide/workflows)：转码、语音归档、素材生成与并行流水线。
- [性能实测](/performance/)：编码压力测试与 1/2/4/8 引擎并发 FLAC 编码数据。
- [格式与许可证](/guide/formats)：默认与完整构建的编码器、许可证与本地构建命令。
