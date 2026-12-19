<script setup>
import { computed } from 'vue'
import concurrency from '../../data/encode-concurrency-results.json'

const props = defineProps({ lang: { type: String, default: 'zh' } })
const isEn = computed(() => props.lang === 'en')
const t = (zh, en) => (isEn.value ? en : zh)
const nf = (value, digits = 1) => new Intl.NumberFormat(isEn.value ? 'en-US' : 'zh-CN', {
  minimumFractionDigits: digits,
  maximumFractionDigits: digits
}).format(value)

const configs = computed(() => concurrency.configs)
const baseline = computed(() => configs.value.find(item => item.threads === 1))
const peak = computed(() => configs.value.reduce((a, b) => (b.medianEncodesPerSecond > a.medianEncodesPerSecond ? b : a)))
const shared = concurrency.sharedEngine
const idealBase = computed(() => baseline.value.medianEncodesPerSecond * Math.max(...configs.value.map(item => item.threads)))
const actualWidth = item => `${(item.medianEncodesPerSecond / idealBase.value) * 100}%`
const idealWidth = item => `${(item.threads * baseline.value.medianEncodesPerSecond / idealBase.value) * 100}%`
const sharedVsSingle = (shared.encodesPerSecond / baseline.value.medianEncodesPerSecond) * 100
</script>

