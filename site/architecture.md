---
title: 架构原理
description: jaudio 为什么通过 JNI 内嵌 V8 来复用 @audio/decode，以及构建流水线、TypedArray 数据通道、线程模型与许可证边界。
---

# 架构原理

## 为什么不能直接给 WASM 写一层 JNI

`@audio/decode` 是运行在 JS 宿主中的 ESM 包，不是可直接链接的 native 库：

- 多数声学解码器是编译为 WebAssembly 的 C/C++ 库，例如 mpg123、libFLAC、libopus、libvorbis、libopenmpt、WavPack；
- WAV、AIFF、CAF、QOA、DSD、TTA 以及容器解复用由 JS 实现；
- 格式探测、按需加载、`flush`、mono 去重、样本裁剪和 WASM 内存回收都在上游 JS 中；
- 发布物通常把 WASM 内联到 JS，运行时才调用 `WebAssembly.compile/instantiate`。

只给单个 `.wasm` 写 JNI 会迫使我们重写 JS 胶水与容器逻辑；自己用 C/Rust 重写整套解码器则不再是上游成果，还会引入格式与行为差异。

## 方案比较

| 方案 | 复用上游 | 部署 | 取舍 |
|---|---|---|---|
| 手写各格式 JNI 解码器 | 否 | 每平台原生库 | 工作量、格式覆盖与行为漂移不可接受 |
| **JNI + 内嵌 V8（jaudio）** | **是，原样执行上游 bundle** | 每平台一个 V8 原生库，JVM 进程内 | 通用 jar 约 79 MB；需处理裸 V8 与浏览器/Node 宿主差异 |
| Java 调 Node 子进程 | 是 | 需系统 Node 或随包携带 Node | 进程管理、IPC 序列化和部署更重 |
| GraalJS / Nashorn / Rhino | 不确定 | 纯 JVM 或 Truffle | 完整 WebAssembly JS API 与上游浏览器胶水兼容性不可控 |
| 纯 Java 重写或改用其他 Java 解码库 | 否 | 纯 JVM | 与上游脱节，冷门格式缺少成熟实现 |

