<script setup>
import { computed } from 'vue'
import env from '../../data/environment.json'
import stress from '../../data/stress-results.json'

const props = defineProps({ lang: { type: String, default: 'zh' } })
const isEn = computed(() => props.lang === 'en')
const t = (zh, en) => (isEn.value ? en : zh)
const nf = (value, digits = 1) => new Intl.NumberFormat(isEn.value ? 'en-US' : 'zh-CN', {
  minimumFractionDigits: digits,
  maximumFractionDigits: digits
}).format(value)

const labels = {
  'wav': 'WAV',
  'mp3': 'MP3',
  'flac': 'FLAC',
  'ogg-vorbis': 'Ogg Vorbis',
  'opus': 'Opus',
  'aiff': 'AIFF',
  'caf': 'CAF',
  'qoa': 'QOA',
  'amr': 'AMR',
  'gsm': 'GSM',
  'wavpack': 'WavPack',
  'tta': 'TTA',
  'mpc': 'Musepack',
  'dsf': 'DSF',
  'dff': 'DFF',
  'mod': 'MOD'
}
const label = name => labels[name] || name

const rows = computed(() => [...stress.formats].sort((a, b) => b.decodesPerSecond - a.decodesPerSecond))
const maxThroughput = computed(() => Math.max(...stress.formats.map(item => item.decodesPerSecond)))
const maxRealtime = computed(() => Math.max(...stress.formats.map(item => item.audioSecondsPerSecond)))
const totalErrors = computed(() => stress.formats.reduce((sum, item) => sum + item.errors, 0))
const barWidth = item => `${Math.max(3, (item.decodesPerSecond / maxThroughput.value) * 100)}%`
const realtimeWidth = item => `${Math.max(3, (item.audioSecondsPerSecond / maxRealtime.value) * 100)}%`
const mib = bytes => `${nf(bytes / 1024 / 1024, 1)} MiB`
const gib = bytes => `${nf(bytes / 1024 ** 3, 2)} GiB`
</script>

