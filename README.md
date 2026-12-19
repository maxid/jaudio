# jaudio

**简体中文** | [English](README.en.md) | [在线文档](https://bit.uscan.cn/jaudio/) | [English site](https://bit.uscan.cn/jaudio/en/)

**在 JVM 里同时复用 [`@audio/decode`](https://github.com/audiojs/decode) 与 [`@audio/encode`](https://github.com/audiojs/encode) 的 JS/WASM 编解码能力。**

jaudio 是一个跨平台 Java 库：通过 [Javet](https://github.com/caoccao/Javet) 的 JNI 绑定在 JVM 进程内嵌入 V8 15.9，在同一个 Isolate 中运行上游 `@audio/decode 4.4.0` 与 `@audio/encode 1.13.0`。调用方不需要安装 Node.js、不需要启动子进程，也不需要手工加载 WASM：

- **解码**：`byte[]` / `Path` / `InputStream` → 不可变 `AudioData`（每声道 `float[]` PCM）。
- **编码**：`AudioData` 或自有 `float[][]` PCM → 不可变 `EncodedAudio`（完整文件字节、规范格式名与 MIME）。

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.EncodeOptions;
import io.github.maxid.jaudio.EncodedAudio;
import io.github.maxid.jaudio.Jaudio;

import java.nio.file.Files;
import java.nio.file.Path;

AudioData pcm = Jaudio.decode(Files.readAllBytes(Path.of("song.mp3")));

EncodedAudio flac = Jaudio.encode(pcm, "flac", EncodeOptions.builder()
        .compression(5)
        .tag("title", "Archive copy")
        .tag("artist", "maxid")
        .build());
Files.write(Path.of("archive.flac"), flac.bytes());
```

## 版本与坐标

- **jaudio 发布版本**：`4.5.0`。这是保持 `@audio/decode 4.4.0` 兼容、同时加入 `@audio/encode 1.13.0` 的功能版本；jaudio 此后使用自己的语义化版本，两个上游引脚分别记录在 `pom.xml` 的 `decode.version` / `encode.version` 中。
- **Maven 坐标**：`io.github.maxid:jaudio:4.5.0`。
- **Java 包**：`io.github.maxid.jaudio`。
- **自动模块名**：`io.github.maxid.jaudio`。
- **仓库**：[maxid/jaudio](https://github.com/maxid/jaudio) · **文档站点**：[中文](https://bit.uscan.cn/jaudio/) / [English](https://bit.uscan.cn/jaudio/en/)。

## 为什么是“JNI + 内嵌 V8”

解码上游与编码上游都是 **JS + WASM**，不是可直接链接的 C 库：声学编解码器编译为 WebAssembly，而格式探测、容器解复用/封装、Opus 重采样、flush、声道处理、标签与错误处理在 JS 中。只给某个 `.wasm` 包一层 JNI 无法复用这些成果；重写全部代码则会脱离上游。

jaudio 通过 Javet 将两个固定提交的上游包打成 classpath 中的 IIFE bundle，在同一个 `V8Runtime` 中加载 `__jaudioBridge` 与 `__jaudioEncodeBridge`：

```text
编码字节 ──Uint8Array──▶ __jaudioBridge.decode ──Float32Array[]──▶ AudioData
                                                                  │
                                             AudioData / float[][] PCM
                                                                  ▼
EncodedAudio ◀──Uint8Array── __jaudioEncodeBridge.encode ◀──Float32Array[]
```

字节与 PCM 通过 TypedArray 直接跨 JNI 拷贝，没有 base64/JSON 传 PCM；V8 引用全部在 `finally` 中回收。完整方案比较、双 bundle 流水线、宿主垫片及 TypedArray 兼容性修正见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) 与[在线架构页](https://bit.uscan.cn/jaudio/architecture.html)。

> 2026-12-19 曾按“与 `@audio/codec` 版本一致”的早先建议把纯解码版对齐为 `4.4.0`；npm 与 audiojs 组织均无该包。加入编码后两个上游版本不再相同，因此 `4.5.0` 作为 jaudio 自身功能发布版本，上游 `@audio/decode 4.4.0` / `@audio/encode 1.13.0` 单独固定并由 `scripts/check-version.mjs` 校验。

## 双语文档站点与实测性能

VitePress 1.6.4 站点源码在 [`site/`](site)，通过 GitHub Actions 部署到 GitHub Pages：

- 中文站点：<https://bit.uscan.cn/jaudio/>
- English site：<https://bit.uscan.cn/jaudio/en/>
- 导航含快速开始、编码指南、编解码使用场景、格式与许可证、构建与发布、架构、性能实测。
- 性能专区由真实结果 JSON 驱动的 Vue 组件呈现，包含**解码与编码**的压力测试、并发测试和系统负载。

> **部署地址说明**：`maxid` 账号的 GitHub Pages 用户站（`maxid/maxid.github.io`）绑定了自定义域名 `bit.uscan.cn`，项目站点继承该域名，GitHub API 返回的正式地址为 `https://bit.uscan.cn/jaudio/`。默认地址 `https://maxid.github.io/jaudio/` 会被 GitHub 重定向到该域名下的 `/jaudio/`；建议直接使用上方的 HTTPS 自定义域名。若以后解除用户站自定义域名，需要把站点 `SITE` 与文档链接改回 `maxid.github.io/jaudio/`。

### 本次实测摘要

2026-12-19 在 Apple M1 Max（10 逻辑核 / 64 GiB，共享开发机）上的实际结果：

| 指标 | 实测值 |
|---|---:|
| 解码逐格式持续压力 | WAV 最高 5,941.8 decodes/s；GSM 实时播放 3,576.5× |
| 解码 15 秒混合负载 | 11,570 次解码，771.29 decodes/s，458.0× 实时，0 错误 |
| 解码混合延迟 | p50 1.009 ms · p95 3.574 ms · p99 3.856 ms |
| 解码 8 引擎并发（FLAC） | 8,681.54 decodes/s，5.19× 加速，效率 64.9%，0 错误 |
| 解码共享单引擎（8 线程） | 1,577.18 decodes/s，为单引擎的 94.3%，0 错误 |
| 编码逐格式持续压力 | WAV 最高 5,370.7 encodes/s；GSM 实时处理 1,756.7× |
| 编码 15 秒混合负载 | 3,396 次编码，226.06 encodes/s，106.2× 实时，0 错误 |
| 编码混合延迟 | p50 1.670 ms · p95 27.169 ms · p99 28.321 ms |
| 编码 8 引擎并发（FLAC） | 4,343.10 encodes/s，5.85× 加速，效率 73.1%，0 错误 |
| 编码共享单引擎（8 线程） | 727.34 encodes/s，为单引擎的 98.0%，0 错误 |
| 压力期间主机 CPU | 解码：均值 30.5% / 峰值 69.8%；编码：均值 35.3% / 峰值 69.8% |
| JVM 堆（显式 GC 后） | 解码 9.1 MiB；编码 9.0 MiB，均低于各组压测前 |

测试期间主机背景负载较高：解码压测时 1 分钟负载约 9–16，编码阶段约 16–20。绝对值适合在同一环境下做相对观察；编码 Ogg Vorbis 明显较慢（中位约 27 ms），是混合尾延迟升高的原因。原始 JSON 位于 [`benchmarks/results/`](benchmarks/results)，基准程序与方法见 [`benchmarks/README.md`](benchmarks/README.md) 和[在线性能专区](https://bit.uscan.cn/jaudio/performance/)。

## 平台与运行时

| 项目 | 支持范围 |
|---|---|
| 操作系统 / CPU | macOS arm64、macOS x86_64、Linux x86_64、Linux arm64、Windows x86_64 |
| Java | JDK 11 及以上（产物以 `--release 11` 编译；已完成 JDK 11 与 17 验证） |
| 解码运行时 | Javet 6.0.5 内嵌 V8 15.9 + `@audio/decode 4.4.0` bundle |
| 编码运行时 | 同一 Javet V8 Isolate + `@audio/encode 1.13.0` bundle |
| 原生库加载 | Javet 将匹配平台的 V8 动态库释放到 JVM 临时目录，`java.io.tmpdir` 必须可写 |

> Javet 6.0.5 没有 Windows arm64 的 V8 桌面原生包；Windows 仅 x86_64。

## 快速开始

### 方式 A：单个通用 jar

仓库把五个平台的 V8 原生库、两个上游 JS/WASM bundle 与许可证材料打进 `jaudio-4.5.0-all.jar`（约 80 MB），直接放进 classpath 即可：

```bash
mvn package -DskipTests
javac -cp target/jaudio-4.5.0-all.jar App.java
java  -cp target/jaudio-4.5.0-all.jar:. App
```

Windows 下 classpath 分隔符是 `;`。

### 方式 B：Maven 依赖

`pom.xml` 已配置面向 Maven Central 的 `nexus-central-release` profile；实际部署与控制台确认由维护者人工执行，流程见 [docs/releasing.md](docs/releasing.md)。在 Central 可解析到 `4.5.0` 之前，可下载 [GitHub Releases](https://github.com/maxid/jaudio/releases) 产物或先 `mvn install`：

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.5.0</version>
</dependency>
```

普通 `jaudio-4.5.0.jar`（约 1.7 MB）含 Java 类、两个 bundle 与许可证；Javet 及五个平台原生 jar 通过 Maven 自动解析。

### 解码与编码示例

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.EncodeOptions;
import io.github.maxid.jaudio.EncodedAudio;
import io.github.maxid.jaudio.Jaudio;
import io.github.maxid.jaudio.JaudioEngine;
import io.github.maxid.jaudio.UnsupportedFormatException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public class App {
    public static void main(String[] args) throws Exception {
        // 1. 解码文件为 PCM；自动探测格式
        AudioData audio = Jaudio.decode(Files.readAllBytes(Path.of("song.ogg")));
        System.out.printf("%s, %d Hz, %d channels, %d frames%n",
                audio.format(), audio.sampleRate(), audio.channelCount(), audio.frameCount());

        // 2. 只需要格式标签时不解码样本
        Optional<String> label = Jaudio.detect(Files.readAllBytes(Path.of("song.ogg")));

        // 3. 再编码为 FLAC（沿用 AudioData 的采样率与声道）
        EncodedAudio flac = Jaudio.encode(audio, "flac", EncodeOptions.builder()
                .compression(5).tag("title", "song").tag("artist", "maxid").build());
        Files.write(Path.of("song.flac"), flac.bytes());
        System.out.println(flac.format() + " / " + flac.mimeType() + " / " + flac.size());

        // 4. 直接编码自有 planar PCM：float[声道][帧]
        float[][] stereo = audio.channels();
        EncodedAudio opus = Jaudio.encode(stereo, audio.sampleRate(), "opus",
                EncodeOptions.builder().bitrate(96).application("audio").build());

        // 5. 原始 GSM 帧没有文件头，解码必须传提示；生命周期由调用方控制
        try (JaudioEngine engine = new JaudioEngine()) {
            AudioData speech = engine.decode(Files.readAllBytes(Path.of("raw-gsm.bin")), "gsm");
            Files.write(Path.of("voice.gsm"), engine.encode(speech, "gsm").bytes());
        }

        try {
            Jaudio.encode(stereo, 44100, "mp3");   // 默认 core 不含 MP3 编码器
        } catch (UnsupportedFormatException e) {
            System.out.println(e.getMessage());
        }
    }
}
```

## 默认支持格式

### 解码：19 个规范格式名

`Jaudio.supportedFormats()` 返回实际集合。提示不区分大小写，`null`/空白表示自动探测；别名：`ogg`/`vorbis → oga`、`wavpack → wv`、`wave → wav`、`aif → aiff`。

| 规范名 | 说明 | 上游解码包 / 引擎 | 上游声明的许可证 |
|---|---|---|---|
| `mp3` | MPEG Layer III | `@audio/decode-mp3` / mpg123 WASM | MIT |
| `flac` | FLAC | `@audio/decode-flac` / libFLAC WASM | MIT；内嵌 `codec-parser` 为 **LGPL-3.0-or-later** |
| `opus` | Ogg Opus（含多声道） | `@audio/decode-opus` / libopus WASM | MIT；内嵌 `codec-parser` 为 **LGPL-3.0-or-later** |
| `oga` | Ogg Vorbis | `@audio/decode-vorbis` / libvorbis WASM | MIT；内嵌 `codec-parser` 为 **LGPL-3.0-or-later** |
| `wav` | PCM 8/16/24/32-bit、float32/64、A-law、µ-law、MS/IMA ADPCM | `@audio/decode-wav` / 纯 JS | MIT |
| `qoa` | Quite OK Audio | `@audio/decode-qoa` | MIT |
| `aiff` | AIFF / AIFF-C | `@audio/decode-aiff` / 纯 JS | MIT |
| `caf` | Apple Core Audio Format | `@audio/decode-caf` / 纯 JS | MIT |
| `amr` | AMR-NB / AMR-WB | `@audio/decode-amr` / opencore-amr WASM | Apache-2.0 |
| `gsm` | GSM 06.10 原始帧，**解码必须传格式提示** | `@audio/decode-gsm` / libgsm WASM | MIT |
| `wv` | WavPack | `@audio/decode-wavpack` / libwavpack WASM | BSD-3-Clause |
| `tta` | True Audio 无损 | `@audio/decode-tta` / 纯 JS | MIT |
| `mpc` | Musepack SV7 / SV8 | `@audio/decode-mpc` / libmpcdec WASM | BSD-3-Clause |
| `dsf`, `dff` | DSD（DSF / DSDIFF）转 PCM | `@audio/decode-dsd` / 纯 JS | MIT |
| `mod`, `xm`, `s3m`, `it` | tracker 模块（MOD/XM/S3M/IT/MPTM 等） | `@audio/decode-mod` / libopenmpt WASM | BSD-3-Clause |

### 编码：10 个规范格式名

`Jaudio.supportedEncodeFormats()` 返回实际集合。编码保留上游命名，所以 Ogg Vorbis 的编码规范名是 `ogg`，而解码标签是 `oga`；两个方向都接受 `ogg`/`oga`/`vorbis` 别名。其他编码别名：`wave → wav`、`aif → aiff`、`wavpack → wv`。

| 规范名 | 引擎 | 上游声明许可证 | 能力与常用选项 |
|---|---|---|---|
| `wav` | `@audio/encode-wav` / 纯 JS | MIT | 16-bit 默认；`bitDepth` 16/24/32、标签、markers/regions、最快 |
| `aiff` | `@audio/encode-aiff` / 纯 JS | MIT | 16/24-bit、标签 |
| `caf` | `@audio/encode-caf` / 纯 JS | MIT | 16/32-bit |
| `qoa` | `@audio/encode-qoa` / 纯 JS | MIT | 有损轻量音效 |
| `flac` | `@audio/encode-flac` / libFLAC WASM via libflac.js | MIT AND BSD-3-Clause | 16/24-bit、`compression` 0–8、标签 |
| `ogg` | `@audio/encode-ogg` / libvorbis + libogg WASM | MIT AND BSD-3-Clause AND Apache-2.0 | `quality` 0–10、标签；core 中编码最慢 |
| `opus` | `@audio/encode-opus` / libopus WASM | MIT AND BSD-3-Clause | `bitrate`、`application` audio/voip/lowdelay、`complexity`、OpusTags |
| `webm` | `@audio/encode-webm` / EBML-Matroska muxer + `encode-opus` | MIT（依赖 MIT/BSD 的 `encode-opus`） | `bitrate`、`application`；WebM/Opus 容器 |
| `wv` | `@audio/encode-wavpack` / libwavpack WASM | BSD-3-Clause | 16/24/32-bit、`hybrid` 混合有损、无损/混合、APEv2 标签 |
| `gsm` | `@audio/encode-gsm` / libgsm WASM | MIT AND TU-Berlin-2.0 | 仅 8000 Hz 单声道原始帧 |

**默认 core 不包含**：解码侧 AAC/ALAC/M4A、MP4/MOV/MKV/WebM/AVI 容器、AC-3/DTS/APE/E-AC-3/WMA；编码侧 MP3（LAME LGPL-2.0-or-later）、AAC（FFmpeg AAC LGPL-2.1-or-later，可选 FDK-AAC）、M4A/MP4 与经其路由的 ALAC。对这些格式调用 `decode`/`encode` 会抛 `UnsupportedFormatException`。

### 许可证提示与本地 full 构建

- 默认**解码** core 虽避开 GPL/LGPL-2.1 解码器，但上游 FLAC/Vorbis/Opus 包内嵌了 **LGPL-3.0-or-later** 的 `codec-parser@2.5.0`，因此整个默认 jar 不是纯宽松许可证组合。
- 默认**编码** core 不含 copyleft 或 FDK 编码器；其声明为 MIT/BSD-3-Clause/Apache-2.0/TU-Berlin-2.0。整个默认 jar 仍须结合解码侧 LGPL 组件评估。
- 组件清单与许可证正文在 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)，并打入 jar 的 `META-INF/THIRD_PARTY_NOTICES.md` 与 `META-INF/licenses/`。

如你的场景接受 GPL/LGPL/FDK，可在本地生成完整 bundle：

```bash
node scripts/build-js.mjs --full
mvn -DskipTests package

# 恢复默认 core bundle 并重新打包
node scripts/build-js.mjs && mvn -DskipTests package
```

`--out-dir <目录>` 可将 full bundle 输出到别处，`--target decode|encode` 可只重建一侧。完整解码 bundle 约 6.4 MB，`Jaudio.supportedFormats()` 返回 **31** 个标签；完整编码 bundle 约 3.2 MB（含随可选依赖安装的 FDK-AAC），`Jaudio.supportedEncodeFormats()` 返回 **14** 个名称（增加 `mp3`、`aac`、`m4a`、`mp4`；`m4a`/`mp4` 通过 `codec("alac")` 选择 ALAC）。完整构建含 GPL-2.0-only、GPL-2.0-or-later、LGPL-2.0-or-later（LAME）、LGPL-2.1-or-later（FFmpeg AAC）、LGPL-2.1-or-later（APE/E-AC-3/WMA）、LGPL-3.0-or-later、Fraunhofer FDK（明确不授予专利许可）等条款，**不是默认交付物**，分发前必须自行评估并履行全部上游义务。

## API 速览

公开类型位于 `io.github.maxid.jaudio`：

| API | 作用 |
|---|---|
| `Jaudio.decode(byte[] / Path / InputStream [, String format])` | 自动探测或指定解码器，整文件解码为 `AudioData` |
| `Jaudio.encode(AudioData audio, String format [, EncodeOptions options])` | 用音频的采样率与声道整块编码为 `EncodedAudio` |
| `Jaudio.encode(float[][] channels, int sampleRate, String format [, EncodeOptions options])` | 编码自有 planar PCM |
| `Jaudio.detect(byte[])` | 返回 `Optional<String>` 格式标签，不解码 |
| `Jaudio.supportedFormats()` / `supportedEncodeFormats()` | 当前构建实际注册的解码/编码规范名（不可变、排序） |
| `Jaudio.newEngine()` / `new JaudioEngine()` | 创建独立的 `AutoCloseable` 引擎，同时具备编解码 API |
| `AudioData.sampleRate()` / `channelCount()` / `frameCount()` / `durationSeconds()` / `format()` | PCM 基本属性与上游探测标签 |
| `AudioData.channel(int)` / `channels()` / `interleaved()` | 防御性 PCM 副本 |
| `EncodedAudio.format()` / `mimeType()` / `size()` / `bytes()` | 编码输出规范名、MIME、字节数、字节副本 |
| `EncodeOptions.builder()` / `defaults()` | 位深、压缩、码率、质量、application、complexity、hybrid、标签、markers、regions、chapters 等 |

`EncodeOptions` 是输入采样率之外的选项；它支持 `bitrate`、`quality(0–10)`、`bitDepth(16/24/32)`、`compression(0–8)`、`application(audio/voip/lowdelay)`、`complexity(0–10)`、`hybrid`、WavPack 高级选项、`tag`/`meta`（字符串、有限数值、布尔，不含二进制图片）、`addMarker`/`addRegion`、`addChapter`、完整包的 `profile`/`codec`。非法 builder 取值立即抛 `IllegalArgumentException`；格式特定约束（GSM 只接受 8 kHz 单声道、FLAC 不接受 32-bit）由上游校验并抛 `JaudioException`。

完整语义：

- 输入 `byte[]`、`Path`、`InputStream` 按完整文件解码；流读到 EOF 但不关闭调用方流。
- `AudioData` 与 `EncodedAudio` 均不可变，访问器返回副本；编码输出非空。
- 格式缺失或请求本构建没有的编码器（如默认包 `mp3`）抛 `UnsupportedFormatException`；空输入/未知签名/损坏数据/上游拒绝的选项抛 `JaudioException`。
- `null` 按契约抛 `NullPointerException`；空 PCM、声道不等长、非正采样率、非法 builder 值抛 `IllegalArgumentException`；`Path`/`InputStream` 读取失败抛 `IOException`。

更多用法见在线[编码指南](https://bit.uscan.cn/jaudio/guide/encoding.html)与[编解码使用场景](https://bit.uscan.cn/jaudio/guide/workflows.html)。

### 线程安全与生命周期

- 一个 `JaudioEngine` 的编码、解码与探测方法均由同一实例监视器串行化，线程安全。8 线程共享单引擎时解码保持独立单引擎的 94.3%、FLAC 编码保持 98.0%，全部零错误；代价是锁等待。
- 并行吞吐请创建多个引擎：每个 `JaudioEngine` 拥有独立 V8 Isolate 与两个 bundle 的 WASM 缓存。8 个独立引擎实测解码 5.19×、编码 5.85×。
- `close()` 幂等，释放 runtime；之后的 encode/decode/detect 均抛 `IllegalStateException`，不影响其他引擎或静态 `Jaudio` 门面。
- 一次 Ogg Vorbis 编码约 27 ms，会阻塞共享同一引擎的其他调用者；批量转码应使用引擎池并按需限流。

## 构建、基准与双语文档站点

```bash
mvn test          # 42 个集成测试
mvn package       # 普通 jar + 五平台通用 -all.jar

mvn -DskipTests package
benchmarks/run-benchmarks.sh   # 解码/编码压力 + 并发 + 环境/系统采样
node benchmarks/sync-site-data.mjs

cd site
npm ci
npm run build     # VitePress 输出 site/.vitepress/dist，base=/jaudio/
```

构建 Java 产物只需要 JDK 11+ 与 Maven 3.8+。只重建一个 bundle：`node scripts/build-js.mjs --target decode` 或 `--target encode`；要求 Git、Node.js 18+、npm 及首次网络，脚本分别固定 `audiojs/decode@58c36d894fb2f59e0d943d61f1b584d2777db7a2` 与 `audiojs/encode@ec691796d760d1f5481d0a7499ff42b75c3e7fc0`。

`benchmarks/results/` 保存五个文件：`environment.json`、`stress-results.json`、`concurrency-results.json`、`encode-stress-results.json`、`encode-concurrency-results.json`。基准程序无第三方依赖，以 JDK 17 运行并使用 JMX 每 250 ms 采样 CPU、负载与堆；`--mode encode` 仅跑编码侧，`--format-ms`/`--mixed-ms`/`--rounds`/`--target-ms` 可缩短运行。站点组件在构建时直接导入同步后的 JSON，展示的是签入快照，不伪称实时监控。

```text
src/main/java/io/github/maxid/jaudio/        API: Jaudio、JaudioEngine、AudioData、EncodedAudio、EncodeOptions、异常
src/main/resources/io/github/maxid/jaudio/   jaudio-bundle.js + jaudio-encode-bundle.js（core，签入）
scripts/build-js.mjs                         双上游可复现 bundle 构建（--full/--target/--out-dir）
scripts/js/                                  两个桥接入口与裸 V8 宿主垫片
scripts/check-version.mjs                    发布版本与两个上游 pin 的一致性检查
scripts/release/                             Central 只读前置检查与上线后制品校验
src/test/                                    42 个测试与小型夹具及来源
benchmarks/                                  基准 Java 源码、五份结果 JSON、同步脚本
site/                                        VitePress 中英文站点、Vue 性能组件与实测数据快照
examples/Smoke.java                          独立通用 jar 冒烟示例
licenses/                                    第三方许可证正文（decode/encode/Javet）
docs/ARCHITECTURE.md                         中文架构与设计记录
docs/releasing.md                            Maven Central 发布规范、人工部署交接与回退
```

### 版本一致性检查

`node scripts/check-version.mjs` 校验：

1. `pom.xml` 项目 `<version>` == `site/package.json` 的 `version`（`4.5.0`）；
2. `pom.xml` `<decode.version>4.4.0</decode.version>` == `DECODE.version` == `scripts/js/bridge-entry.js` 的 `version`；
3. `pom.xml` `<encode.version>1.13.0</encode.version>` == `ENCODE.version` == `scripts/js/encode-bridge-entry.js` 的 `version`；
4. 两个固定上游 commit SHA 与构建脚本一致。

### GitHub Pages 与 CI

- [`.github/workflows/pages.yml`](.github/workflows/pages.yml)：推送到 `main` 或 `workflow_dispatch`，Node.js 22 执行 `npm ci && npm run build`，上传 `site/.vitepress/dist` 并通过 `actions/deploy-pages` 部署到继承的自定义域名 `https://bit.uscan.cn/jaudio/`。仓库 Pages 已启用为 GitHub Actions 来源；重建仓库时需重新在 Settings → Pages 启用。
- [`.github/workflows/ci.yml`](.github/workflows/ci.yml)：测试矩阵为 Linux x64/arm64、macOS arm64/x64、Windows x64 上的 Temurin 11 `mvn verify` 与通用 jar 冒烟；另有 Node 22 上的 bundle 可复现性、版本一致性、VitePress 站点构建 job，以及 JDK 17 上跳过 GPG 的 Central 发布构件预演 job（验证 POM/常规 jar/sources/javadoc 生成且不生成 `-all.jar`）。

## 验证

本地与 CI 实际执行并通过：

- `mvn clean verify`：**42 个测试全部通过**。30 个解码/API 测试（20 个真实夹具解码对照、WAV 逐采样、无损格式位级一致、别名、M4A 拒绝、损坏输入、路径/流、不可变、并发、关闭等）与 12 个编码测试（WAV/AIFF/CAF/FLAC/WavPack 16/24-bit 往返误差、WavPack hybrid、QOA、GSM、Ogg Vorbis、Opus、WebM/OpusHead、`AudioData` 直转 FLAC、别名、缺失编码器拒绝、无效 PCM/选项、标签/markers/regions、不可变、并发编码、关闭后拒绝）。
- 编码往返经独立解码 bundle 验证采样率、声道、帧数、PCM 误差与容器魔数/OpusHead；测试还检查超范围 builder 参数与上游 GSM/FLAC 限制的错误映射。
- 基准完整运行：解码 16 种格式各 2 秒 + 15 秒混合（11,570 次、0 错误），解码并发 1/2/4/8 引擎各 3 轮 + 共享单引擎；编码 10 种格式各 2 秒 + 15 秒混合（3,396 次、0 错误），编码并发各 3 轮 + 共享单引擎；250 ms 采样主机/JVM CPU、负载与堆。
- 通用 jar（`examples/Smoke.java`）在 macOS arm64、macOS x86_64（Rosetta）、Linux arm64 与 Linux x86_64（Docker）上实际解码并完成 FLAC 编码往返；JDK 11（Corretto 11.0.28）与 JDK 17（Tencent Kona）运行通过。
- 外部 Maven 消费者仅声明 `io.github.maxid:jaudio:4.5.0` 即可编译运行并自动解析五个平台原生依赖。
- 可选 full bundle 实测：解码侧 12 个额外/回归夹具（M4A/AAC/ALAC/AC-3/DTS/APE/WMA/E-AC-3/MP4/WebM/AVI/WAV）成功；编码侧额外验证 MP3、AAC/HE-AAC、M4A(AAC/ALAC/FLAC)、MP4(Opus) 等均可生成输出。测试后已恢复默认 core bundle 并重跑构建。
- Maven Central 发布预演：`mvn -P nexus-central-release -Dgpg.skip=true clean verify` 通过 42 个测试并生成 `jaudio-4.5.0.jar`、`-sources.jar`、`-javadoc.jar`，`maven-shade-plugin` 在 profile 中跳过（无 `-all.jar`）。Javadoc 链接错误已修复；真实 GPG 签名（口令由维护者输入）、`mvn deploy` 与 Central Portal 上线确认须由人执行，步骤见 [docs/releasing.md](docs/releasing.md)。
- 站点：`npm ci`（Node 22/npm 10）与 `npm run build`（Node 22 与 Node 24）成功；Chromium 桌面/移动端截图、中英文首页/指南/性能页面检查零控制台错误与失败请求；生产 HTML 内部引用与本地文档链接校验通过。
- GitHub Actions：main 的测试矩阵（**五个平台含 Windows x64、macOS arm64/x64、Linux arm64/x64**）与 site、bundle、版本检查，以及 tag `v4.5.0` 的 CI 和 Pages 构建部署均由本次提交触发并验证（最终状态以仓库 Actions 与线上站点为准）。

## 当前范围与限制

- **整块 API**：`decode` 是完整编码缓冲 → `AudioData`；`encode` 是完整 PCM → `EncodedAudio`。上游 chunked/streaming 编解码器、元数据读取、二进制图片、仅改标签尚未暴露。
- **内存**：解码时输入、V8 中间缓冲与 Java PCM 同时驻留；编码时 PCM、Float32Array 副本、WASM 状态与输出字节同时驻留。大型素材需要相应堆内存并在业务侧分批。
- **采样率**：jaudio 没有独立重采样或混音 API；Opus/WebM 的内部重采样遵循上游，其余格式需要先在 Java 处理 PCM 再指定新采样率。
- **限制值**：GSM 只接受 8000 Hz 单声道；Ogg Vorbis 是 core 中最慢编码器；默认 core 不解码 WebM/MP4，不支持 MP3/AAC 编码。
- **原生库与安全**：Javet 解包依赖可写 `java.io.tmpdir`；V8 Isolate 不是进程级沙箱，高风险不可信媒体建议在服务/进程边界隔离。

## 许可证

jaudio 自己的 Java 与桥接代码采用 [Apache License 2.0](LICENSE)。上游解码器/编码器、`codec-parser`、Javet/V8 及测试素材的许可证不同，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。默认 core 包的 FLAC/Vorbis/Opus 解码路径包含上游打包的 LGPL-3.0-or-later `codec-parser`；可选 full 编码构建还涉及 LAME LGPL-2.0-or-later、FFmpeg AAC LGPL-2.1-or-later 与 Fraunhofer FDK 条款，请按发布场景评估。
