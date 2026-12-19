---
title: 性能实测概览
description: jaudio 4.4.0 的压力测试、并发测试与系统负载实测总览。
pageClass: wide-page
aside: false
---

# 性能实测概览

本专区展示 jaudio 4.4.0 在真实机器上的执行结果，而不是理论峰值。原始 JSON、基准程序和测试夹具都保存在仓库中，任何人都可以复现或替换为自己的硬件数据。完整测量时间、机器信息和方法说明见[系统负载](/performance/system-load)。

<PerformanceSummary lang="zh" />

## 三组测试分别回答什么

<div class="perf-link-grid">
  <a class="perf-link-card" href="./stress.html">
    <span class="perf-link-index">01</span>
    <strong>压力测试 →</strong>
    <p>16 种格式各自持续 2 秒，再以 15 秒轮转混合负载连续解码。观察吞吐、p50/p95/p99 延迟、PCM 校验与 JVM 堆回落情况。</p>
  </a>
  <a class="perf-link-card" href="./concurrency.html">
    <span class="perf-link-index">02</span>
    <strong>并发测试 →</strong>
    <p>1 / 2 / 4 / 8 个独立 JaudioEngine 并行解码 FLAC，三轮取中位数；另测 8 线程共享同一个引擎的线程安全与吞吐。</p>
  </a>
  <a class="perf-link-card" href="./system-load.html">
    <span class="perf-link-index">03</span>
    <strong>系统负载 →</strong>
    <p>记录 Apple M1 Max 测试机的 CPU 型号、内存、系统、JDK、V8 与 Javet 版本，以及测试前后的主机负载、CPU 利用率和 JVM 堆采样。</p>
  </a>
</div>

## 结果摘要

| 项目 | 实测值 |
|---|---:|
| 单格式持续压测最高吞吐 | WAV 5,267.7 decodes/s；GSM 实际解码 3,306.8× 实时 |
| 混合负载持续 15 秒 | 11,344 次解码，756.14 decodes/s，449.0× 实时 |
| 混合负载延迟 | p50 1.041 ms · p95 3.616 ms · p99 3.938 ms |
| 最大并发（8 个独立引擎） | 8,153.13 decodes/s，5.39× 加速，效率 67.4%，0 错误 |
| 共享单引擎（8 线程） | 1,402.30 decodes/s，0 错误，调用被串行化 |
| 压力期间主机 CPU | 平均 35.1%，峰值 66.9%；JVM 进程平均 10.6% |
| JVM 堆（显式 GC 后） | 约 9.1 MiB，低于压测前 15.9 MiB |

<div class="perf-disclaimer">
  <strong>如何解读这些数字</strong>
  <p>测试机是共享的 Apple M1 Max 开发机，并非隔离的性能实验室。开始压力测试时主机 1 分钟负载约 15.9（10 个逻辑核），说明同时存在其他工作负载。因此绝对值仅供同一环境下的相对比较与容量直觉参考；并发扩展也体现的是共享主机上实际可获得的资源。所有数字来自 <code>benchmarks/results/</code> 中的同一次快照，未手工修改。</p>
</div>

## 复现方式

```bash
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs
cd site && npm run build
```

基准程序要求 JDK 17 运行（库本身仍面向 Java 11）。可传入 `--format-ms`、`--mixed-ms`、`--rounds` 等参数缩短试跑时间。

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
