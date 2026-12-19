# jaudio benchmarks

本目录包含站点「性能实测」对应的可复现基准程序、解码与编码实测结果及同步脚本。程序设计为无第三方依赖，直接调用 `target/jaudio-4.5.0-all.jar` 中的公开 Java API（`decode`、`encode`、`JaudioEngine`）。

## 运行

```bash
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs
```

- `run-benchmarks.sh` 以 `javac --release 17` 编译 `JaudioBenchmarks.java`，并用 JDK 17 运行（库本身仍面向 Java 11）。
- 常用参数：`--format-ms 2000`、`--mixed-ms 15000`、`--rounds 3`、`--target-ms 1200`、`--out benchmarks/results`。
- `--mode all`（默认）依次执行环境、解码压力、解码并发、编码压力、编码并发、约需 2 分钟；`--mode encode` 只跑编码压力与并发；`--mode stress` / `concurrency` / `environment` / `encode-stress` / `encode-concurrency` 可只跑对应部分。
- `sync-site-data.mjs` 将五份 JSON 复制到 `site/.vitepress/data/`，Vue 组件在构建时直接导入。

快速冒烟：

```bash
benchmarks/run-benchmarks.sh --mode encode --out /tmp/jaudio-bench-smoke \
  --format-ms 120 --mixed-ms 400 --rounds 1 --target-ms 500
```

## 输出文件

| 文件 | 内容 |
|---|---|
| `results/environment.json` | CPU、内存、系统、JDK、V8、Javet、两个上游 pin 与主机起始负载 |
| `results/stress-results.json` | 16 种格式逐项解码压力、15 秒混合负载、延迟、错误、JVM 堆与系统采样 |
| `results/concurrency-results.json` | FLAC 解码固定负载下 1/2/4/8 独立引擎各 3 轮、共享单引擎、校准与采样 |
| `results/encode-stress-results.json` | 10 种编码器逐项压力、15 秒混合编码、输出字节、延迟、错误、JVM 堆与采样 |
| `results/encode-concurrency-results.json` | FLAC 编码固定负载下 1/2/4/8 独立引擎各 3 轮、共享单引擎、校准与采样 |

## 方法摘要

### 解码压力

- 一个 `JaudioEngine`；格式先预热 3 次，再持续 2,000 ms；混合阶段轮转 16 种格式 15,000 ms。
- 每次调用后验证采样率、声道数、帧数，并对首尾声道全部 float PCM 做指纹比对。
- 延迟只统计 `decode` 调用，吞吐与实时倍速包含校验开销。

### 编码压力

- 输入 PCM：`tone.wav` 解码后的 48 kHz 双声道 0.30 秒样本用于 9 个编码器；GSM 使用 `tone.gsm` 解码后的 8 kHz 单声道 2.0 秒样本。
- 编码器设置：WAV/AIFF/CAF/QOA/WavPack/GSM 上游默认；FLAC `compression=5`；Ogg Vorbis `quality=5`；Opus/WebM `bitrate=96, application=audio`。
- 每种先预热 3 次，再持续 2,000 ms；混合阶段轮转 10 种编码器 15,000 ms。
- 每次验证编码结果格式、精确长度与完整字节哈希；**Ogg Vorbis 与 Ogg Opus 的 Ogg 页面包含随机流序列号**，因此这两种改用稳定的 14 字节头部前缀 + 精确长度校验（与编码确定性探针结果一致），其余 8 种逐次比对输出哈希。
- 延迟只统计 `encode` 调用；协议、编码正确性与 PCM 误差由 42 个集成测试覆盖。

### 并发

- 解码负载：固定 FLAC `tone.flac`；编码负载：对 `tone.wav` 解码 PCM 做 FLAC 编码（`bitDepth=16`, `compression=5`，固定输出 9,469 字节）。
- 先测量单引擎平均调用耗时，按约 1.2 秒/线程校准迭代数（本次解码 1,566、编码 830 次/线程）。
- 线程数 1、2、4、8：每个线程创建并预热独立 `JaudioEngine`，栅栏同时开始，3 轮取中位数；引擎初始化/预热在计时外。
- 共享单引擎：8 线程同时调用同一 `JaudioEngine`，每线程迭代数为独立测试 1/4。

