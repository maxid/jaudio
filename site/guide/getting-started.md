---
title: 快速开始
description: 安装 jaudio 4.5.0，在 Java 中解码 WAV、MP3、FLAC、Opus 等音频为 float[] PCM。
---

# 快速开始

jaudio 让 Java 程序在 JVM 进程内使用 [`@audio/decode`](https://github.com/audiojs/decode) 4.4.0 与 [`@audio/encode`](https://github.com/audiojs/encode) 1.13.0：既能解码为 PCM，也能把 PCM 编码回音频文件。你不需要安装 Node.js，不需要启动子进程，也不需要自己加载 WASM。

> **版本策略**：jaudio 使用自己的语义化版本；`jaudio 4.5.0` 同时封装 `@audio/decode 4.4.0` 与 `@audio/encode 1.13.0`。两个上游引脚记录在 `pom.xml` 的 `decode.version` / `encode.version` 中并由 CI 校验。

## 环境要求

- **Java**：JDK 11 及以上。库以 `--release 11` 编译，在 JDK 11 与 JDK 17 上实测通过。
- **平台**：macOS arm64/x64、Linux arm64/x64、Windows x64。
- **临时目录**：JVM 的 `java.io.tmpdir` 必须可写，Javet 会在那里解包 V8 原生库。

## 引入依赖

### Maven

发布到 Maven Central 之前，请先在仓库根目录执行 `mvn install`，然后在业务项目中声明：

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.5.0</version>
</dependency>
```

### 单个通用 jar

[GitHub Releases](https://github.com/maxid/jaudio/releases) 或本地 `mvn package` 会产出 `jaudio-4.5.0-all.jar`（约 79 MB）。它内含五个平台的 V8 原生库、上游 JS/WASM 和许可证正文，可以直接放进 classpath：

```bash
javac -cp jaudio-4.5.0-all.jar App.java
java  -cp jaudio-4.5.0-all.jar:. App
```

Windows 下 classpath 分隔符为 `;`。

## 第一次解码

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

        float[] left = audio.channel(0);              // 单声道副本
        float[][] channels = audio.channels();        // 所有声道的深拷贝
        float[] interleaved = audio.interleaved();    // 帧交错的副本
    }
}
```

`decode()` 会自动探测格式并整文件解码。返回的 `AudioData` 是不可变对象：所有访问器都返回副本，修改副本不会影响原结果。

## 再编码为其他格式

同一个 `Jaudio` / `JaudioEngine` 也可以把 `AudioData` 或自有 planar PCM 编码为 `EncodedAudio`：

```java
import io.github.maxid.jaudio.EncodeOptions;
import io.github.maxid.jaudio.EncodedAudio;

// 上一步得到的 AudioData 直接复用采样率、声道与 PCM
EncodedAudio flac = Jaudio.encode(audio, "flac", EncodeOptions.builder()
        .compression(5)
        .tag("title", "converted in Java")
        .build());
Files.write(Path.of("song.flac"), flac.bytes());

// 也可以编码自己生成的 PCM：float[声道][帧]
EncodedAudio opus = Jaudio.encode(new float[][]{left}, audio.sampleRate(), "opus",
        EncodeOptions.builder().bitrate(96).application("audio").build());
```

默认 core 包可编码 `wav/aiff/caf/qoa/flac/ogg/opus/webm/wv/gsm`；完整 API、选项和约束见[编码指南](/guide/encoding)，典型工作流见[编解码使用场景](/guide/workflows)。

## 显式格式与输入源

原始 GSM 帧没有文件签名，必须显式指定格式；其他没有可靠签名的数据也可以强制指定：

```java
byte[] rawGsm = Files.readAllBytes(Path.of("voice.gsm"));
AudioData speech = Jaudio.decode(rawGsm, "gsm");
```

格式名不区分大小写并忽略首尾空白，常用别名会规范化：

| 常用写法 | 规范名 |
|---|---|
| `ogg`、`vorbis` | `oga` |
| `wavpack` | `wv` |
| `wave` | `wav` |
| `aif` | `aiff` |

`Path` 与 `InputStream` 重载会读取完整内容；`InputStream` 读到 EOF 后不会关闭调用方的流。`detect(byte[])` 只返回上游 `audio-type` 的格式标签，不解码 PCM。

## 引擎与生命周期

`Jaudio` 静态门面持有进程级默认引擎，首次调用初始化约需 0.4–0.5 秒，然后复用 V8 Isolate 与 WASM 缓存。需要确定性释放资源、隔离配置或并行吞吐时，改用 `JaudioEngine`：

```java
import io.github.maxid.jaudio.JaudioEngine;

try (JaudioEngine engine = new JaudioEngine()) {
    AudioData first = engine.decode(Files.readAllBytes(Path.of("first.flac")));
    EncodedAudio compressed = engine.encode(first, "opus",
            EncodeOptions.builder().bitrate(64).application("voip").build());
    Files.write(Path.of("first.opus"), compressed.bytes());
}
```

- **同一引擎线程安全**：所有调用由实例监视器串行化。多个线程可以共享一个 `JaudioEngine`，不会损坏状态；压力与并发实测见[并发测试](/performance/concurrency)。
- **并行请增加引擎**：每个 `JaudioEngine` 拥有独立 V8 Isolate 与 WASM 缓存。在线程池中为每个工作线程持有独立引擎即可并行扩展。
- **关闭语义**：`close()` 幂等；关闭后的调用抛出 `IllegalStateException`。关闭一个引擎不会影响其他引擎或静态门面。

## API 速览

所有公开类型位于 `io.github.maxid.jaudio`：

| API | 说明 |
|---|---|
| `Jaudio.decode(byte[] / Path / InputStream [, String format])` | 自动探测或指定格式，整文件解码为 `AudioData` |
| `Jaudio.encode(AudioData / float[][], [int sampleRate,] String format [, EncodeOptions])` | 把 PCM 整块编码为 `EncodedAudio` |
| `Jaudio.detect(byte[])` | 返回 `Optional<String>` 格式标签 |
| `Jaudio.supportedFormats()` | 当前构建注册的规范格式名（不可变、按字母排序） |
| `Jaudio.supportedEncodeFormats()` | 当前构建注册的编码格式名（默认 10 个） |
| `Jaudio.newEngine()` | 新建独立 `JaudioEngine`，由调用方关闭 |
| `AudioData.sampleRate()` / `channelCount()` / `frameCount()` / `durationSeconds()` | 基本属性 |
| `AudioData.format()` | 上游探测标签或请求的规范格式 |
| `AudioData.channel(int)` / `channels()` / `interleaved()` | 单声道、所有声道或交错排列的 PCM 副本 |
| `EncodedAudio.format()` / `mimeType()` / `size()` / `bytes()` | 编码输出的格式、MIME、字节数与副本 |
| `EncodeOptions.builder()` | 设置位深、压缩、码率、质量、标签、markers/regions 等 |

异常约定：

- 格式不在当前构建中：`UnsupportedFormatException`（`JaudioException` 的子类）。解码自动探测到未包含的 M4A，或请求默认包没有的 `mp3` 编码器，均映射为该异常。
- 空输入、未知签名、截断或损坏数据、强制错误解码器、上游编码器拒绝的参数组合：`JaudioException`。
- 输入为 `null`：`NullPointerException`；非法 PCM 维度/sampleRate 或非法选项：`IllegalArgumentException`；`Path`/`InputStream` 读取失败：`IOException`。

## 下一步

- [支持格式与许可证](/guide/formats)：默认 core 包包含什么、为什么不默认打包 AAC/M4A、LGPL 组件提示。
- [编码指南](/guide/encoding)：编码 API、选项、标签与错误约定。
- [编解码使用场景](/guide/workflows)：转码、语音、素材、分析与并发服务。
- [性能实测](/performance/)：解码与编码的压力测试、并发测试与系统负载数据。
- [架构原理](/architecture)：为什么选择 JNI + 内嵌 V8、TypedArray 数据通道与宿主垫片。
