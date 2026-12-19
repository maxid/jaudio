---
title: 架构原理
description: jaudio 为什么通过 JNI 内嵌 V8 同时复用 @audio/decode 与 @audio/encode，以及双 bundle 流水线、TypedArray/PCM 数据通道、宿主垫片、线程模型与许可证边界。
---

# 架构原理

jaudio 把两个 JS/WASM 上游封装进同一个 JVM 进程：`@audio/decode 4.4.0` 负责压缩音频 → PCM，`@audio/encode 1.13.0` 负责 PCM → 压缩音频。jaudio 4.5.0 中的两条路径共享同一个 Javet V8 Isolate、引擎锁与生命周期。

## 为什么不能直接给 WASM 写一层 JNI

上游包不是可直接链接的 native 库，而是运行在 JS 宿主里的 ESM：

- **解码**：mpg123、libFLAC、libopus、libvorbis、libopenmpt、WavPack 等编译为 WASM；WAV、AIFF、CAF、QOA、DSD、TTA 与容器解复用是 JS；格式探测、按需加载、flush、mono 去重、样本裁剪和内存回收也都在 JS 中。
- **编码**：LAME/libFLAC/libopus/libvorbis/WavPack 等算法在 WASM 中，WAV/AIFF/CAF/QOA/ALAC/MP4/WebM 封装、Opus resampler、标签与 cue 写入是 JS 或 JS+WASM 组合。
- 发布物把 WASM 内联在 JS 中，运行时调用 `WebAssembly.compile/instantiate`。

只包一个 `.wasm` 就要重写整层 JS 胶水与容器逻辑；自己用 C/Rust 重写会失去上游兼容性并造成行为漂移。

## 方案比较

| 方案 | 复用上游 | 部署 | 取舍 |
|---|---|---|---|
| 手写各格式 JNI 编解码器 | 否 | 每平台原生库 | 工作量、格式覆盖与行为漂移不可接受 |
| **JNI + 内嵌 V8（jaudio）** | **是，原样执行两个上游 bundle** | 每平台一个 V8 原生库，JVM 进程内 | 通用 jar 约 80 MB；需补齐裸 V8 宿主对象 |
| Java 调 Node 子进程 | 是 | 需系统 Node 或随包携带 Node | 进程管理、IPC 序列化、部署和内存更重 |
| GraalJS / Nashorn / Rhino | 不确定 | 纯 JVM 或 Truffle | 完整 WebAssembly JS API 与浏览器胶水兼容性不可控 |
| 纯 Java 重写或换解码/编码库 | 否 | 纯 JVM | 与上游脱节，冷门格式缺少成熟实现且难以同时覆盖两端 |

