# jaudio

**简体中文** | [English](README.en.md) | [在线文档](https://bit.uscan.cn/jaudio/) | [English site](https://bit.uscan.cn/jaudio/en/)

**在 JVM 里直接使用 [`@audio/decode`](https://github.com/audiojs/decode) 的 JS/WASM 音频解码能力。**

jaudio 是一个跨平台 Java 库：它通过 [Javet](https://github.com/caoccao/Javet) 的 JNI 绑定，在 JVM
进程内嵌入 V8，运行上游 `@audio/decode 4.4.0` 的编解码器。调用方不需要安装 Node.js，不需要启动子进程，
也不需要手工处理 WASM：输入编码后的字节，得到每声道一个 `float[]` 的 PCM。

> **版本策略：jaudio 的版本号与所封装的上游 `@audio/decode` 版本一致，当前为 `4.4.0`。**
> 这样 `io.github.maxid:jaudio:4.4.0` 可以直接对应到 `@audio/decode@4.4.0`。
>
> Maven 坐标：`io.github.maxid:jaudio:4.4.0`，Java 包：`io.github.maxid.jaudio`，仓库：[maxid/jaudio](https://github.com/maxid/jaudio)。

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.Jaudio;

import java.nio.file.Files;
import java.nio.file.Path;

AudioData audio = Jaudio.decode(Files.readAllBytes(Path.of("song.ogg")));

System.out.printf("%s, %d Hz, %d channels, %d frames (%.2f s)%n",
        audio.format(), audio.sampleRate(), audio.channelCount(),
        audio.frameCount(), audio.durationSeconds());

float[] left = audio.channel(0);              // 单声道副本
float[][] channels = audio.channels();        // 所有声道的深拷贝
float[] interleaved = audio.interleaved();    // 交错排列的副本
```

## 为什么采用“JNI + 内嵌 V8”

上游 `@audio/decode` 本身是 **JS + WASM**，不是可被 JNI 直接链接的 C 库。只包一层 JNI 并不能复用它的成果：
除了 WASM 声学解码器，还有大量 JS 负责格式探测、容器解复用、流式拼接、声道裁剪和错误处理。
要把上游“原样”带给 Java，需要一个能执行 JS 与 WebAssembly 的运行时。jaudio 的选择是：

```text
Java 调用方
    │  AudioData / JaudioEngine
    ▼
jaudio Java API（io.github.maxid.jaudio）
    │  JNI（Javet 6.0.5）
    ▼
进程内 V8 15.9 Isolate
    │  jaudio-bundle.js = @audio/decode 4.4.0 + 解码器 + 内联 WASM
    ▼
Float32Array 声道 ──TypedArray 直接拷贝──▶ Java float[] / AudioData
```

- **不启动 Node**：没有子进程、管道、JSON/base64 或跨进程序列化；解码发生在当前 JVM 进程内。
- **复用上游实现**：解码器、WASM 和格式探测均来自上游固定提交，行为与上游一致；桥接层只做宿主环境垫片、错误收集和结果整理。
- **高效数据交换**：编码字节通过 `Uint8Array` 传入，PCM 通过 `Float32Array` 读回，不经过字符串编码。
- **真正的 Java API**：不可变 `AudioData`、`AutoCloseable` 引擎、明确的 `JaudioException` / `UnsupportedFormatException`。

更完整的方案比较、线程模型和上游兼容性细节见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 双语文档站点与实测性能

文档站点使用 VitePress 构建，源码在 [`site/`](site)，通过 GitHub Actions 部署到 GitHub Pages：

- 中文站点：<https://bit.uscan.cn/jaudio/>
- English site：<https://bit.uscan.cn/jaudio/en/>
- 页面包含快速开始、格式与许可证、架构、构建发布，以及由真实基准结果驱动的**压力测试、并发测试、系统负载**专区。

> **部署地址说明**：`maxid` 账号的 GitHub Pages 用户站（`maxid/maxid.github.io`）绑定了自定义域名 `bit.uscan.cn`，项目站点继承该域名，GitHub API 返回的正式地址为 `https://bit.uscan.cn/jaudio/`。默认地址 `https://maxid.github.io/jaudio/` 会被 GitHub 重定向到该域名下的 `/jaudio/`；建议直接使用上方的 HTTPS 自定义域名链接。若以后解除用户站的自定义域名，需要把站点 `SITE` 常量和文档链接改回 `maxid.github.io/jaudio/`。

2026-12-19 在 Apple M1 Max（10 逻辑核 / 64 GiB，共享开发机）上的实测摘要：

| 指标 | 实测值 |
|---|---:|
| 16 种格式逐项持续压力 | 最高 WAV 5,267.7 decodes/s；GSM 实时倍速 3,306.8× |
| 15 秒混合负载 | 11,344 次解码，756.14 decodes/s，449.0× 实时，0 错误 |
| 混合负载延迟 | p50 1.041 ms · p95 3.616 ms · p99 3.938 ms |
| 8 个独立引擎并行 FLAC | 8,153.13 decodes/s，5.39× 加速，效率 67.4%，0 错误 |
| 8 线程共享同一引擎 | 1,402.30 decodes/s，约为单引擎的 92.7%，0 错误 |
| 压力期间主机负载 | 平均 1 分钟负载 13.64（起始约 15.93）；主机 CPU 均值 35.1%，JVM 进程均值 10.6% |
| JVM 堆（显式 GC 后） | 约 9.1 MiB，低于压测前的 15.9 MiB |

原始数据、测试夹具与可复现的基准程序保存在 [`benchmarks/`](benchmarks)，站点通过 Vue 组件直接读取结果 JSON。完整方法、系统负载与限制说明见站点性能专区。

## 平台与运行时

| 项目 | 支持范围 |
|---|---|
| 操作系统 / CPU | macOS arm64、macOS x86_64、Linux x86_64、Linux arm64、Windows x86_64 |
| Java | JDK 11 及以上（产物以 `--release 11` 编译；已实测见下方“验证”章节） |
| 解码运行时 | Javet 6.0.5 内嵌 V8 15.9，随 Maven 依赖或 `-all.jar` 提供，无需系统 Node.js |
| 原生库加载 | Javet 会把匹配当前平台的 V8 动态库释放到 JVM 临时目录，`java.io.tmpdir` 必须可写 |

> Javet 6.0.5 没有 Windows arm64 的 V8 桌面原生包；Windows 仅 x86_64 在支持列表内。

## 快速开始

### 方式 A：单个通用 jar（最省事）

仓库已把 **五个平台**的原生库和上游 JS/WASM 全部打进 `jaudio-4.4.0-all.jar`（约 79 MB）。
把它放进 classpath 就能运行，不需要 Maven 解析其他依赖：

```bash
mvn package -DskipTests
javac -cp target/jaudio-4.4.0-all.jar App.java
java  -cp target/jaudio-4.4.0-all.jar:. App
```

Windows 下 classpath 分隔符是 `;`。`jaudio-4.4.0-all.jar` 也可直接作为模块路径/IDE 的单个库引用。

### 方式 B：Maven 依赖

`jaudio` 尚未发布到 Maven Central。可以下载 [GitHub Releases](https://github.com/maxid/jaudio/releases) 中的产物，或先在仓库根目录安装到本地 Maven 仓库：

```bash
mvn install
```

然后在业务项目中声明：

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.4.0</version>
</dependency>
```

普通 `jaudio-4.4.0.jar`（约 1.1 MB）只包含 Java 类、JS bundle 与许可证材料；Javet 与五个平台的原生 jar 会通过
Maven 依赖自动解析。发布到私有/公共仓库时沿用标准 Maven 发布流程即可。

### 最小完整示例

```java
import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.Jaudio;
import io.github.maxid.jaudio.JaudioEngine;
import io.github.maxid.jaudio.UnsupportedFormatException;

import java.nio.file.Path;
import java.util.Optional;

public class App {
    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]);

        // 1. 自动探测格式并整文件解码
        AudioData audio = Jaudio.decode(input);
        System.out.println(audio);

        // 2. 只看格式签名，不解码 PCM
        Optional<String> label = Jaudio.detect(java.nio.file.Files.readAllBytes(input));
        System.out.println("detected format: " + label.orElse("unknown"));

        // 3. 原始 GSM 帧没有文件头，需要显式指定格式
        byte[] rawGsm = java.nio.file.Files.readAllBytes(Path.of("raw-gsm.bin"));
        AudioData speech = Jaudio.decode(rawGsm, "gsm");
        float[] pcm = speech.channel(0);

        // 4. 需要显式释放原生资源或做并行解码时，使用独立引擎
        try (JaudioEngine engine = Jaudio.newEngine()) {
            AudioData first = engine.decode(java.nio.file.Files.readAllBytes(input), "ogg");
            System.out.println(first.sampleRate() + " Hz");
        }

        try {
            Jaudio.decode(new byte[]{1, 2, 3}, "aac");
        } catch (UnsupportedFormatException e) {
            System.out.println("该格式不在当前构建中: " + e.getMessage());
        }
    }
}
```

## 默认支持的核心格式

默认 core 包注册 **19 个规范格式名**：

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

格式提示不区分大小写并忽略首尾空白；`Jaudio.supportedFormats()` 返回当前构建真正注册的规范集合。

**默认包不包含**：AAC、ALAC、M4A、MP4/MOV/MKV/WebM/AVI 容器、AC-3、DTS、E-AC-3、APE、WMA。
上游对这些包的许可证以 GPL-2.0、GPL-2.0-or-later、LGPL-2.1-or-later 为主，或（容器包）依赖这些解码器。
此外，上游把 `codec-parser`（LGPL-3.0-or-later）打包进了 FLAC/Vorbis/Opus 三个包，因此 **core 包并非纯宽松许可证组合**。
完整清单、正文与合规提示见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

### 可选：本地构建完整 bundle

如果项目本身可以接受 GPL/LGPL，可在本地生成包含上游全部编解码器的 bundle，再打包：

```bash
node scripts/build-js.mjs --full --out src/main/resources/io/github/maxid/jaudio/jaudio-bundle.js
mvn -DskipTests package
# 恢复仓库默认 core bundle：
node scripts/build-js.mjs && mvn -DskipTests package
```

完整 bundle 实测可解码 AAC/M4A、ALAC、AC-3、DTS、E-AC-3、APE、WMA、MP4/MOV 视频的音频轨、WebM/MKV、AVI；
`Jaudio.supportedFormats()` 在完整构建中返回 31 个规范格式名。
这是本地可选构建，默认交付物不包含这些 GPL/LGPL 解码器；分发完整构建前请自行履行上游许可证义务。

## API 速览

所有类位于 `io.github.maxid.jaudio`：

| API | 作用 |
|---|---|
| `Jaudio.decode(byte[])` / `Jaudio.decode(Path)` / `Jaudio.decode(InputStream)` | 自动探测格式，整文件解码为 `AudioData` |
| `Jaudio.decode(..., String format)` | 用指定格式（或别名）解码完整文件，适用于无签名的 GSM 或需要强制解码器时 |
| `Jaudio.detect(byte[])` | 仅探测格式标签，返回 `Optional<String>` |
| `Jaudio.supportedFormats()` | 当前构建注册的规范格式名（不可变、按字母排序） |
| `Jaudio.newEngine()` | 新建独立 `JaudioEngine`，可显式关闭或并行使用 |
| `new JaudioEngine()` | 与静态门面等价，但生命周期由调用方管理；`AutoCloseable` |
| `AudioData.sampleRate()` / `channelCount()` / `frameCount()` / `durationSeconds()` | 音频基本属性 |
| `AudioData.format()` | 上游探测到的格式标签（如 `oga`、`wv`）或请求的规范格式 |
| `AudioData.channel(int)` | 返回一个声道的 `float[]` 副本 |
| `AudioData.channels()` | 返回 `float[][]` 深拷贝 |
| `AudioData.interleaved()` | 返回按帧交错的 `float[]` 副本 |

几点语义约定：

- **输入**：`byte[]`、`Path`、`InputStream` 都按完整文件一次解码。`InputStream` 会读到 EOF，但不会关闭调用方的流；`Path`/`InputStream` 相关重载声明 `throws IOException`。
- **输出**：32-bit float PCM，每声道连续存放，正常满幅源在 `[-1.0, 1.0]`；声道顺序沿用上游（环绕声为 WAV 顺序）。DSD 滤波等场景可能短暂超过 1.0。
- **不可变**：`AudioData` 内部不暴露数组，所有访问器都返回副本，修改副本不会影响对象或其他调用方。
- **格式提示**：`null` 或空白等同自动探测。显式格式在本构建不可用时立即抛 `UnsupportedFormatException`；自动探测发现上游认识但本构建没有解码器时（如 M4A）也映射为该异常。
- **解码错误**：空输入、未知签名、截断/损坏数据、强制错误解码器等抛 `JaudioException`；输入为 `null` 按 Java 惯例抛 `NullPointerException`。
- **错误恢复**：上游某些解码器以异常结束；桥接层把错误整理为结果对象并始终回收 V8 引用，单次失败不会破坏引擎，可继续解码。

### 线程安全与资源生命周期

- `JaudioEngine` 可安全地被多线程共享：同一实例上的调用由监视器串行化。需要真正的并行吞吐时创建多个 `JaudioEngine` / `Jaudio.newEngine()`，每个引擎拥有独立 V8 Isolate 和 WASM 缓存。
- `Jaudio` 静态门面的默认引擎随类加载器存活，在整个进程生命周期内复用首次初始化的开销（本机约 0.4–0.5 s）与已编译 WASM 缓存。需要确定性释放资源时，请自行 `try (JaudioEngine engine = ...)`。
- `close()` 幂等，释放 V8 Isolate；关闭后的调用抛 `IllegalStateException`。关闭一个引擎不影响其他引擎或静态门面。

## 构建与重新生成 JS bundle

```bash
mvn test          # 编译并运行 30 个集成测试
mvn package       # 生成普通 jar 与五平台通用 -all.jar
```

构建 Java 产物只需要 **JDK 11+ 与 Maven 3.8+**。仓库已签入生成好的 core bundle，所以平时不需要 Node.js。

构建双语文档站点与运行基准：

```bash
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs

cd site
npm ci
npm run build     # 输出 site/.vitepress/dist，base 为 /jaudio/
```

GitHub Pages 部署由 [.github/workflows/pages.yml](.github/workflows/pages.yml) 在推送到 `main` 时自动执行；仓库 Pages 已启用且来源为 **GitHub Actions**（迁移或重建仓库时需在 Settings → Pages 重新启用）。主 CI 工作流会构建站点并校验 bundle 与版本一致性。

需要从上游重新生成时：

```bash
node scripts/build-js.mjs
```

脚本需要 Git、Node.js 18+、npm 及首次运行的网络；它会获取固定提交
`audiojs/decode@58c36d894fb2f59e0d943d61f1b584d2777db7a2`，按上游 `package-lock.json` 执行 `npm ci`，
并按白名单只注册 core 格式。桥接入口在 [scripts/js/bridge-entry.js](scripts/js/bridge-entry.js)。
`node scripts/check-version.mjs` 会校验 Maven 项目版本、构建脚本中的上游版本与桥接版本三者一致；
升级上游时应同时更新这三处与 README 中的产物示例。

项目结构：

```text
src/main/java/io/github/maxid/jaudio/     Java API（Jaudio、JaudioEngine、AudioData、异常）
src/main/resources/.../jaudio-bundle.js   生成的上游 JS/WASM 单包（已签入）
scripts/build-js.mjs                可复现的 bundle 构建脚本
scripts/js/bridge-entry.js          Java↔JS 桥接入口与裸 V8 宿主垫片
src/test/java/...                   集成测试（真实格式夹具、错误、并发、生命周期）
src/test/resources/fixtures/        小型测试音频及来源说明
benchmarks/                         压力/并发/系统负载基准程序与实测 JSON、同步脚本
site/                               VitePress 中英文站点（内容、组件、主题、数据快照）
examples/Smoke.java                 独立通用 jar 冒烟示例
licenses/                           第三方许可证正文
docs/ARCHITECTURE.md                架构、备选方案与实现细节
```

## 验证

当前环境实际执行并通过：

- `mvn clean verify`：30 个测试全部通过。20 个真实夹具解码用例覆盖 19 个 core 格式标签中的 18 个
  （`it` 用上游 MPTM 夹具加 `it` 提示验证；`s3m` 上游夹具会渲染 600 秒、产生 28,800,000 帧，未纳入快速测试，
  但已用通用 jar 单独实测成功解码该夹具）。测试还包括 WAV PCM 逐采样比对、FLAC/AIFF/CAF 与 WAV 无损位级一致、
  别名、签名探测、M4A 明确拒绝、损坏输入、流/路径重载、不可变性、并发与关闭行为。
- 与上游 `@audio/decode 4.4.0` 在 Node.js 24 上的基准对照：采样率、声道数、帧数与各声道 RMS 一致。
  对照过程中发现并修复了 Javet 对 `Float32Array.subarray` 读取范围的问题（见架构文档）。
- 仅用 `target/jaudio-4.4.0-all.jar` 的独立 `javac`/`java` 冒烟测试（`examples/Smoke.java`）。
- 把普通 jar 安装到临时本地 Maven 仓库后，用一个**只声明** `io.github.maxid:jaudio:4.4.0` 的外部消费者项目编译并运行成功，五个平台原生依赖均被自动解析。
- 本地 JDK 17（Tencent Kona）与 JDK 11（Corretto 11.0.28）均实际运行通用 jar 成功。
- 实际运行平台：

  | 平台 | 验证方式 | 结果 |
  |---|---|---|
  | macOS arm64 | 当前机器 JDK 17 + JDK 11，直接运行通用 jar | 通过 |
  | macOS x86_64 | Rosetta + Temurin 17 x86_64 JRE，运行通用 jar（含 WAV/MP3/FLAC/Vorbis/Opus/AIFF/CAF/QOA/DSF/DFF/GSM/WavPack/TTA/MPC/MOD/MPTM） | 通过 |
  | Linux arm64 | Docker `eclipse-temurin:17-jre`（linux/arm64），运行通用 jar，多格式 | 通过 |
  | Linux x86_64 | Docker `--platform linux/amd64`（OrbStack 模拟），运行通用 jar，多格式 | 通过 |
  | Windows x86_64 | GitHub Actions `windows-latest` runner 实际运行 `mvn verify` 与独立通用 jar 冒烟测试 | 通过 |

  [CI 工作流](.github/workflows/ci.yml) 配置了 Linux x64/arm64、macOS arm64/x64、Windows x64 的
  Temurin 11 测试矩阵、bundle 可复现性、版本一致性与 VitePress 站点构建检查。推送到 `main` 后，
  `CI` 的 7 个 job（五个平台 + bundle 可复现性 + 双语站点构建）全部通过，[Pages 工作流](.github/workflows/pages.yml)
  也构建并部署成功；已通过 HTTPS 访问线上中英文首页、压力测试和并发测试页面确认内容与资源加载正常。
- 可选完整构建也实际执行过：临时生成 full bundle 后打包，用真实 Java API 解码了 M4A、AAC、ALAC、AC-3、DTS、
  APE、WMA、E-AC-3、MP4（AAC）、WebM（Opus）、AVI（MP3）以及普通 WAV，共 12 个额外/回归夹具全部成功；
  随后恢复了默认 core bundle 并重新执行最终测试。
- 真实基准测试完整执行：压力测试 16 种格式各 2 秒 + 15 秒混合负载（11,344 次解码、0 错误）；并发测试 1/2/4/8 个独立引擎各 3 轮 + 8 线程共享单引擎 2,048 次调用（0 错误），并采集 250 ms 间隔的主机/JVM CPU、负载与堆指标。数据见 `benchmarks/results/`。
- VitePress 生产构建成功（中英文共 18 个内容页面），使用 Chromium 对中英文首页、性能页面、指南与移动端布局做截图与交互控制台检查，未发现控制台错误或资源加载失败。
- GitHub 仓库已推送 `main` 且标签 `v4.4.0` 指向通过验证的最新提交；GitHub Pages 已启用（Source: GitHub Actions）并完成部署，线上资源通过 HTTPS 校验。

## 当前范围与限制

- **整文件解码**：当前公开 API 是“一次输入完整文件 → 一个 `AudioData`”。上游的增量/流式 chunk 解码器、`decode.stream`、元数据标签读取与图片解析尚未暴露到 Java API。
- **只解码**：不包含编码、重采样、混音或 WAV 写出。
- **内存模型**：输入、V8 中的中间缓冲以及每个声道的 Java `float[]` 同时驻留内存；大文件需要相应 JVM/V8 内存。完整音频以单次结果返回，避免跨调用共享可变解码器状态。
- **原生库与临时目录**：依赖 Javet 的运行时解包，不能在没有可写临时目录的受限容器中直接运行；若使用 JDK 24+ 且出现 native access 警告，可按对应 JDK 文档为未命名模块启用 native access。
- **非安全边界**：解码器在 V8 Isolate 中运行并解析不可信字节，但这不是进程级沙箱；对高风险不可信媒体建议在业务侧隔离进程。

## 许可证

jaudio 自己的 Java 与桥接代码采用 [Apache License 2.0](LICENSE)。上游解码器、`codec-parser`、Javet/V8 及测试素材的许可证不同，
详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。特别是默认 core 包的 FLAC/Vorbis/Opus 路径已包含上游打包的
LGPL-3.0-or-later `codec-parser`，请按你的发布场景评估。
