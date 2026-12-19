# jaudio 架构与设计记录

版本号策略：jaudio 的 Maven 版本与所封装的上游 `@audio/decode` 版本保持一致（当前 `4.4.0`）。
`scripts/check-version.mjs` 在 CI 中校验 `pom.xml`、`scripts/build-js.mjs` 的 `UPSTREAM_VERSION`
和桥接入口的版本字面量，避免生成了新 bundle 却忘记升级 Java 产物版本。

项目主页：<https://github.com/maxid/jaudio>；中英文 VitePress 站点：<https://maxid.github.io/jaudio/>。
仓库坐标已迁移为 `io.github.maxid:jaudio:4.4.0` 与 Java 包 `io.github.maxid.jaudio`。
站点性能专区的压力、并发与系统负载数字来自 `benchmarks/` 实际运行结果，基准复现说明见 `benchmarks/README.md`。

## 1. 问题：为什么不能“直接写一个 JNI 包一层”

`@audio/decode` 是运行在 JS 宿主里的 ESM 包，不是 native library：

- 约十余种解码器是编译为 WebAssembly 的 C/C++ 库（mpg123、libFLAC、libopus、libvorbis、libopenmpt、WavPack 等）；
- WAV、AIFF、CAF、QOA、ALAC、DSD、TTA 以及 MP4/WebM/AVI 解复用是 JS；
- 每种格式的加载与拼接、mono 声道去重、flush、样本裁剪、WASM 内存回收，都在上游 JS 代码里完成；
- 打包发布物把 WASM 以编码字符串或内联数据的形式放进 JS，由 `WebAssembly.compile/instantiate` 在运行时编译。

如果只把某个 `.wasm` 用 JNI 暴露给 Java，就必须重写对应的 JS 胶水、容器解析和输出归一化；若自己重写解码器，得到的就不再是上游成果，还会出现解码差异与维护漂移。

## 2. 备选方案比较

| 方案 | 能否复用上游 | 部署形态 | 主要问题 |
|---|---|---|---|
| 手写各格式 JNI 解码器 | 否，基本重写 | 每平台原生库 | 工作量、格式覆盖、行为与上游不一致 |
| JNI + 嵌入 JS 引擎（选用） | 是，原样执行上游 bundle | 每平台一个 V8 原生库，JVM 进程内 | 产物较大（`-all.jar` 约 79 MB）；引擎初始化成本；需处理裸 V8 与浏览器/Node 的宿主差异 |
| Java 调 Node 子进程（JSON/stdio 或本地 socket） | 是 | 需要系统 Node 或随包携带每平台 Node 可执行文件 | 进程/管道管理、跨进程序列化、部署更重；奔溃隔离好但集成复杂度高 |
| GraalJS / Nashorn / Rhino | 取决于引擎 | 纯 JVM 或 Truffle | 对完整 WebAssembly JS API、动态 import 与浏览器/Node 胶水的兼容性不可控；GraalJS 需要特定运行时依赖且不提供上游所需的通用 WebAssembly API |
| 纯 Java 重写或换成其他 Java 解码库 | 否 | 纯 JVM | 与上游脱节；多种冷门格式无成熟纯 Java 实现 |

Javet 提供可直接放进 JVM 的 V8 15.9（含 `WebAssembly.compile/instantiate`、TypedArray、Promise、BigInt 等），Apache-2.0 许可，并为 macOS/Linux/Windows 的常见架构分别发布原生 jar。对“复用上游成果、Java 直接调用、无需外部 Node”这三个目标，它是最平衡的方案。

## 3. 构建流水线

```text
上游音频包（npm） ──esbuild──▶ jaudio-bundle.js ──▶ jar 资源
                                                   │
JVM ──JNI──▶ Javet V8Runtime ──执行 IIFE──▶ __jaudioBridge
                                                   │
byte[] ──Uint8Array──▶ @audio/decode ──Float32Array[]──▶ AudioData
```