[Javet](https://github.com/caoccao/Javet) 6.0.5 在 JVM 内提供 V8 15.9 的 JNI 绑定，支持 WebAssembly、TypedArray、Promise、BigInt，并为 macOS/Linux/Windows 常见架构发布原生 jar。对“复用上游、Java 直接调用、零外部 Node”三个目标，它是最平衡的选择。

## 双 bundle 流水线

```text
@audio/decode 4.4.0 ──esbuild──▶ jaudio-bundle.js ──▶ __jaudioBridge
                                                         │
encoded bytes ──Uint8Array──▶ V8 decode ──Float32Array[]──▶ AudioData (PCM)
                                                               │
                                            AudioData / float[][] PCM
                                                               │
@audio/encode 1.13.0 ──esbuild──▶ jaudio-encode-bundle.js ──▶ __jaudioEncodeBridge
                                                               │
                              Float32Array[] ──▶ V8 encode ──Uint8Array──▶ EncodedAudio
```

两个 bundle 都是签入 jar 的 classpath 资源，由 `JaudioEngine` 在初始化时载入同一 V8 Isolate。`scripts/build-js.mjs` 的工作：

1. 固定 `audiojs/decode@58c36d894fb2f59e0d943d61f1b584d2777db7a2` 与 `audiojs/encode@ec691796d760d1f5481d0a7499ff42b75c3e7fc0`，分别按上游锁文件执行 `npm ci`。
2. 对解码 `audio-decode.js` 保留 core 白名单的 19 个 `reg(...)`；对编码 `audio-encode.js` 保留 10 个白名单注册，并移除未纳入格式的 `META_WRITERS` 以及 `m4a`/`mp4`/ALAC 注册块。
3. 分别以 esbuild 打成单个 IIFE；`import.meta.url` 定义为虚拟 `file:///jaudio/…bundle.js` 仅用于满足 Emscripten 路径探测。动态 import 全部内联。
4. 写入 `jaudio-bundle.js`（core 3.16 MB，含 LGPL `codec-parser`）与 `jaudio-encode-bundle.js`（core 1.45 MB），并记录 SHA-256。`--full` 保留全部注册，`--out-dir`/`--target` 可输出到别处或只构建一侧。

## 裸 V8 宿主垫片

Javet V8 模式提供 ECMAScript 与 WebAssembly，但既没有 Node 的 `process`/`Buffer`/`TextEncoder`，也不是浏览器。桥接入口只安装上游所需的轻量对象，不提供文件、网络或 DOM 操作：

- **解码侧**：`window` 指向 `globalThis`，避免 libopenmpt 的 Emscripten 探测误入 d8 shell 分支访问不存在的 `os`；补充 `performance.now()` 与 `crypto.getRandomValues()`（仅 `Math.random` 填充，用于非密码学用途）。
- **编码侧**：补充 `TextEncoder`/`TextDecoder` UTF-8 实现给标签和评论；`atob`/`btoa`；`document = { currentScript: null, title: '' }` 供 libFLAC 的 Emscripten 探测；最小 `Buffer`（`from` base64/UTF-8、`alloc`、`concat`、`isBuffer`）供 wasm-media-encoders 的 Ogg Vorbis 加载器解码内联 data URI。
- 两个 bundle 在同一 Isolate 中通过 `typeof … === 'undefined'` 守卫共存，重复安装无害。所有 WASM 均为内联二进制，不从磁盘或网络取文件。

## Java 侧数据通道

### 解码

1. 校验引擎开启、输入非空与可选格式提示，规范化别名/大小写。
2. `createV8ValueTypedArray(Uint8Array, n)` + `fromBytes` 拷入编码数据，经私有全局变量及格式提示求值 `__jaudioBridge.decode(...)`。
3. `V8ValuePromise` 在 `RunOnce` 微任务推进下 settle；桥接永远 resolve 为 `{ok,value}` 或 `{ok,error}`，不跨 JNI 抛 JS 异常。
4. `value.channels` 是 `Float32Array[]`；Java 逐声道 `toFloats()` 复制，校验采样率、声道数、等长非空帧数后构造不可变 `AudioData`。
5. 所有 V8 引用在 finally 中关闭，中转全局变量清为 `undefined`。

### 编码

1. 校验 planar `float[][]`（至少一个声道、每声道非空且等长）与正 `sampleRate`；`AudioData` 重载直接读其采样率与内部声道视图，不修改 PCM。
2. `EncodeOptions` 由不可变 builder 生成；Java 把选项安全序列化为 JSON（`sampleRate` 自动加入），涵盖标签、位深、压缩、码率、markers/regions 等。
3. Java 为每个声道创建 `Float32Array(frames)`，`fromFloats` 写入 V8；装入 `V8ValueArray` 后经私有全局变量调用 `__jaudioEncodeBridge.encode(format, channels, optionsJson)`。
4. JS 等 `await encode[format](channels, options)` 完成后执行 `new Uint8Array(output)`，把结果复制成精确长度、偏移为 0、与 WASM 内存脱离的数组；返回 `{ok, value, format, mimeType}`。
5. Java 用 `toBytes()` 读回，非空校验后构造不可变 `EncodedAudio`，包含规范格式名、MIME 和字节副本。所有 V8 引用与全局变量同样在 finally 中清理。

### 两个 TypedArray 细节

- **读取 Float32Array**：上游用 `subarray(0, samplesDecoded)` 裁剪 Vorbis/Opus/DSD 尾填充；Javet 6.0.5 的 `toFloats()` 会复制整个 backing store（Opus 夹具读到 15,048 帧而有效帧为 14,400）。桥接在 `collect()` 中用 `new Float32Array(view)` 物化有效视图，Java 结果与 Node 完全一致。
- **写回 Uint8Array**：编码输出在 Node/浏览器中可能是 WASM 堆视图；桥接先 `new Uint8Array(output)` 复制脱离，Java 再用 `toBytes()` 读精确长度，避免视图偏移或内存复用造成截断。

## 线程模型与生命周期

- Javet `V8Runtime` 是 isolate 级单线程对象。`JaudioEngine` 的外部方法全部 `synchronized`，编解码调用共享同一监视器，天然串行且线程安全。
- 静态 `Jaudio` 用 lazy holder 持有进程级引擎，复用初始化与 WASM 缓存；首次调用约 0.4–0.5 秒。
- 并行单位是引擎：每个 `JaudioEngine` 独立创建 isolate 并各自加载两个 bundle；WASM 模块缓存不跨 isolate 共享。
- `close()` 幂等并释放 runtime；之后 `encode`、`decode`、`detect` 等均抛 `IllegalStateException`。桥接没有后台线程或子进程，无需取消任务。
- [并发实测](/performance/concurrency)：8 个独立引擎 FLAC 解码 8,681.54 decodes/s（5.19×）、FLAC 编码 4,343.10 encodes/s（5.85×）；共享单引擎 8 线程分别保持约 94% 与 98% 的单引擎吞吐且零错误。共享引擎上的 27 ms Ogg Vorbis 编码会阻塞同引擎其他调用者，因此重编码批处理应使用引擎池。

## 错误与资源安全

- `UnsupportedFormatException` 表示本构建缺少所请求的解码器或编码器；Java 侧非法结构/选项抛 `IllegalArgumentException`，`null` 契约抛 `NullPointerException`；上游编码/解码器拒绝的输入抛 `JaudioException`（桥接错误纯数据回传）。
- 每次调用独立加载/释放对应解码器/编码器，错误不污染引擎；42 个集成测试覆盖往返解码、标签、位深、别名、错误恢复、不可变性与并发，错误后仍可继续编解码。
- 压力测试：解码 11,570 次混合调用零错误；编码 3,396 次混合调用零错误。显式 GC 后 JVM 堆分别回落至约 9.1 MiB 与 9.0 MiB，未观察到持续增长；V8/WASM 原生内存不计入该指标。
- 编码器输出均为完整字节值对象；Java `byte[]` 在实例化时由调用方或引擎独占，`EncodedAudio.bytes()` 返回副本。

## 许可证边界

- 默认**解码** core 避开 GPL/LGPL-2.1 解码器与依赖容器，但上游 FLAC/Vorbis/Opus 包预打包了 **LGPL-3.0-or-later** 的 `codec-parser@2.5.0`，故整体默认包不是纯宽松组合。
- 默认**编码** core 避开 LAME（LGPL-2.0-or-later）、FFmpeg AAC（LGPL-2.1-or-later）、可选 FDK-AAC（不授予专利许可）及依赖它们的 M4A/MP4/ALAC；仅含 MIT/BSD/Apache/TU-Berlin 声明的编码包。整个 jar 的许可证仍须结合解码侧 LGPL 组件评估。
- jar 内 `META-INF/THIRD_PARTY_NOTICES.md` 与 `META-INF/licenses/` 携带完整声明与正文；`--full` 生成的完整 bundle 含 GPL/LGPL/FDK，属本地可选构建，不应作为默认产物分发。

## 当前范围与权衡

- **整块 API**：`decode` 完整编码文件 → `AudioData`；`encode` 完整 PCM → `EncodedAudio`。上游流式/chunk 编解码器、标签读取、二进制图片与 only-tag rewrite 尚未暴露。
- **内存**：编码一侧输入 PCM、V8 中的 `Float32Array` 副本、WASM 编码器状态与输出字节同时驻留；0.30 秒 48 kHz 立体声夹具约 115 KiB PCM，但长母带需按帧数预留内存。
- **重采样**：没有独立重采样/混音 API；`sampleRate` 描述输入。Opus/WebM 的重采样由上游编码器内部完成，其他格式需先用 Java 处理 PCM 再指定新速率。
- **原生库与临时目录**：Javet 解包动态库需要可写 `java.io.tmpdir`。
- **非安全边界**：不可信媒体在 V8 Isolate 中解析，不是操作系统级沙箱；高风险输入应在进程/服务边界隔离。
