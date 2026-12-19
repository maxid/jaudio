---
title: 系统负载
description: jaudio 4.5.0 实测机器的硬件、JDK、V8 信息，以及解码与编码压力/并发期间的主机负载、CPU 利用率和 JVM 堆采样。
pageClass: wide-page
aside: false
---

# 系统负载

这一页回答“解码与编码基准是在什么机器、什么负载状态下跑出来的”。它把测试环境、两组压力测试的主机负载、JVM/主机 CPU 利用率、并发配置 CPU 表现与 JVM 堆放在一起。所有数字来自 `benchmarks/results/` 同一次执行的快照（环境采样时间 2026-12-19T09:17:34Z）。

## 采样方法

- **机器信息**：CPU 型号与逻辑核来自 macOS `sysctl`/JVM，物理内存来自 `com.sun.management.OperatingSystemMXBean`，V8 版本来自 Javet runtime，JDK 版本来自系统属性，两个上游版本写成 `environment.json` 与 `pom.xml` 固定引脚。
- **主机负载均值**：阶段前后调用 `uptime` 获取 1/5/15 分钟值；阶段内由 JMX `getSystemLoadAverage()` 每 250 ms 采样。负载均值按分钟刷新，因此短测试中变化缓慢是正常现象。
- **CPU 利用率**：每 250 ms 读取 `getCpuLoad()` 与 `getProcessCpuLoad()`。前者是整台主机 CPU 占比，后者是当前 JVM 进程相对全部逻辑核容量的占比；10 个逻辑核上，10% 进程 CPU 约为 1 核当量。
- **JVM 堆**：读取 `MemoryMXBean` 已用堆；每组压测结束后执行 3 次显式 `System.gc()` 并各等待 80 ms 再记录。堆峰值是 250 ms 采样高水位，不是逐分配精确峰值，也不包含 V8/WASM 原生内存。
- **环境限制**：当前 macOS 沙箱下未采集进程 RSS；宿主机是共享开发机，未固定 CPU 频率或亲和性。短时并发轮次只有数个有效 CPU 样本，趋势比精确均值更可靠。

<SystemLoadReport lang="zh" />

## 数据文件

| 文件 | 内容 |
|---|---|
| [environment.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/environment.json) | 测试机、JDK、V8、Javet、解码/编码上游 pin 与基准配置 |
| [stress-results.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/stress-results.json) | 解码 16 种格式与混合负载、延迟、JVM 堆、系统采样 |
| [concurrency-results.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/concurrency-results.json) | 解码各并发轮次原始结果、校准、共享引擎与系统采样 |
| [encode-stress-results.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/encode-stress-results.json) | 编码 10 种格式与混合负载、输出字节、延迟、JVM 堆与系统采样 |
| [encode-concurrency-results.json](https://github.com/maxid/jaudio/blob/main/benchmarks/results/encode-concurrency-results.json) | 编码各并发轮次原始结果、校准、共享引擎与系统采样 |

重新执行 `benchmarks/run-benchmarks.sh && node benchmarks/sync-site-data.mjs` 后重建站点，即可更新本页表格与数字。源码见 [benchmarks](https://github.com/maxid/jaudio/tree/main/benchmarks)。
