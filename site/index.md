---
layout: home
title: jaudio
titleTemplate: false
hero:
  name: jaudio
  text: 在 JVM 中直接复用 @audio/decode
  tagline: 通过 JNI 在进程内嵌入 V8，把上游 JS/WASM 音频解码器封装为类型清晰、线程安全、跨平台的 Java 库。无需安装 Node.js，也无需启动子进程。
  image:
    src: /logo.svg
    alt: jaudio
  actions:
    - theme: brand
      text: 快速开始
      link: /guide/getting-started
    - theme: alt
      text: 性能实测
      link: /performance/
    - theme: alt
      text: English
      link: /en/
features:
  - icon: ☕
    title: 真正的 Java API
    details: 不可变 AudioData、AutoCloseable 引擎、明确的异常体系；输入 byte[]、Path 或 InputStream，输出每声道 float[] PCM。
  - icon: 🎧
    title: 19 种核心格式
    details: MP3、FLAC、Opus、Ogg Vorbis、WAV、AIFF、CAF、QOA、AMR、GSM、WavPack、TTA、MPC、DSD、MOD/XM/S3M/IT 一并覆盖。
  - icon: ⚡
    title: 进程内高速解码
    details: 编码字节经 Uint8Array、PCM 经 Float32Array 直接跨 JNI 拷贝，无 base64/JSON；混合压力实测 756 decodes/s、449× 实时。
  - icon: 🧵
    title: 可预测的并发模型
    details: 单引擎调用由监视器串行化且保持零错误；每个 JaudioEngine 拥有独立 Isolate，8 引擎并行实测 5.39× 加速。
  - icon: 🌍
    title: 单包覆盖五个平台
    details: 通用 jar 内含 macOS arm64/x64、Linux arm64/x64、Windows x64 的 V8 原生库，Maven 也会自动解析平台依赖。
  - icon: 📊
    title: 透明可复现的实测
    details: 压力、并发、系统负载与 JVM 堆数据全部由仓库内基准程序实跑生成，站点直接读取结果 JSON，随时可重新执行。
---

<div class="home-wrap">
  <div class="home-section">
    <p class="home-kicker">Measured, not marketed</p>
    <h2>实测性能与系统负载</h2>
    <p>数据来自 2026-12-19 在 Apple M1 Max（10 逻辑核 / 64 GiB）上的真实执行。测试主机是共享开发机，开始压测时 1 分钟负载约 15.9；站点同时公开吞吐、延迟、CPU 利用率、负载均值与 JVM 堆变化，完整方法与逐项数据见性能专区。</p>
    <PerformanceSummary lang="zh" />
    <div class="home-actions">
      <a class="home-action home-action--primary" href="./performance/">性能测试总览 →</a>
      <a class="home-action" href="./performance/stress.html">压力测试</a>
      <a class="home-action" href="./performance/concurrency.html">并发测试</a>
      <a class="home-action" href="./performance/system-load.html">系统负载</a>
    </div>
  </div>

  <div class="home-section">
    <p class="home-kicker">Why embedded V8</p>
    <h2>为什么是 JNI + 内嵌 V8</h2>
    <p>@audio/decode 是 JS + WASM：既有编译为 WebAssembly 的声学解码器，也有负责格式探测、容器解复用、flush、声道去重和错误处理的 JS。只给 WASM 包一层 JNI 无法复用这些成果；jaudio 让 Javet 的 JNI 绑定在 JVM 进程内运行 V8，原样执行固定提交的上游 bundle，再通过 TypedArray 把 PCM 直接读回 Java。</p>
    <div class="home-actions">
      <a class="home-action" href="./architecture.html">阅读架构与设计记录 →</a>
      <a class="home-action" href="./guide/formats.html">查看格式与许可证</a>
    </div>
  </div>

  <div class="home-section">
    <p class="home-kicker">Maven coordinates</p>
    <h2>一个依赖，或一个通用 jar</h2>
    <p>版本号与上游对齐：jaudio 4.4.0 封装 @audio/decode 4.4.0。Maven 坐标为 io.github.maxid:jaudio:4.4.0，Java 包为 io.github.maxid.jaudio。需要零依赖部署时使用 jaudio-4.4.0-all.jar；需要按需解析依赖时使用普通 jar。</p>
    <div class="home-actions">
      <a class="home-action home-action--primary" href="./guide/getting-started.html">5 分钟快速开始 →</a>
      <a class="home-action" href="./guide/build.html">从源码构建与发布</a>
      <a class="home-action" href="https://github.com/maxid/jaudio">GitHub 仓库</a>
    </div>
  </div>
</div>