1. `scripts/build-js.mjs` 固定上游 `audiojs/decode` 提交 `58c36d894fb2f59e0d943d61f1b584d2777db7a2`（版本 4.4.0），执行 `npm ci` 安装锁定的依赖与 esbuild。
2. 脚本读取上游 `audio-decode.js`。core 模式删除白名单以外的 `reg(...)` 注册行；`--full` 保留全部注册。
3. esbuild 把入口 `scripts/js/bridge-entry.js` 及其所有动态 import 打成单个 IIFE，动态模块内联，WASM 以字符串嵌入，无外部文件请求。`import.meta.url` 被定义为 `file:///jaudio/jaudio-bundle.js`，仅用于满足 Emscripten 的路径探测，不读取真实文件。
4. 产物加上来源与模式头注释，写入 `src/main/resources/io/github/maxid/jaudio/jaudio-bundle.js`。core 产物约 3.16 MB。
5. Maven 把 bundle 与许可证材料打进 jar。普通 jar 通过 POM 引入 Javet 和五个平台原生包；`maven-shade-plugin` 另生成附加 classifier `all` 的通用单文件 jar。

### 裸 V8 宿主垫片

Javet 的 V8 模式提供 ECMAScript 内建对象和 WebAssembly，但没有 Node 的 `process`/`Buffer`，也不是浏览器。
上游各解码包大多按浏览器 bundle 构建，原型测试表明多数格式在裸 V8 中可直接工作；libopenmpt 的 Emscripten 胶水暴露了两个差异：

- 它通过 `globalThis.window`、`WorkerGlobalScope`、`process.versions.node` 判断环境。三者都缺失时会落入 d8 shell 分支，访问未定义的 `os`。
  bundle 按浏览器环境补上 `window = globalThis`，并补 `performance.now()` 与 `crypto.getRandomValues()`（后者仅用 `Math.random` 填充，非密码学用途），使 libopenmpt 初始化成功。实测 MOD/XM/MPTM（含 `it` 提示）可解码。
- 预打包的浏览器代码有时直接使用 `TextDecoder`，上游构建时已注入回退实现，无需额外宿主对象。

这些垫片只存在于 JS bundle 入口；Java 调用方看不到，也不依赖系统 Node 或浏览器。

## 4. Java 侧实现

### 初始化

`JaudioEngine` 构造时执行一次：

1. `V8Host.getV8Instance().createV8Runtime()`，经 JNI 加载匹配平台的 V8 动态库；
2. 设置静默 logger 与空操作 Promise rejection callback，避免上游内部模块加载产生的短命 rejected promise 污染日志；
3. 以脚本执行整个 bundle，实例化 `globalThis.__jaudioBridge`（暴露 `version`、`formats`、`decode`、`detect`）；
4. 读取 `__jaudioBridge.formats` 并保存为该引擎的不可变集合。

构造失败时关闭已创建的 runtime，并将 `JavetException` / `LinkageError` 包装成带平台信息的 `JaudioException`。

### 解码一次调用

1. 校验引擎未关闭、输入非空，规范化格式提示（去空白、转小写、别名映射）；若本构建不支持该规范格式则直接抛 `UnsupportedFormatException`。
2. 用 `runtime.createV8ValueTypedArray(Uint8Array, n)` 创建 V8 TypedArray，`fromBytes` 一次拷入编码数据；把它和格式提示放进 runtime 私有的全局中转变量（同引擎方法同步，不存在并发覆盖）。
3. 求值 `__jaudioBridge.decode(__jaudio_input, __jaudio_format)` 获取 `V8ValuePromise`，在 `isPending()` 时用 `V8AwaitMode.RunOnce` 驱动微任务，直到 fulfilled。
4. JS 桥接函数永远 resolve 为 `{ok:true,value}` 或 `{ok:false,error:{name,message,stack}}`，Java 根据 `ok` 分支读取结果或抛异常。这样错误路径无需依赖跨 JNI 的异常栈转换，也不会出现未处理拒绝。
5. `value` 中包含 `channels: Float32Array[]`、`sampleRate`、`format`。Java 依次用 `toFloats()` 复制每个声道，校验采样率、声道数、帧数一致且非空，构造 `AudioData`。
6. 所有 `V8ValueReference` 子类（TypedArray、ArrayBuffer、Array、Object、Promise）均在 try-with-resources/finally 中关闭；中转全局变量在 finally 中清为 `undefined`，避免 V8 引用表泄漏或长期占用编码缓冲。

`detect()` 走同一 TypedArray 通道，但只同步调用 `__jaudioBridge.detect` 并返回 `audio-type` 的标签。

### 一个容易踩的 Javet/TypedArray 细节

上游处理 Vorbis、Opus、DSD 等有尾部填充的格式时，会对底层 `Float32Array` 调用 `subarray(0, samplesDecoded)` 裁剪。
Javet 6.0.5 的 `V8ValueTypedArray.toFloats()` 在原型中拷贝了整个 backing store 的长度，而不是视图长度：例如 Opus 夹具应为 14400 帧，却读出了 15048 帧。
桥接层因此在 `collect()` 中对每个声道做一次 `new Float32Array(view)`，把有效视图物化为**长度精确、偏移为 0 的独立数组**。
Java 侧再做 `toFloats()` 时结果与 Node.js 中的上游完全一致。这个多出的一次 JS 内存拷贝是保证正确性的必要成本。