### 系统负载

- JDK 17 `com.sun.management.OperatingSystemMXBean`：`getCpuLoad()`、`getProcessCpuLoad()`、`getSystemLoadAverage()`，独立守护线程每 250 ms 采样。
- `uptime` 提供各阶段前后 1/5/15 分钟负载；JVM 堆由 `MemoryMXBean` 读取，每组压力结束后显式 `System.gc()` 三次并等待再记录。
- JVM 进程 CPU 是相对整机全部逻辑核容量的百分比，不是“单核满载 = 100%”。
- 当前 macOS 沙箱内 `ps` 不可用，未记录进程 RSS；JVM 堆不包含 V8/WASM 原生内存。

## 本次签入快照

实测时间：2026-12-19（UTC 09:17–09:20）；jaudio 4.5.0，Apple M1 Max，10 逻辑核，64 GiB，macOS 27.2.1，Tencent Kona JDK 17.0.17，Javet 6.0.5，V8 15.9.128.65，`@audio/decode 4.4.0`，`@audio/encode 1.13.0`。

| 指标 | 实测值 |
|---|---:|
| 解码 15 秒混合负载 | 11,570 次，771.29 decodes/s，458.0× 实时，0 错误 |
| 解码混合延迟 | p50 1.009 ms，p95 3.574 ms，p99 3.856 ms |
| 解码最高逐格式吞吐 | WAV 5,941.8 decodes/s；CAF 5,092.7 decodes/s |
| 解码最高实时倍速 | GSM 3,576.5× |
| 解码独立引擎 1/2/4/8 | 1,672.82 / 3,143.47 / 6,278.37 / 8,681.54 decodes/s（8 引擎 5.19×，效率 64.9%） |
| 解码共享单引擎 8 线程 | 1,577.18 decodes/s，独立单引擎的 94.3%，0 错误 |
| 编码 15 秒混合负载 | 3,396 次，226.06 encodes/s，106.2× 实时，0 错误，输出约 77 MB |
| 编码混合延迟 | p50 1.670 ms，p95 27.169 ms，p99 28.321 ms |
| 编码最高逐格式吞吐 | WAV 5,370.7 encodes/s；AIFF 2,273.1 encodes/s |
| 编码最高实时倍速 | GSM 1,756.7×；WAV 1,611.2× |
| 编码最慢核心格式 | Ogg Vorbis：约 27.3 ms 中位，36.0 encodes/s，10.8× 实时 |
| 编码独立引擎 1/2/4/8 | 742.4 / 1,447.87 / 2,849.84 / 4,343.10 encodes/s（8 引擎 5.85×，效率 73.1%） |
| 编码共享单引擎 8 线程 | 727.34 encodes/s，独立单引擎的 98.0%，0 错误，p50 3.98 ms |
| 解码压测期间主机 CPU | 均值 30.5%，峰值 69.8%；JVM 进程均值 10.7% |
| 编码压测期间主机 CPU | 均值 35.3%，峰值 69.8%；JVM 进程均值 10.9% |
| JVM 堆（解码 / 编码） | 显式 GC 后 9.1 MiB / 9.0 MiB，均低于各组开始前 |
| 主机 1 分钟负载 | 解码阶段约 9–16；编码阶段约 16–20（共享 10 逻辑核开发机） |

**重要限制**：这是一台已有其他负载的共享开发机，没有 CPU 绑定、频率控制或隔离环境；编码阶段背景负载明显上升，编码高并发尤其受影响。结果用于相对观察和复现，不应作为受控性能实验室的绝对基准。线上图表与说明见 <https://bit.uscan.cn/jaudio/performance/> 与 <https://bit.uscan.cn/jaudio/en/performance/>。
