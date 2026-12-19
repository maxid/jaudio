# jaudio benchmarks

本目录包含站点「性能实测」数据对应的可复现基准程序、测试结果与同步脚本。程序设计为无第三方依赖，直接调用 `target/jaudio-4.4.0-all.jar` 里的公开 Java API。

## 运行

```bash
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs
```

- `run-benchmarks.sh` 使用 `javac --release 17` 编译 `JaudioBenchmarks.java` 并以 JDK 17 运行（库本身仍面向 Java 11）。
- 可通过 `--format-ms 2000`、`--mixed-ms 15000`、`--rounds 3`、`--target-ms 1200`、`--mode stress|concurrency|environment|all` 调整。
- 默认结果写入 `benchmarks/results/`；`sync-site-data.mjs` 将三份 JSON 复制到 `site/.vitepress/data/` 供 Vue 组件渲染。

完整测试耗时约 1–2 分钟，取决于机器。若只想快速检查程序是否工作：

```bash
benchmarks/run-benchmarks.sh --out /tmp/jaudio-bench-smoke \
  --format-ms 120 --mixed-ms 400 --rounds 1 --target-ms 500
```

## 文件

| 文件 | 内容 |
|---|---|
| `src/main/java/.../JaudioBenchmarks.java` | 基准、校验、JMX 采样与 JSON 输出 |
| `results/environment.json` | CPU、内存、系统、JDK、V8、Javet、上游版本与主机起始负载 |
| `results/stress-results.json` | 16 种格式逐项 2 秒压力、15 秒混合负载、延迟分位、错误数、JVM 堆与系统采样摘要 |
| `results/concurrency-results.json` | FLAC 固定负载下 1/2/4/8 独立引擎各 3 轮、共享单引擎验证、校准与系统采样 |
| `sync-site-data.mjs` | 将结果同步到 VitePress 数据目录 |

## 方法摘要

### 压力测试

- 同一个 `JaudioEngine`；每种格式先预热 3 次，再持续 2,000 ms。
- 16 种格式：WAV、MP3、FLAC、Ogg Vorbis、Opus、AIFF、CAF、QOA、AMR、GSM、WavPack、TTA、MPC、DSF、DFF、MOD。
- 混合阶段按相同顺序轮转 16 种格式，持续 15,000 ms。
- 每次调用后验证采样率、声道数、帧数以及首尾声道完整 PCM 的哈希指纹；任何不一致或异常计为错误。
- 延迟只统计 `decode` 调用；吞吐与实时倍速统计包含校验开销。

### 并发测试

- 固定夹具 `tone.flac`（0.30 秒）；先以 25 次单引擎调用校准每线程迭代数，使单线程每轮约 1,200 ms。
- 独立引擎配置 1、2、4、8：每个工作线程拥有独立 `JaudioEngine`，创建与预热不计时，栅栏同时开始，3 轮取中位数。
- 共享单引擎：8 线程调用同一个 `JaudioEngine`，每线程迭代数为独立测试的 1/4，验证线程安全与串行化开销。

### 系统负载

- JDK 17 `com.sun.management.OperatingSystemMXBean#getCpuLoad()` 与 `getProcessCpuLoad()`、`getSystemLoadAverage()`，独立守护线程每 250 ms 采样。
- `uptime` 提供各阶段前后 1/5/15 分钟主机负载。
- JVM 堆由 `MemoryMXBean` 读取；压力结束后显式 `System.gc()` 三次并等待再记数。
- JVM 进程 CPU 是相对整机全部逻辑核容量的百分比，不是“单核满载 = 100%”。
- 当前 macOS 沙箱内 `ps` 不可用，所以未记录进程 RSS；JVM 堆指标不包含 V8/WASM 原生内存。

## 本次签入快照

测试时间：2026-12-19（UTC 07:55–07:56）；主机：Apple M1 Max，10 逻辑核，64 GiB，macOS 27.2.1，Tencent Kona JDK 17.0.17，Javet 6.0.5，V8 15.9.128.65，jaudio / `@audio/decode` 4.4.0。

| 指标 | 实测值 |
|---|---:|
| 混合负载 | 11,344 次，756.14 decodes/s，449.0× 实时，0 错误 |
| 混合延迟 | p50 1.041 ms，p95 3.616 ms，p99 3.938 ms，max 12.948 ms |
| 最高逐格式吞吐 | WAV 5,267.7 decodes/s；CAF 4,656.9 decodes/s |
| 最高实时倍速 | GSM 3,306.8×（原始 8 kHz 帧） |
| 独立引擎 1/2/4/8 吞吐 | 1,513.53 / 3,066.68 / 5,805.03 / 8,153.13 decodes/s |
| 加速比与效率（8 引擎） | 5.39× / 67.4% |
| 共享单引擎 8 线程 | 1,402.30 decodes/s，0 错误，p50 4.65 ms |
| 压力期间主机 CPU | 均值 35.1%，峰值 66.9%；JVM 进程均值 10.6% |
| 8 引擎并发期间 JVM 进程 CPU | 均值 59.9%，峰值 66.5%；主机 CPU 均值 99.5% |
| JVM 堆 | 压测前 15.9 MiB，结束 185.5 MiB，显式 GC 后 9.1 MiB |
| 主机 1 分钟负载 | 测试前 15.93，压力后 12.93，并发后 17.04（10 逻辑核） |

**重要限制**：这是一台负载较高的共享开发机，存在其他工作负载，没有 CPU 绑定、频率控制或隔离环境；结果用于相对观察和复现，不应作为受控性能实验室的绝对基准。线上英文说明、图表和逐格式明细见 <https://bit.uscan.cn/jaudio/en/performance/>，也可查看 `site/` 源码。
