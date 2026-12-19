<script setup>
import { computed } from 'vue'
import concurrency from '../../data/concurrency-results.json'

const props = defineProps({ lang: { type: String, default: 'zh' } })
const isEn = computed(() => props.lang === 'en')
const t = (zh, en) => (isEn.value ? en : zh)
const nf = (value, digits = 1) => new Intl.NumberFormat(isEn.value ? 'en-US' : 'zh-CN', {
  minimumFractionDigits: digits,
  maximumFractionDigits: digits
}).format(value)

const configs = computed(() => concurrency.configs)
const baseline = computed(() => configs.value.find(item => item.threads === 1))
const peak = computed(() => configs.value.reduce((a, b) => (b.medianDecodesPerSecond > a.medianDecodesPerSecond ? b : a)))
const shared = concurrency.sharedEngine
const idealBase = computed(() => baseline.value.medianDecodesPerSecond * Math.max(...configs.value.map(item => item.threads)))
const actualWidth = item => `${(item.medianDecodesPerSecond / idealBase.value) * 100}%`
const idealWidth = item => `${(item.threads * baseline.value.medianDecodesPerSecond / idealBase.value) * 100}%`
const sharedVsSingle = (shared.decodesPerSecond / baseline.value.medianDecodesPerSecond) * 100
</script>