<template>
  <div class="econc">
    <div class="ecmeta">
      <span>{{ t('实测时间', 'Measured') }}: {{ concurrency.generatedAt }}</span>
      <span>{{ t('负载', 'Workload') }}: FLAC · {{ concurrency.encoderOptions }}</span>
      <span>{{ nf(concurrency.calibration.perThreadIterations, 0) }} {{ t('次/线程', 'encodes/thread') }} · {{ concurrency.calibration.rounds }} {{ t('轮取中位数', 'rounds, median') }}</span>
      <span>{{ concurrency.calibration.availableProcessors }} {{ t('逻辑核', 'logical CPUs') }}</span>
    </div>

    <div class="ecstat-grid">
      <div class="ecstat">
        <span>{{ t('单引擎基线', 'Single-engine baseline') }}</span>
        <strong>{{ nf(baseline.medianEncodesPerSecond, 1) }}</strong>
        <small>encodes / s · {{ nf(baseline.medianP50LatencyMs, 3) }} ms p50</small>
      </div>
      <div class="ecstat ecstat--accent">
        <span>{{ peak.threads }} {{ t('引擎并行', 'engines in parallel') }}</span>
        <strong>{{ nf(peak.medianEncodesPerSecond, 1) }}</strong>
        <small>encodes / s · {{ nf(peak.speedup, 2) }}× {{ t('加速', 'speedup') }}</small>
      </div>
      <div class="ecstat">
        <span>{{ t('并行效率', 'Parallel efficiency') }}</span>
        <strong>{{ nf(peak.efficiencyPercent, 1) }}%</strong>
        <small>{{ nf(peak.speedup, 2) }}× / {{ peak.threads }} {{ t('线程', 'threads') }}</small>
      </div>
      <div class="ecstat">
        <span>{{ t('共享单引擎 · 8 线程', 'Shared engine · 8 threads') }}</span>
        <strong>{{ nf(shared.encodesPerSecond, 1) }}</strong>
        <small>{{ nf(sharedVsSingle, 1) }}% {{ t('单引擎吞吐，0 错误', 'of baseline throughput, 0 errors') }}</small>
      </div>
    </div>

    <h3>{{ t('FLAC 编码吞吐随并发度扩展', 'FLAC encode throughput scaling') }}</h3>
    <div class="escale-card">
      <div class="elegend">
        <span><i class="edot edot--actual"></i>{{ t('实测吞吐', 'Measured throughput') }}</span>
        <span><i class="edot edot--ideal"></i>{{ t('理想线性扩展', 'Ideal linear scaling') }}</span>
      </div>
      <div v-for="item in configs" :key="item.threads" class="escale-row">
        <div class="escale-label"><strong>{{ item.threads }}</strong> {{ t('引擎', item.threads === 1 ? 'engine' : 'engines') }}</div>
        <div class="escale-track">
          <div class="eideal-bar" :style="{ width: idealWidth(item) }"></div>
          <div class="eactual-bar" :style="{ width: actualWidth(item) }"></div>
        </div>
        <div class="escale-value">{{ nf(item.medianEncodesPerSecond, 1) }} <span>/s · {{ nf(item.speedup, 2) }}×</span></div>
      </div>
    </div>
    <p class="ecnote">{{ t(
      `工作负载为对 0.30 秒 tone.wav 解码 PCM 进行整文件 FLAC 编码（compression=5, bitDepth=16，16-bit 输出固定为 9,469 字节）。每线程拥有独立 JaudioEngine 并完成 ${nf(concurrency.calibration.perThreadIterations, 0)} 次编码，表中为 ${concurrency.calibration.rounds} 轮中位数。`,
      `Workload is whole-file FLAC encoding of decoded 0.30 s tone.wav PCM (compression=5, bitDepth=16). Each thread owns an independent JaudioEngine and performs ${nf(concurrency.calibration.perThreadIterations, 0)} encodes; values are medians across ${concurrency.calibration.rounds} rounds.`
    ) }}</p>

    <div class="ectable-wrap">
      <table class="ectable">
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
            <td class="num strong">{{ nf(item.medianEncodesPerSecond, 2) }}/s</td>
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

    <div class="eshared-card">
      <div class="eshared-icon" aria-hidden="true">⇄</div>
      <div>
        <h3>{{ t('线程安全验证：8 线程共享同一个 JaudioEngine 编码', 'Thread-safety check: eight threads encoding through one JaudioEngine') }}</h3>
        <p>{{ t(
          `8 个线程同时调用同一引擎，共 ${nf(shared.totalEncodes, 0)} 次 FLAC 编码、0 错误。调用由监视器串行化，吞吐 ${nf(shared.encodesPerSecond, 1)} encodes/s（约为独立单引擎基线的 ${nf(sharedVsSingle, 1)}%）；p50 ${nf(shared.p50LatencyMs, 2)} ms，p95 ${nf(shared.p95LatencyMs, 2)} ms，p99 ${nf(shared.p99LatencyMs, 2)} ms。`,
          `Eight threads called one engine concurrently for ${nf(shared.totalEncodes, 0)} FLAC encodes with zero errors. Calls are serialized by the engine monitor at ${nf(shared.encodesPerSecond, 1)} encodes/s (${nf(sharedVsSingle, 1)}% of a standalone single-engine baseline), with p50 ${nf(shared.p50LatencyMs, 2)} ms, p95 ${nf(shared.p95LatencyMs, 2)} ms and p99 ${nf(shared.p99LatencyMs, 2)} ms.`
        ) }}</p>
      </div>
    </div>
    <p class="ecnote">{{ t(
      `扩展趋势：2 线程 ${nf(configs[1]?.speedup ?? 0, 2)}×，4 线程 ${nf(configs[2]?.speedup ?? 0, 2)}×，8 线程 ${nf(configs[3]?.speedup ?? 0, 2)}×。编码使用 libFLAC WASM，线程数越高越受共享主机可用核心、内存带宽和缓存竞争影响；8 线程的 JVM 进程平均 CPU 约占整机容量的 ${nf(configs[3]?.avgProcessCpuPercent ?? 0, 1)}%。`,
      `Scaling trend: 2 threads ${nf(configs[1]?.speedup ?? 0, 2)}×, 4 threads ${nf(configs[2]?.speedup ?? 0, 2)}×, 8 threads ${nf(configs[3]?.speedup ?? 0, 2)}×. Encoding uses libFLAC WASM; higher thread counts are increasingly limited by available cores, memory bandwidth and cache contention on the shared host. At 8 threads the JVM process averaged ${nf(configs[3]?.avgProcessCpuPercent ?? 0, 1)}% of total logical CPU capacity.`
    ) }}</p>
  </div>
</template>

