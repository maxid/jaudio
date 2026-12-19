---
title: 编解码使用场景
description: 在真实业务中选择 jaudio decode/encode 的场景指南：转码、无损归档、语音、Web/游戏素材、音频分析与并行服务。
---

# 编解码使用场景

jaudio 4.5.0 把解码与编码放在同一个 Java API、同一个 `JaudioEngine` 中：一侧把压缩音频变成可处理的 `AudioData`（每声道 `float[]` PCM），另一侧把 `AudioData` 或自有 PCM 编码为 `EncodedAudio`（完整字节）。两者共享 V8 Isolate 与引擎生命周期，因此大多数工作流不需要引入第二套媒体框架。

## 场景速查

| 目标 | 第一步（decode） | 第二步（encode） | 建议格式 |
|---|---|---|---|
| 格式转码、统一归档格式 | 任意 core 输入 | `encode(audio, "flac", ...)` | FLAC 无损；Opus 有损 |
| 制作浏览器可播放音频 | 读取源文件 | `encode(audio, "opus" / "webm", ...)` | Ogg Opus 或 WebM/Opus |
| 语音消息/通话录音 | 采集端自有 PCM，或解码旧语音 | `encode(pcm, 8000/48000, "opus" / "gsm", ...)` | Opus（`voip`）优先；GSM 仅互通旧系统 |
| 游戏/前端小音效 | 素材源文件或合成 PCM | `encode(pcm, rate, "qoa" / "wav", ...)` | QOA 节省体积；WAV 零解码成本 |
| 无损母带与分发 | WAV/AIFF/FLAC 输入 | `encode(audio, "flac" / "wv", bitDepth(24))` | FLAC 24-bit；WavPack 可切混合有损 |
| 音频特征分析或编辑 | `decode` 得到 `float[][]` | 先在 Java 中处理 PCM，再按需编码 | 过程格式用 WAV/FLAC |
| 高并发媒体服务 | 每工作线程一个引擎 | 使用有界任务队列，避免共享引擎上的 Ogg 长请求阻塞 | 热门格式预热；完整编解码器按需启用 full |

## 1. 转码：解码成 PCM，再编码为交付格式

`encode(AudioData, ...)` 自动沿用解码结果的采样率与声道数，输入 PCM 不会被修改：

```java
AudioData pcm = Jaudio.decode(Files.readAllBytes(Path.of("source.mp3")));

EncodedAudio flac = Jaudio.encode(pcm, "flac", EncodeOptions.builder()
        .compression(5)
        .tag("title", "Archive copy")
        .tag("artist", "maxid")
        .build());

Files.write(Path.of("archive.flac"), flac.bytes());
```

默认构建支持把 MP3、FLAC、Ogg Vorbis、Opus、WAV、AIFF、CAF、QOA、AMR、GSM、WavPack、TTA、MPC、DSD、MOD 等解码结果编码为 `wav/aiff/caf/qoa/flac/ogg/opus/webm/wv/gsm`，前提是采样率、声道数满足目标编码器（例如 GSM 只接受 8 kHz 单声道）。MP3、AAC、M4A/ALAC 编码属于需要本地 full 构建的可选能力。

> jaudio 不提供独立的重采样/混音 API。`AudioData` 会按原采样率进入编码器；Opus/WebM 编码器内部按上游实现处理输入采样率。如果需要改变速率或声道布局，请先在 Java 中处理 `float[][]` PCM，再用 `encode(float[][], sampleRate, ...)` 指定处理后的速率。

## 2. 无损归档与母带：位深、标签和标记

解码器返回的是规范化 float PCM；编码时指定 `bitDepth(24)` 可保留更精细的幅度：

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

- WAV/AIFF/CAF/FLAC/WavPack 为无损路径；FLAC 16/24-bit、WavPack 16/24/32-bit 可配置位深与压缩。
- WavPack 的 `hybrid(4)` 等选项可生成更小的混合有损文件；`highQuality`、`veryHigh`、`fast`、`extraProcessing`、`blockSamples` 用于微调。
- WAV 的 markers/regions、FLAC 标签、OpusTags、APEv2、Ogg 评论和 AIFF 标签由 `EncodeOptions` 的 `tag`/`addMarker`/`addRegion` 写入；标签最终内容与字符集遵循各上游编码器。

## 3. 语音与实时通信：优先 Opus，兼容旧系统用 GSM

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