<template>
  <div class="concurrency-report">
    <div class="crun-meta">
      <span>{{ t('实测时间', 'Measured') }}: {{ concurrency.generatedAt }}</span>
      <span>{{ t('负载', 'Workload') }}: {{ nf(concurrency.calibration.perThreadIterations, 0) }} FLAC {{ t('次/线程', 'decodes/thread') }}</span>
      <span>{{ concurrency.calibration.rounds }} {{ t('轮取中位数', 'rounds, median reported') }}</span>
      <span>{{ concurrency.calibration.availableProcessors }} {{ t('逻辑核', 'logical CPUs') }}</span>
    </div>

    <div class="cstat-grid">
      <div class="cstat">
        <span>{{ t('单引擎基线', 'Single-engine baseline') }}</span>
        <strong>{{ nf(baseline.medianDecodesPerSecond, 1) }}</strong>
        <small>decodes / s · {{ nf(baseline.medianP50LatencyMs, 3) }} ms p50</small>
      </div>
      <div class="cstat cstat--accent">
        <span>{{ peak.threads }} {{ t('引擎并行', 'engines in parallel') }}</span>
        <strong>{{ nf(peak.medianDecodesPerSecond, 1) }}</strong>
        <small>decodes / s · {{ nf(peak.speedup, 2) }}× {{ t('加速', 'speedup') }}</small>
      </div>
      <div class="cstat">
        <span>{{ t('并行效率', 'Parallel efficiency') }}</span>
        <strong>{{ nf(peak.efficiencyPercent, 1) }}%</strong>
        <small>{{ nf(peak.speedup, 2) }}× / {{ peak.threads }} {{ t('线程', 'threads') }}</small>
      </div>
      <div class="cstat">
        <span>{{ t('共享单引擎 · 8 线程', 'Shared engine · 8 threads') }}</span>
        <strong>{{ nf(shared.decodesPerSecond, 1) }}</strong>
        <small>{{ nf(sharedVsSingle, 1) }}% {{ t('单引擎吞吐，0 错误', 'of baseline throughput, 0 errors') }}</small>
      </div>
    </div>

    <h3>{{ t('吞吐随并发度扩展', 'Throughput scaling') }}</h3>
    <div class="scale-card">
      <div class="legend">
        <span><i class="dot dot--actual"></i>{{ t('实测吞吐', 'Measured throughput') }}</span>
        <span><i class="dot dot--ideal"></i>{{ t('理想线性扩展', 'Ideal linear scaling') }}</span>
      </div>
      <div v-for="item in configs" :key="item.threads" class="scale-row">
        <div class="scale-label"><strong>{{ item.threads }}</strong> {{ t('引擎', item.threads === 1 ? 'engine' : 'engines') }}</div>
        <div class="scale-track">
          <div class="ideal-bar" :style="{ width: idealWidth(item) }"></div>
          <div class="actual-bar" :style="{ width: actualWidth(item) }"></div>
        </div>
        <div class="scale-value">{{ nf(item.medianDecodesPerSecond, 1) }} <span>/s · {{ nf(item.speedup, 2) }}×</span></div>
      </div>
    </div>
    <p class="cnote">{{ t(
      `每个工作线程持有独立的 JaudioEngine，固定每线程 ${nf(concurrency.calibration.perThreadIterations, 0)} 次 FLAC 解码（同一份 0.30 秒夹具），共 ${concurrency.calibration.rounds} 轮，表中为各轮中位数。`,
      `Each worker owns a separate JaudioEngine and performs ${nf(concurrency.calibration.perThreadIterations, 0)} FLAC decodes per thread on the same 0.30 s fixture. Values are medians across ${concurrency.calibration.rounds} rounds.`
    ) }}</p>

    <div class="ctable-wrap">
      <table class="ctable">
        <thead>
          <tr>
            <th>{{ t('并发', 'Concurrency') }}</th>
            <th class="num">{{ t('吞吐中位数', 'Median throughput') }}</th>
            <th class="num">{{ t('加速比', 'Speedup') }}</th>
            <th class="num">{{ t('效率', 'Efficiency') }}</th>
            <th class="num">p50</th>
            <th class="num">p95</th>
            <th class="num">p99</th>
            <th class="num">{{ t('JVM CPU 均值/峰值', 'JVM CPU avg/peak') }}</th>
            <th class="num">{{ t('错误', 'Errors') }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in configs" :key="item.threads" :class="{ highlight: item.threads === peak.threads }">
            <td><strong>{{ item.threads }}</strong> {{ t('线程 / 引擎', item.threads === 1 ? 'thread / engine' : 'threads / engines') }}</td>
            <td class="num strong">{{ nf(item.medianDecodesPerSecond, 2) }}/s</td>
            <td class="num">{{ nf(item.speedup, 2) }}×</td>
            <td class="num">{{ nf(item.efficiencyPercent, 1) }}%</td>
            <td class="num">{{ nf(item.medianP50LatencyMs, 3) }} ms</td>
            <td class="num">{{ nf(item.medianP95LatencyMs, 3) }} ms</td>
            <td class="num">{{ nf(item.medianP99LatencyMs, 3) }} ms</td>
            <td class="num">{{ nf(item.avgProcessCpuPercent, 1) }}% / {{ nf(item.maxProcessCpuPercent, 1) }}%</td>
            <td class="num"><span class="zero">{{ item.errors }}</span></td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="shared-card">
      <div class="shared-icon" aria-hidden="true">⇄</div>
      <div>
        <h3>{{ t('线程安全验证：多线程共享同一个 JaudioEngine', 'Thread-safety check: many threads sharing one JaudioEngine') }}</h3>
        <p>{{ t(
          `8 个线程同时调用同一个引擎，共 ${nf(shared.totalDecodes, 0)} 次解码、0 错误。JVM 内由监视器串行化执行，总吞吐 ${nf(shared.decodesPerSecond, 1)} decodes/s（约为独立单引擎基线的 ${nf(sharedVsSingle, 1)}%）；p50 ${nf(shared.p50LatencyMs, 2)} ms，p95 ${nf(shared.p95LatencyMs, 2)} ms，p99 ${nf(shared.p99LatencyMs, 2)} ms。`,
          `Eight threads called one engine concurrently for ${nf(shared.totalDecodes, 0)} decodes with zero errors. Calls are serialized by the engine monitor, yielding ${nf(shared.decodesPerSecond, 1)} decodes/s (${nf(sharedVsSingle, 1)}% of a standalone single-engine baseline), with p50 ${nf(shared.p50LatencyMs, 2)} ms, p95 ${nf(shared.p95LatencyMs, 2)} ms and p99 ${nf(shared.p99LatencyMs, 2)} ms.`
        ) }}</p>
      </div>
    </div>
    <p class="cnote">{{ t(
      `扩展效率受机器实际可用核心、其他进程负载和内存带宽影响：2 线程为 ${nf(configs[1]?.speedup ?? 0, 2)}×（在共享主机噪声范围内接近线性），4 线程为 ${nf(configs[2]?.speedup ?? 0, 2)}×，8 线程为 ${nf(configs[3]?.speedup ?? 0, 2)}×。`,
      `Scaling depends on available cores, co-tenant load and memory bandwidth: 2 threads reached ${nf(configs[1]?.speedup ?? 0, 2)}× (near-linear within shared-host noise), 4 threads ${nf(configs[2]?.speedup ?? 0, 2)}× and 8 threads ${nf(configs[3]?.speedup ?? 0, 2)}×.`
    ) }}</p>
  </div>
</template>

<style scoped>
.concurrency-report { margin: 24px 0 8px; }
.crun-meta { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 18px; }
.crun-meta span { padding: 4px 10px; border-radius: 999px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); color: var(--vp-c-text-2); font-size: 12px; font-variant-numeric: tabular-nums; }
.cstat-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin-bottom: 10px; }
.cstat { display: flex; flex-direction: column; gap: 4px; padding: 17px; border-radius: 14px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); min-width: 0; }
.cstat--accent { border-color: color-mix(in srgb, var(--vp-c-brand-2) 45%, var(--vp-c-divider)); background: linear-gradient(145deg, rgba(20, 184, 165, 0.14), var(--vp-c-bg-soft)); }
.cstat > span { color: var(--vp-c-text-2); font-size: 12px; font-weight: 600; }
.cstat strong { font-size: clamp(23px, 3vw, 30px); line-height: 1.15; letter-spacing: -0.03em; font-variant-numeric: tabular-nums; }
.cstat--accent strong { color: var(--vp-c-brand-1); }
.dark .cstat--accent strong { color: var(--vp-c-brand-3); }
.cstat small { color: var(--vp-c-text-2); font-size: 12px; line-height: 1.4; }
h3 { margin: 30px 0 10px; font-size: 19px; letter-spacing: -0.01em; }
.scale-card { padding: 18px 20px; border-radius: 14px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); }
.legend { display: flex; flex-wrap: wrap; gap: 16px; margin-bottom: 16px; color: var(--vp-c-text-2); font-size: 12px; }
.legend span { display: inline-flex; align-items: center; gap: 6px; }
.dot { display: inline-block; width: 9px; height: 9px; border-radius: 3px; }
.dot--actual { background: linear-gradient(135deg, var(--vp-c-brand-3), #6366f1); }
.dot--ideal { border: 1.5px dashed var(--vp-c-text-3); background: transparent; }
.scale-row { display: grid; grid-template-columns: 92px 1fr 152px; align-items: center; gap: 12px; margin: 12px 0; }
.scale-label { color: var(--vp-c-text-2); font-size: 13px; white-space: nowrap; }
.scale-label strong { color: var(--vp-c-text-1); font-size: 16px; font-variant-numeric: tabular-nums; }
.scale-track { position: relative; height: 24px; border-radius: 7px; background: var(--vp-c-default-soft); overflow: hidden; }
.ideal-bar { position: absolute; inset: 0 auto 0 0; border-radius: 7px; border: 1.5px dashed var(--vp-c-text-3); opacity: 0.6; box-sizing: border-box; }
.actual-bar { position: absolute; inset: 4px auto 4px 0; border-radius: 5px; background: linear-gradient(90deg, var(--vp-c-brand-3), #6366f1); min-width: 4px; transition: width 0.4s ease; }
.scale-value { text-align: right; font-size: 12px; font-weight: 600; font-variant-numeric: tabular-nums; white-space: nowrap; }
.scale-value span { color: var(--vp-c-text-2); font-weight: 500; }
.cnote { color: var(--vp-c-text-2); font-size: 13px; line-height: 1.7; }
.ctable-wrap { overflow-x: auto; margin-top: 18px; border-radius: 14px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); }
.ctable { width: 100%; min-width: 900px; border-collapse: collapse; font-size: 13px; }
.ctable th { padding: 11px 12px; text-align: left; color: var(--vp-c-text-2); font-size: 11px; letter-spacing: 0.04em; text-transform: uppercase; border-bottom: 1px solid var(--vp-c-divider); white-space: nowrap; }
.ctable td { padding: 12px; border-bottom: 1px solid var(--vp-c-divider); white-space: nowrap; }
.ctable tr:last-child td { border-bottom: none; }
.ctable .num { text-align: right; font-variant-numeric: tabular-nums; }
.ctable .strong { font-weight: 650; }
.ctable tr.highlight td { background: rgba(20, 184, 165, 0.07); }
.zero { display: inline-block; min-width: 20px; padding: 1px 6px; border-radius: 999px; background: rgba(16, 185, 129, 0.12); color: #059669; font-weight: 700; text-align: center; }
.dark .zero { color: #34d399; }
.shared-card { display: flex; gap: 16px; align-items: flex-start; margin-top: 20px; padding: 20px; border-radius: 14px; border: 1px solid rgba(99, 102, 241, 0.3); background: linear-gradient(145deg, rgba(99, 102, 241, 0.09), var(--vp-c-bg-soft)); }
.shared-card h3 { margin: 0 0 8px; font-size: 17px; }
.shared-card p { margin: 0; color: var(--vp-c-text-2); font-size: 13px; line-height: 1.75; }
.shared-icon { flex: none; display: grid; place-items: center; width: 38px; height: 38px; border-radius: 11px; background: rgba(99, 102, 241, 0.14); color: #6366f1; font-size: 20px; font-weight: 700; }
@media (max-width: 860px) {
  .cstat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 620px) {
  .scale-row { grid-template-columns: 76px 1fr; }
  .scale-value { grid-column: 2; text-align: left; margin-top: -6px; }
}
@media (max-width: 480px) {
  .cstat-grid { grid-template-columns: 1fr; }
}
</style>