<template>
  <div class="stress-report">
    <div class="srun-meta">
      <span>{{ t('实测时间', 'Measured') }}: {{ stress.generatedAt }}</span>
      <span>jaudio {{ env.jaudioVersion }}</span>
      <span>{{ t('混合持续', 'Mixed duration') }}: {{ nf(stress.mixed.durationMs / 1000, 1) }} s</span>
      <span>{{ t('格式轮次', 'Format slices') }}: {{ stress.config.formatDurationMs / 1000 }} s</span>
    </div>

    <div class="sstat-grid">
      <div class="sstat sstat--main">
        <span class="sstat-label">{{ t('混合负载吞吐', 'Mixed-workload throughput') }}</span>
        <strong>{{ nf(stress.mixed.decodesPerSecond, 2) }}</strong>
        <small>decodes / s</small>
      </div>
      <div class="sstat">
        <span class="sstat-label">{{ t('完成解码', 'Completed decodes') }}</span>
        <strong>{{ nf(stress.mixed.decodes, 0) }}</strong>
        <small>{{ nf(stress.mixed.audioSeconds, 0) }} s {{ t('音频', 'of audio') }}</small>
      </div>
      <div class="sstat">
        <span class="sstat-label">{{ t('实时播放倍速', 'Realtime factor') }}</span>
        <strong>{{ nf(stress.mixed.audioSecondsPerSecond, 1) }}×</strong>
        <small>{{ t('编码输入', 'encoded input') }} {{ nf(stress.mixed.encodedMBps, 2) }} MB/s</small>
      </div>
      <div class="sstat">
        <span class="sstat-label">{{ t('错误 / 校验失败', 'Errors / mismatches') }}</span>
        <strong class="ok">{{ stress.mixed.errors + totalErrors }}</strong>
        <small>{{ t('逐次 PCM 指纹校验', 'PCM fingerprint verified per call') }}</small>
      </div>
    </div>

    <h3>{{ t('混合负载延迟分布', 'Mixed-workload latency') }}</h3>
    <div class="slat-grid">
      <div><span>p50</span><strong>{{ nf(stress.mixed.p50LatencyMs, 3) }} ms</strong></div>
      <div><span>p95</span><strong>{{ nf(stress.mixed.p95LatencyMs, 3) }} ms</strong></div>
      <div><span>p99</span><strong>{{ nf(stress.mixed.p99LatencyMs, 3) }} ms</strong></div>
      <div><span>max</span><strong>{{ nf(stress.mixed.maxLatencyMs, 3) }} ms</strong></div>
      <div><span>{{ t('均值', 'mean') }}</span><strong>{{ nf(stress.mixed.meanLatencyMs, 3) }} ms</strong></div>
    </div>

    <h3>{{ t('逐格式持续压力实测', 'Per-format sustained stress') }}</h3>
    <p class="snote">{{ t(
      `每种格式预热 3 次后连续压测 ${stress.config.formatDurationMs / 1000} 秒；单次延迟只计 decode 调用，吞吐统计包含输出校验。`,
      `Each format was warmed up 3 times and then stressed for ${stress.config.formatDurationMs / 1000} seconds. Latency covers the decode call; throughput includes output verification.`
    ) }}</p>
    <div class="stable-wrap">
      <table class="stable">
        <thead>
          <tr>
            <th>{{ t('格式', 'Format') }}</th>
            <th class="num">{{ t('样本', 'Calls') }}</th>
            <th>{{ t('吞吐', 'Throughput') }}</th>
            <th class="num">{{ t('实时倍速', 'Realtime') }}</th>
            <th class="num">p50</th>
            <th class="num">p95</th>
            <th class="num">p99</th>
            <th class="num">{{ t('错误', 'Errors') }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in rows" :key="item.format">
            <td>
              <span class="fmt">{{ label(item.format) }}</span>
              <span class="fixture">{{ item.fixture }} · {{ nf(item.frames, 0) }} {{ t('帧', 'frames') }}</span>
            </td>
            <td class="num">{{ nf(item.iterations, 0) }}</td>
            <td class="bar-col">
              <div class="bar-line">
                <div class="bar-track">
                  <div class="bar-fill" :style="{ width: barWidth(item) }"></div>
                </div>
                <span class="bar-value">{{ nf(item.decodesPerSecond, 1) }}/s</span>
              </div>
            </td>
            <td class="num">
              <div class="realtime">
                <span>{{ nf(item.audioSecondsPerSecond, 1) }}×</span>
                <div class="mini-track"><div class="mini-fill" :style="{ width: realtimeWidth(item) }"></div></div>
              </div>
            </td>
            <td class="num">{{ nf(item.p50LatencyMs, 3) }} ms</td>
            <td class="num">{{ nf(item.p95LatencyMs, 3) }} ms</td>
            <td class="num">{{ nf(item.p99LatencyMs, 3) }} ms</td>
            <td class="num"><span class="zero">{{ item.errors }}</span></td>
          </tr>
        </tbody>
      </table>
    </div>

    <h3>{{ t('压力期间的内存与回收', 'Memory and collection during stress') }}</h3>
    <div class="smem-grid">
      <div>
        <span>{{ t('压测前 JVM 堆', 'Heap before stress') }}</span>
        <strong>{{ mib(stress.memory.heapUsedStartBytes) }}</strong>
      </div>
      <div>
        <span>{{ t('压测结束时 JVM 堆', 'Heap at end of stress') }}</span>
        <strong>{{ mib(stress.memory.heapUsedEndBytes) }}</strong>
      </div>
      <div>
        <span>{{ t('采样到的堆峰值', 'Sampled heap peak') }}</span>
        <strong>{{ mib(stress.system.maxHeapUsedBytes) }}</strong>
      </div>
      <div class="good">
        <span>{{ t('GC 后 JVM 堆', 'Heap after explicit GC') }}</span>
        <strong>{{ mib(stress.memory.heapUsedAfterGcBytes) }}</strong>
      </div>
    </div>
    <p class="snote">{{ t(
      `压测前系统空闲物理内存 ${gib(stress.memory.systemFreePhysicalMemoryStartBytes)}，结束后 ${gib(stress.memory.systemFreePhysicalMemoryEndBytes)}（macOS 的空闲页统计会随文件缓存波动）。JVM 堆在显式 GC 后回落到约 ${mib(stress.memory.heapUsedAfterGcBytes)}，未观察到堆随解码次数单调增长；V8/WASM 原生内存不计入此堆指标。`,
      `Host free physical memory was ${gib(stress.memory.systemFreePhysicalMemoryStartBytes)} before and ${gib(stress.memory.systemFreePhysicalMemoryEndBytes)} after the run (macOS free-page accounting varies with file cache). After explicit GC the JVM heap returned to about ${mib(stress.memory.heapUsedAfterGcBytes)}, with no monotonic heap growth observed; V8/WASM native memory is outside this heap metric.`
    ) }}</p>
  </div>
</template>

<style scoped>
.stress-report { margin: 24px 0 8px; }
.srun-meta { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 18px; }
.srun-meta span { padding: 4px 10px; border-radius: 999px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); color: var(--vp-c-text-2); font-size: 12px; font-variant-numeric: tabular-nums; }
.sstat-grid { display: grid; grid-template-columns: 1.25fr repeat(3, 1fr); gap: 12px; margin: 0 0 24px; }
.sstat { display: flex; flex-direction: column; gap: 4px; padding: 18px; border: 1px solid var(--vp-c-divider); border-radius: 14px; background: var(--vp-c-bg-soft); min-width: 0; }
.sstat--main { border-color: color-mix(in srgb, var(--vp-c-brand-2) 45%, var(--vp-c-divider)); background: linear-gradient(145deg, rgba(20, 184, 166, 0.14), var(--vp-c-bg-soft)); }
.sstat-label { color: var(--vp-c-text-2); font-size: 12px; font-weight: 600; letter-spacing: 0.02em; }
.sstat strong { color: var(--vp-c-text-1); font-size: clamp(23px, 3vw, 30px); line-height: 1.15; letter-spacing: -0.03em; font-variant-numeric: tabular-nums; }
.sstat--main strong { color: var(--vp-c-brand-1); }
.dark .sstat--main strong { color: var(--vp-c-brand-3); }
.sstat strong.ok { color: #059669; }
.dark .sstat strong.ok { color: #34d399; }
.sstat small { color: var(--vp-c-text-2); font-size: 12px; }
h3 { margin: 30px 0 10px; font-size: 19px; letter-spacing: -0.01em; }
.slat-grid { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 10px; }
.slat-grid > div, .smem-grid > div { display: flex; flex-direction: column; gap: 3px; padding: 12px 14px; border-radius: 10px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); }
.slat-grid span, .smem-grid span { color: var(--vp-c-text-2); font-size: 12px; }
.slat-grid strong, .smem-grid strong { font-size: 16px; font-variant-numeric: tabular-nums; }
.snote { color: var(--vp-c-text-2); font-size: 13px; line-height: 1.7; }
.stable-wrap { overflow-x: auto; border: 1px solid var(--vp-c-divider); border-radius: 14px; background: var(--vp-c-bg-soft); }
.stable { width: 100%; min-width: 880px; border-collapse: collapse; font-size: 13px; }
.stable th { padding: 11px 12px; text-align: left; color: var(--vp-c-text-2); font-size: 11px; font-weight: 700; letter-spacing: 0.05em; text-transform: uppercase; border-bottom: 1px solid var(--vp-c-divider); white-space: nowrap; }
.stable td { padding: 11px 12px; border-bottom: 1px solid var(--vp-c-divider); vertical-align: middle; }
.stable tr:last-child td { border-bottom: none; }
.stable .num { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
.fmt { display: block; font-weight: 650; }
.fixture { display: block; margin-top: 2px; color: var(--vp-c-text-3); font-size: 11px; white-space: nowrap; }
.bar-col { width: 24%; min-width: 185px; }
.bar-line { display: flex; align-items: center; gap: 8px; }
.bar-track { flex: 1; height: 7px; border-radius: 999px; background: var(--vp-c-default-soft); overflow: hidden; }
.bar-fill { height: 100%; border-radius: inherit; background: linear-gradient(90deg, var(--vp-c-brand-3), #6366f1); }
.bar-value { width: 78px; text-align: right; font-size: 12px; font-variant-numeric: tabular-nums; white-space: nowrap; }
.realtime { display: inline-flex; flex-direction: column; align-items: flex-end; gap: 3px; }
.mini-track { width: 64px; height: 3px; border-radius: 999px; background: var(--vp-c-default-soft); overflow: hidden; }
.mini-fill { height: 100%; border-radius: inherit; background: #f59e0b; }
.zero { display: inline-block; min-width: 20px; padding: 1px 6px; border-radius: 999px; background: rgba(16, 185, 129, 0.12); color: #059669; font-weight: 700; text-align: center; }
.dark .zero { color: #34d399; }
.smem-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.smem-grid .good { border-color: rgba(16, 185, 129, 0.35); }
.smem-grid .good strong { color: #059669; }
.dark .smem-grid .good strong { color: #34d399; }
@media (max-width: 860px) {
  .sstat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .slat-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .smem-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 520px) {
  .sstat-grid, .smem-grid { grid-template-columns: 1fr; }
}
</style>
