---
title: 性能实测概览
description: jaudio 4.5.0 解码与编码的压力测试、并发测试与系统负载实测总览。
pageClass: wide-page
aside: false
---

# 性能实测概览

本专区展示 jaudio 4.5.0 在真实机器上的解码与编码执行结果：19 个解码标签与 10 个核心编码器均有对应实测。原始 JSON、基准程序和测试夹具保存在仓库中，可复现或替换为自己的硬件数据。完整测量时间、机器信息与方法见[系统负载](/performance/system-load)。

<PerformanceSummary lang="zh" />

## 三组测试同时覆盖 decode 与 encode

<div class="perf-link-grid">
  <a class="perf-link-card" href="./stress.html">
    <span class="perf-link-index">01</span>
    <strong>压力测试 →</strong>
    <p>解码 16 种格式各 2 秒 + 15 秒混合负载；编码 10 种格式各 2 秒 + 15 秒混合负载。观察吞吐、p50/p95/p99、输出校验、JVM 堆回落与延迟差异。</p>
  </a>
  <a class="perf-link-card" href="./concurrency.html">
    <span class="perf-link-index">02</span>
    <strong>并发测试 →</strong>
    <p>1 / 2 / 4 / 8 个独立 JaudioEngine 分别并行解码与编码 FLAC，三轮取中位数；另测 8 线程共享同一个引擎的线程安全性与串行化开销。</p>
  </a>
  <a class="perf-link-card" href="./system-load.html">
    <span class="perf-link-index">03</span>
    <strong>系统负载 →</strong>
    <p>Apple M1 Max 测试机的 CPU、内存、系统、JDK、V8、Javet 与两个上游版本；解码/编码压测的主机负载、CPU 利用率与 JVM 堆。</p>
  </a>
</div>

## 结果摘要

| 项目 | 实测值 |
|---|---:|
| 解码逐格式持续压力 | 最高 WAV 5,941.8 decodes/s；GSM 实时播放 3,576.5× |
| 解码 15 秒混合负载 | 11,570 次解码，771.29 decodes/s，458.0× 实时，0 错误 |
| 解码混合延迟 | p50 1.009 ms · p95 3.574 ms · p99 3.856 ms |
| 解码 8 引擎并发（FLAC） | 8,681.54 decodes/s，5.19× 加速，效率 64.9%，0 错误 |
| 解码共享单引擎（8 线程） | 1,577.18 decodes/s，为单引擎的 94.3%，0 错误 |
| 编码逐格式持续压力 | 最高 WAV 5,370.7 encodes/s；GSM 实时处理 1,756.7× |
| 编码 15 秒混合负载 | 3,396 次编码，226.06 encodes/s，106.2× 实时，0 错误 |
| 编码混合延迟 | p50 1.670 ms · p95 27.169 ms · p99 28.321 ms |
| 编码 8 引擎并发（FLAC） | 4,343.10 encodes/s，5.85× 加速，效率 73.1%，0 错误 |
| 编码共享单引擎（8 线程） | 727.34 encodes/s，为单引擎的 98.0%，0 错误 |
| 压测期间主机 CPU | 解码：均值 30.5% / 峰值 69.8%；编码：均值 35.3% / 峰值 69.8% |
| JVM 堆（显式 GC 后） | 解码 9.1 MiB；编码 9.0 MiB，均低于各组压测前 |

<div class="perf-disclaimer">
  <strong>如何解读这些数字</strong>
  <p>测试机是共享的 Apple M1 Max 开发机（10 逻辑核），不是隔离的性能实验室。环境采样时 1 分钟负载约 10.33；解码阶段约在 9–16 间变化，编码阶段背景负载升至约 16–20。因此绝对值适合观察同一环境下的相对差异，编码高并发尤其受其他工作负载影响。所有数字来自 <code>benchmarks/results/</code> 的同一次快照，未手工修改。</p>
</div>

## 复现方式

```bash
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs
cd site && npm run build
```

基准程序要求 JDK 17 运行（库本身仍面向 Java 11）。可传 `--format-ms`、`--mixed-ms`、`--rounds` 等参数缩短试跑；`--mode encode` 只跑编码侧，`--mode stress` 或 `concurrency` 可只跑对应解码测试。

<style scoped>
.perf-link-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin: 22px 0 30px;
}
.perf-link-card {
  display: block;
  padding: 20px;
  border-radius: 16px;
  border: 1px solid var(--vp-c-divider);
  background: var(--vp-c-bg-soft);
  color: var(--vp-c-text-1) !important;
  text-decoration: none !important;
  transition: border-color 0.2s ease, transform 0.2s ease;
}
.perf-link-card:hover {
  border-color: var(--vp-c-brand-2);
  transform: translateY(-2px);
}
.perf-link-index {
  display: inline-block;
  margin-bottom: 14px;
  color: var(--vp-c-brand-1);
  font-family: var(--vp-font-family-mono);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.08em;
}
.dark .perf-link-index { color: #5eead4; }
.perf-link-card strong { display: block; margin-bottom: 8px; font-size: 17px; }
.perf-link-card p { margin: 0 !important; color: var(--vp-c-text-2); font-size: 13px; line-height: 1.75; }
.perf-disclaimer {
  margin: 26px 0 0;
  padding: 18px 20px;
  border-radius: 14px;
  border: 1px solid rgba(245, 158, 11, 0.35);
  background: linear-gradient(145deg, rgba(245, 158, 11, 0.08), var(--vp-c-bg-soft));
}
.perf-disclaimer strong { font-size: 14px; }
.perf-disclaimer p { margin: 6px 0 0 !important; color: var(--vp-c-text-2); font-size: 13px; line-height: 1.75; }
@media (max-width: 820px) {
  .perf-link-grid { grid-template-columns: 1fr; }
}
</style>