## 5. 线程模型与生命周期

- Javet `V8Runtime` 是 isolate 级的单线程执行对象，不可被多个线程同时重入。`JaudioEngine` 的所有外部方法都是 `synchronized` 实例方法，同一引擎串行执行。
- 静态 `Jaudio` 门面用 lazy holder 持有进程级引擎，调用同样被该引擎的监视器串行化；无需在每次调用时重新加载 V8、bundle 或重新编译 WASM。
- 并行吞吐的扩展单位是引擎：每个 `JaudioEngine` 独立 isolate，可在线程池中各自持有。WASM 模块缓存是 isolate 内的，无法跨引擎共享；这是隔离性和简单性的权衡。
- `close()` 幂等并关闭 V8 runtime，同时令后续调用抛 `IllegalStateException`。桥接层不使用后台线程、定时器或外部进程，因此关闭时无需复杂取消逻辑。

## 6. 错误处理与资源安全

- Java 层区分 `UnsupportedFormatException`（当前构建没有对应解码器）与一般 `JaudioException`（无效数据、损坏容器、强制错误解码器等）；`NullPointerException` 仅用于违反非空契约。
- JS 层捕获全部同步/异步错误并做纯数据序列化。上游 `decode()` 在失败路径自行调用 `dec.free()`；我们的桥接不持有跨调用的解码器实例，每次调用独立加载/释放，因此中途失败不会留下半个流状态。
- 每次 V8 引用都显式 `close()`；测试套件反复解码、错误恢复、单/多引擎并发、关闭后调用均通过。开发期另用 Javet 默认 logger 做了一轮重复解码/错误/关闭检查，未出现 "V8 object(s) not recycled" 警告（上游内部 Promise 的短命 rejection 日志属于正常现象，库默认静默）。
- 引擎构造成功后 `supportedFormats` 固定；初始化半途失败会在 catch 中关闭 runtime 再抛错。

## 7. 许可边界

默认 core 的目标是复制上游闸门中不属于 GPL 或 LGPL-2.1 系列的解码器，避免把 AAC（GPL-2.0-only）、AC-3/DTS（GPL-2.0-or-later）、APE/E-AC-3/WMA（LGPL-2.1-or-later）以及依赖它们的容器解复用器带进默认产物。

许可审计中发现一个重要例外：上游 `@audio/decode-flac`、`@audio/decode-vorbis`、`@audio/decode-opus` 的构建产物内嵌了
`codec-parser@2.5.0`，其 npm 元数据为 **LGPL-3.0-or-later**。因此文档没有把默认包描述为“纯宽松许可”，而是将
FLAC/Vorbis/Opus 的 LGPL 传递组件明确列入 [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)，并在 jar 中携带完整许可证正文和来源说明。
需要完全避免 LGPL 的下游可以修改 `scripts/build-js.mjs` 的 core 白名单并重建；需要完整格式覆盖的用户可用 `--full` 在本地生成完整 bundle，但需自行承担 GPL/LGPL 合规。

## 8. 已知权衡与后续方向

- **体积**：V8 原生库占通用 jar 的绝大部分。Maven 消费者若只需要当前平台，可以排除其他平台原生依赖；跨平台单 jar 的便利性需要体积交换。
- **启动时间**：每个引擎初始化一次，原型中约 0.4–0.5 秒（Apple Silicon，JDK 17）；之后同引擎复用的解码调用为毫秒到数十毫秒量级（视格式与时长而定）。静态门面适合复用这一成本。
- **全缓冲**：`AudioData` 一次性持有全部 PCM；上游的 chunked decoder 是下一步可包装的能力，但需要设计跨 Java/JS 的增量句柄、分块生命周期与原生资源上限，当前刻意不暴露半成品 API。
- **元数据**：上游 `@audio/decode/meta` 只覆盖部分格式；Java API 的 `detect` 仅做签名标签，不承诺完整标签/图片解析。
- **原生库加载环境**：Javet 释放并加载动态库依赖可写 `java.io.tmpdir`；最小只读根文件系统容器需要挂载可写 `/tmp`（或设置 `-Djava.io.tmpdir=...`）。