<style scoped>
.econc { margin: 24px 0 8px; }
.ecmeta { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 18px; }
.ecmeta span { padding: 4px 10px; border-radius: 999px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); color: var(--vp-c-text-2); font-size: 12px; font-variant-numeric: tabular-nums; }
.ecstat-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin-bottom: 10px; }
.ecstat { display: flex; flex-direction: column; gap: 4px; padding: 17px; border-radius: 14px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); min-width: 0; }
.ecstat--accent { border-color: color-mix(in srgb, #f59e0b 44%, var(--vp-c-divider)); background: linear-gradient(145deg, rgba(245, 158, 11, 0.12), var(--vp-c-bg-soft)); }
.ecstat > span { color: var(--vp-c-text-2); font-size: 12px; font-weight: 600; }
.ecstat strong { font-size: clamp(23px, 3vw, 30px); line-height: 1.15; letter-spacing: -0.03em; font-variant-numeric: tabular-nums; }
.ecstat--accent strong { color: #b45309; }
.dark .ecstat--accent strong { color: #fbbf24; }
.ecstat small { color: var(--vp-c-text-2); font-size: 12px; line-height: 1.4; }
h3 { margin: 30px 0 10px; font-size: 19px; letter-spacing: -0.01em; }
.escale-card { padding: 18px 20px; border-radius: 14px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); }
.elegend { display: flex; flex-wrap: wrap; gap: 16px; margin-bottom: 16px; color: var(--vp-c-text-2); font-size: 12px; }
.elegend span { display: inline-flex; align-items: center; gap: 6px; }
.edot { display: inline-block; width: 9px; height: 9px; border-radius: 3px; }
.edot--actual { background: linear-gradient(135deg, #f59e0b, #ec4899); }
.edot--ideal { border: 1.5px dashed var(--vp-c-text-3); background: transparent; }
.escale-row { display: grid; grid-template-columns: 92px 1fr 152px; align-items: center; gap: 12px; margin: 12px 0; }
.escale-label { color: var(--vp-c-text-2); font-size: 13px; white-space: nowrap; }
.escale-label strong { color: var(--vp-c-text-1); font-size: 16px; font-variant-numeric: tabular-nums; }
.escale-track { position: relative; height: 24px; border-radius: 7px; background: var(--vp-c-default-soft); overflow: hidden; }
.eideal-bar { position: absolute; inset: 0 auto 0 0; border-radius: 7px; border: 1.5px dashed var(--vp-c-text-3); opacity: 0.6; box-sizing: border-box; }
.eactual-bar { position: absolute; inset: 4px auto 4px 0; border-radius: 5px; background: linear-gradient(90deg, #f59e0b, #ec4899); min-width: 4px; transition: width 0.4s ease; }
.escale-value { text-align: right; font-size: 12px; font-weight: 600; font-variant-numeric: tabular-nums; white-space: nowrap; }
.escale-value span { color: var(--vp-c-text-2); font-weight: 500; }
.ecnote { color: var(--vp-c-text-2); font-size: 13px; line-height: 1.7; }
.ectable-wrap { overflow-x: auto; margin-top: 18px; border-radius: 14px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); }
.ectable { width: 100%; min-width: 900px; border-collapse: collapse; font-size: 13px; }
.ectable th { padding: 11px 12px; text-align: left; color: var(--vp-c-text-2); font-size: 11px; letter-spacing: 0.04em; text-transform: uppercase; border-bottom: 1px solid var(--vp-c-divider); white-space: nowrap; }
.ectable td { padding: 12px; border-bottom: 1px solid var(--vp-c-divider); white-space: nowrap; }
.ectable tr:last-child td { border-bottom: none; }
.ectable .num { text-align: right; font-variant-numeric: tabular-nums; }
.ectable .strong { font-weight: 650; }
.ectable tr.highlight td { background: rgba(245, 158, 11, 0.08); }
.zero { display: inline-block; min-width: 20px; padding: 1px 6px; border-radius: 999px; background: rgba(16, 185, 129, 0.12); color: #059669; font-weight: 700; text-align: center; }
.dark .zero { color: #34d399; }
.eshared-card { display: flex; gap: 16px; align-items: flex-start; margin-top: 20px; padding: 20px; border-radius: 14px; border: 1px solid rgba(245, 158, 11, 0.35); background: linear-gradient(145deg, rgba(245, 158, 11, 0.09), var(--vp-c-bg-soft)); }
.eshared-card h3 { margin: 0 0 8px; font-size: 17px; }
.eshared-card p { margin: 0; color: var(--vp-c-text-2); font-size: 13px; line-height: 1.75; }
.eshared-icon { flex: none; display: grid; place-items: center; width: 38px; height: 38px; border-radius: 11px; background: rgba(245, 158, 11, 0.16); color: #d97706; font-size: 20px; font-weight: 700; }
@media (max-width: 860px) {
  .ecstat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 620px) {
  .escale-row { grid-template-columns: 76px 1fr; }
  .escale-value { grid-column: 2; text-align: left; margin-top: -6px; }
}
@media (max-width: 480px) {
  .ecstat-grid { grid-template-columns: 1fr; }
}
</style>