- `application("voip")` 面向语音优化；`bitrate(24..64)` 是常见语音档位，音乐可提高码率并使用 `audio`。
- Ogg Opus 输出可直接由默认解码器读回为 `opus`；`webm` 编码输出 WebM/Opus 容器，但默认 core **不包含** WebM 解复用器，如需在 Java 内解码 WebM/MKV/MP4，请使用 full 构建。
- GSM 06.10 只有 8 kHz 单声道、13 kbit/s 原始 33 字节帧。编码 `gsm` 后没有 RIFF/Ogg 头，解码时必须传提示：`Jaudio.decode(bytes, "gsm")`。

## 4. Web 与游戏素材：按播放端选择容器

```java
int rate = 44_100;
float[][] sfx = { synthEffect(rate) };       // planar mono PCM

EncodedAudio qoa = Jaudio.encode(sfx, rate, "qoa");                   // small, ultra-fast to decode
EncodedAudio flac = Jaudio.encode(sfx, rate, "flac");                 // lossless asset
EncodedAudio wav = Jaudio.encode(sfx, rate, "wav",
        EncodeOptions.builder().bitDepth(16).build());                // zero decode cost
```

- **QOA** 是纯 JS 快速有损格式，本机实测默认混合负载中编码中位延迟约 2.1 ms；解码约 0.43 ms，适合短音效。
- **Ogg Opus** 编码延迟约 3.9 ms（0.3 秒立体声夹具），适合字节优先的 Web 音频。
- **Ogg Vorbis** 音质/码率选项丰富，但本机编码中位延迟约 27 ms，属于编码侧最重的 core 格式；大批量离线转码可分配独立引擎。 
- **WebM** 编码包含 EBML/Matroska 封装；若浏览器需要 WebM 而后续还要用 jaudio 默认包读回，请改为编码 `opus`（Ogg 容器）或启用 full 构建。

## 5. 分析、编辑与再编码

解码得到的是普通 Java 数组，可以在编码前按需做增益、静音裁剪、拼接或特征提取：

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

对于纯检测、可视化或统计，只调用 `decode` 或 `detect` 即可，不必编码。需要把结果交给其他系统时，再选择合适的目标格式。

## 6. 服务端并发与容量规划

编码与解码共享同一并发模型：

- **一个引擎适合混合负载**：内部由监视器串行化，线程安全。单引擎混合压力下 15 秒完成 3,396 次编码、零错误；但一次 27 ms 的 Ogg 编码会占用该引擎，使共享同一引擎的其他请求排队。
- **CPU 密集批量转码使用引擎池**：每个工作线程持有独立 `JaudioEngine`。8 引擎并行 FLAC 编码实测 4,343 encodes/s，为单引擎的 5.85×（共享主机 10 逻辑核、效率 73.1%）；解码 8 引擎为 5.19×。不要无限创建引擎；以压测得到的核心数与内存预算为准。
- **更快解码与更快编码的格式不同**：解码 WAV/AIFF/CAF 最快；编码 WAV 最快，GSM/FLAC/WavPack 居中，Ogg Vorbis 最慢。混合流量服务应优先关注 p95/p99，而不仅是平均吞吐。
- **资源生命周期**：引擎持有原生 V8 资源与 WASM 缓存，建议在应用启动时创建池并在关闭时逐一 `close()`。静态 `Jaudio` 适合低复杂度工具或一次性任务。

实测方法、完整逐格式数据与系统负载见[性能实测](/performance/)。

## 常见限制与排查

| 现象/限制 | 说明 |
|---|---|
| `UnsupportedFormatException` 提到 `mp3` / `m4a` | 当前为默认 core 构建；按[格式与许可证](/guide/formats)生成 full 构建，或改用可用编码器 |
| 解码 Ogg 返回 `oga`，编码 Ogg 返回 `ogg` | 两个上游的规范命名不同；API 两个方向都接受 `ogg`/`oga`/`vorbis` 别名 |
| GSM 编码/解码失败 | 编码只接受 8000 Hz 单声道；解码原始帧必须传 `"gsm"` 提示 |
| `JaudioException` 提示位深或采样率 | 该编码器不支持请求的位深/采样率；调整 `EncodeOptions` 或先处理 PCM |
| 想传专辑封面图片 | 当前 `EncodeOptions.meta` 仅支持文本、有限数值与布尔标签，不序列化二进制图片 |
| 想流式边录边发 | 当前 jaudio API 为整块 PCM → 完整 `EncodedAudio`；上游 chunk/stream 模式尚未暴露，超大素材请分批并在业务层控制内存 |