[Javet](https://github.com/caoccao/Javet) 6.0.5 在 JVM 内提供 V8 15.9 的 JNI 绑定，包含 `WebAssembly.compile/instantiate`、TypedArray、Promise、BigInt，并为 macOS/Linux/Windows 常见架构发布原生 jar。对“复用上游、Java 直接调用、无需外部 Node”三个目标，它是最平衡的选择。

## 构建流水线

```text
上游 @audio/decode 4.4.0（固定提交）
        │ npm ci + esbuild
        ▼
jaudio-bundle.js  （上游调度 + 格式注册 + 内联 WASM）
        │ 作为 classpath 资源签入 jar
        ▼
JVM ──JNI──▶ Javet V8Runtime ──执行 IIFE──▶ globalThis.__jaudioBridge
                                                   │
byte[] ──Uint8Array──▶ @audio/decode ──Float32Array[]──▶ AudioData
```

`scripts/build-js.mjs` 固定上游 `audiojs/decode` 提交 `58c36d894fb2f59e0d943d61f1b584d2777db7a2`，按上游锁文件安装依赖，从 `audio-decode.js` 删除 core 白名单外的 `reg(...)` 行，再用 esbuild 将桥接入口及动态 import 全部内联为单个 IIFE。`import.meta.url` 被定义为 `file:///jaudio/jaudio-bundle.js` 仅用于满足 Emscripten 路径探测。

## 裸 V8 宿主垫片

Javet V8 模式提供 ECMAScript 与 WebAssembly，但没有 Node 的 `process`/`Buffer`，也不是浏览器。上游大多按浏览器 bundle 构建；原型测试发现多数解码器可直接工作，而 libopenmpt 的 Emscripten 胶水需要补充：

- `globalThis.window = globalThis`：否则环境探测会错误进入 d8 shell 分支并访问未定义的 `os`。
- `performance.now()`：libopenmpt 胶水需要单调时钟。
- `crypto.getRandomValues()`：Emscripten 初始化时使用，当前用 `Math.random` 填充，仅用于非密码学随机需求。

上游预打包代码使用的 `TextDecoder` 已有回退实现。垫片只存在于 JS bundle 入口，Java 调用方无需 Node 或浏览器。

## Java 侧数据通道

1. `JaudioEngine` 构造时创建 `V8Runtime`，执行 bundle，读取 `__jaudioBridge.formats` 保存为该引擎的不可变格式集合。
2. 解码时校验输入并规范化格式提示（去空白、转小写、别名映射）。不在当前构建的显式格式立即抛 `UnsupportedFormatException`。
3. 用 `runtime.createV8ValueTypedArray(Uint8Array, n)` 分配 V8 视图，再 `fromBytes` 一次拷入编码数据；输入与格式经引擎私有的全局中转变量传入。
4. 求值 `__jaudioBridge.decode(...)` 得到 `V8ValuePromise`，在 `isPending()` 时用 `V8AwaitMode.RunOnce` 驱动微任务直到 settle。
5. 桥接函数永远 resolve 为 `{ok:true,value}` 或 `{ok:false,error}`，不把 JS 异常跨 JNI 抛回。Java 根据 `ok` 读取声道或抛出映射后的异常。
6. `value.channels` 是 `Float32Array[]`。Java 逐声道调用 `toFloats()`，校验采样率、声道数、帧数一致且非空，再构造不可变 `AudioData`。
7. 所有 V8 引用在 try-with-resources/finally 中关闭，中转全局变量清为 `undefined`，避免引用表和编码缓冲长期滞留。

### 一个关键的 TypedArray 细节

上游处理 Vorbis、Opus、DSD 等带尾部填充的格式时，会用 `channel.subarray(0, samplesDecoded)` 裁剪有效帧。
Javet 6.0.5 的 `V8ValueTypedArray.toFloats()` 实测会复制整个底层 backing store：例如 Opus 夹具应有 14,400 帧，直接读取却得到 15,048 帧。

桥接层因此在 `collect()` 中对每个声道执行 `new Float32Array(view)`，把有效视图物化为长度精确、偏移为 0 的独立数组。Java 再读取时便与 Node.js 中上游结果完全一致；多一次 JS 拷贝是正确性的必要成本。

## 线程模型与生命周期

- Javet `V8Runtime` 是 isolate 级单线程对象，不能并发重入。`JaudioEngine` 的外部调用全部 `synchronized`，同一实例串行执行且线程安全。
- 静态 `Jaudio` 用 lazy holder 持有进程级引擎，复用首次初始化（本机约 0.4–0.5 秒）与已编译 WASM 缓存；调用同样被该实例串行化。
- 并行单位是引擎：每个 `JaudioEngine` 拥有独立 isolate，可在线程池中各自使用。WASM 模块缓存不跨 isolate 共享。
- `close()` 幂等并释放 runtime，后续调用抛 `IllegalStateException`。桥接不使用后台线程或外部进程，关闭无需取消任务。[并发实测](/performance/concurrency)显示 8 个独立引擎达到 5.39× 加速，共享单引擎保持约 93% 单引擎吞吐且零错误。

## 错误与资源安全

- `UnsupportedFormatException` 表示本构建无解码器；其他无效输入、损坏数据或强制错误解码器抛 `JaudioException`；`NullPointerException` 仅用于违反非空契约。
- JS 层捕获全部同步/异步错误并序列化为纯数据。成员若在解码中失败，上游会自行释放对应解码器；桥接不保存跨调用的解码器状态。
- 每次调用单独加载/释放解码器，失败不会污染引擎。开发期检查在重复解码、错误注入与关闭后未出现 V8 对象未回收警告。
- 压力测试连续完成 11,344 次混合解码、零错误；显式 GC 后 JVM 堆从峰值回落至约 9.1 MiB，详见[压力测试](/performance/stress)与[系统负载](/performance/system-load)。

## 许可证边界

默认 core 白名单避开 GPL 与 LGPL-2.1 系列的 AAC、AC-3、DTS、APE、E-AC-3、WMA 及依赖它们的容器。但上游在 FLAC/Vorbis/Opus 包中预打包了声明为 LGPL-3.0-or-later 的 `codec-parser@2.5.0`，因此默认构建不是纯宽松组合。jaudio 在 jar 内携带完整第三方声明与许可证正文，并在[格式与许可证](/guide/formats)中明确披露；需要完全避免 LGPL 的下游可调整白名单自行构建。

## 当前范围与权衡

- **整文件解码**：当前 API 一次输入完整文件并返回一个 `AudioData`；上游 chunked/流式解码器和标签元数据尚未暴露到 Java。下一步需要设计增量句柄与生命周期，而不是仓促暴露半成品。
- **内存**：编码输入、V8 中间缓冲与 Java PCM 同时驻留；大文件需要相应堆内存。`AudioData` 访问器返回副本以保持不可变，复制成本计入调用。
- **原生库与临时目录**：Javet 释放并加载平台动态库依赖可写 `java.io.tmpdir`；只读根文件系统容器需挂载可写临时目录。
- **非安全边界**：解析不可信媒体仍在 V8 Isolate 中，并非进程级沙箱；高风险场景建议业务侧隔离。
