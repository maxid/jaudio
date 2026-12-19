<script setup>
import { computed } from 'vue'
import env from '../../data/environment.json'
import stress from '../../data/encode-stress-results.json'

const props = defineProps({ lang: { type: String, default: 'zh' } })
const isEn = computed(() => props.lang === 'en')
const t = (zh, en) => (isEn.value ? en : zh)
const nf = (value, digits = 1) => new Intl.NumberFormat(isEn.value ? 'en-US' : 'zh-CN', {
  minimumFractionDigits: digits,
  maximumFractionDigits: digits
}).format(value)

const labels = {
  wav: 'WAV', aiff: 'AIFF', caf: 'CAF', qoa: 'QOA', flac: 'FLAC',
  ogg: 'Ogg Vorbis', opus: 'Opus', webm: 'WebM', wv: 'WavPack', gsm: 'GSM'
}
const rows = computed(() => [...stress.encodeFormats].sort((a, b) => b.encodesPerSecond - a.encodesPerSecond))
const maxThroughput = computed(() => Math.max(...stress.encodeFormats.map(item => item.encodesPerSecond)))
const maxRealtime = computed(() => Math.max(...stress.encodeFormats.map(item => item.audioSecondsPerSecond)))
const totalErrors = computed(() => stress.encodeFormats.reduce((sum, item) => sum + item.errors, 0))
const barWidth = item => `${Math.max(3, (item.encodesPerSecond / maxThroughput.value) * 100)}%`
const realtimeWidth = item => `${Math.max(3, (item.audioSecondsPerSecond / maxRealtime.value) * 100)}%`
const mib = bytes => `${nf(bytes / 1024 / 1024, 1)} MiB`
</script>

<template>
  <div class="estress">
    <div class="emeta">
      <span>{{ t('实测时间', 'Measured') }}: {{ stress.generatedAt }}</span>
      <span>jaudio {{ env.jaudioVersion }} · @audio/encode {{ env.encodeUpstream.version }}</span>
      <span>{{ t('混合持续', 'Mixed duration') }}: {{ nf(stress.mixed.durationMs / 1000, 1) }} s</span>
      <span>{{ t('格式轮次', 'Format slices') }}: {{ stress.config.formatDurationMs / 1000 }} s</span>
    </div>

    <div class="estat-grid">
      <div class="estat estat--main">
        <span class="elabel">{{ t('混合编码吞吐', 'Mixed-workload throughput') }}</span>
        <strong>{{ nf(stress.mixed.encodesPerSecond, 2) }}</strong>
        <small>encodes / s</small>
      </div>
      <div class="estat">
        <span class="elabel">{{ t('完成编码', 'Completed encodes') }}</span>
        <strong>{{ nf(stress.mixed.encodes, 0) }}</strong>
        <small>{{ nf(stress.mixed.audioSeconds, 0) }} s {{ t('输入音频', 'of input audio') }}</small>
      </div>
      <div class="estat">
        <span class="elabel">{{ t('实时处理倍速', 'Realtime factor') }}</span>
        <strong>{{ nf(stress.mixed.audioSecondsPerSecond, 1) }}×</strong>
        <small>{{ t('输出', 'output') }} {{ nf(stress.mixed.encodedMBps, 2) }} MB/s</small>
      </div>
      <div class="estat">
        <span class="elabel">{{ t('错误 / 校验失败', 'Errors / mismatches') }}</span>
        <strong class="ok">{{ stress.mixed.errors + totalErrors }}</strong>
        <small>{{ t('输出完整性校验', 'output integrity checks') }}</small>
      </div>
    </div>

    <h3>{{ t('混合编码负载延迟分布', 'Mixed encode latency') }}</h3>
    <div class="elat-grid">
      <div><span>p50</span><strong>{{ nf(stress.mixed.p50LatencyMs, 3) }} ms</strong></div>
      <div><span>p95</span><strong>{{ nf(stress.mixed.p95LatencyMs, 3) }} ms</strong></div>
      <div><span>p99</span><strong>{{ nf(stress.mixed.p99LatencyMs, 3) }} ms</strong></div>
      <div><span>max</span><strong>{{ nf(stress.mixed.maxLatencyMs, 3) }} ms</strong></div>
      <div><span>{{ t('均值', 'mean') }}</span><strong>{{ nf(stress.mixed.meanLatencyMs, 3) }} ms</strong></div>
    </div>
    <p class="enote">{{ t(
      '混合阶段的 p95/p99 明显高于中位数，是因为每 10 次调用会轮到一次较慢的 Ogg Vorbis 编码（约 27–37 ms）；这是工作负载组成造成的，而不是尾延迟抖动。',
      'The mixed p95/p99 sit well above the median because every tenth call is the slower Ogg Vorbis encoder (roughly 27–37 ms). This reflects workload composition rather than random tail jitter.'
    ) }}</p>

    <h3>{{ t('逐格式持续编码压力实测', 'Per-format sustained encode stress') }}</h3>
    <p class="enote">{{ t(
      `每种格式预热 3 次后连续压测 ${stress.config.formatDurationMs / 1000} 秒。输入为 48 kHz 双声道 0.30 秒 tone.wav 解码后的 PCM（GSM 为 8 kHz 单声道 2.0 秒）；FLAC compression=5、Ogg quality=5、Opus/WebM bitrate=96 kbps、另一半使用各编码器默认值。单次延迟只计 encode 调用，吞吐包含输出校验。`,
      `Each format was warmed up 3 times and stressed for ${stress.config.formatDurationMs / 1000} seconds. Input is 0.30 s of decoded 48 kHz stereo tone.wav PCM (GSM uses 2.0 s of 8 kHz mono). FLAC uses compression=5, Ogg quality=5, Opus/WebM 96 kbps, the rest upstream defaults. Latency covers only the encode call; throughput includes output verification.`
    ) }}</p>
    <div class="etable-wrap">
      <table class="etable">
        <thead>
          <tr>
            <th>{{ t('编码器', 'Encoder') }}</th>
            <th class="num">{{ t('样本', 'Calls') }}</th>
            <th>{{ t('吞吐', 'Throughput') }}</th>
            <th class="num">{{ t('实时倍速', 'Realtime') }}</th>
            <th class="num">{{ t('输出字节', 'Output bytes') }}</th>
            <th class="num">p50</th>
            <th class="num">p95</th>
            <th class="num">p99</th>
            <th class="num">{{ t('错误', 'Errors') }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in rows" :key="item.format">
            <td>
              <span class="efmt">{{ labels[item.format] || item.format }}</span>
              <span class="efixture">{{ nf(item.frames, 0) }} {{ t('帧', 'frames') }} · {{ nf(item.outputBytes / 1024, 1) }} KiB</span>
            </td>
            <td class="num">{{ nf(item.iterations, 0) }}</td>
            <td class="ebar-col">
              <div class="ebar-line">
                <div class="ebar-track"><div class="ebar-fill" :style="{ width: barWidth(item) }"></div></div>
                <span class="ebar-value">{{ nf(item.encodesPerSecond, 1) }}/s</span>
              </div>
            </td>
            <td class="num">
              <div class="erealtime">
                <span>{{ nf(item.audioSecondsPerSecond, 1) }}×</span>
                <div class="emin-track"><div class="emin-fill" :style="{ width: realtimeWidth(item) }"></div></div>
              </div>
            </td>
            <td class="num">{{ nf(item.outputBytes, 0) }}</td>
            <td class="num">{{ nf(item.p50LatencyMs, 3) }} ms</td>
            <td class="num">{{ nf(item.p95LatencyMs, 3) }} ms</td>
            <td class="num">{{ nf(item.p99LatencyMs, 3) }} ms</td>
            <td class="num"><span class="zero">{{ item.errors }}</span></td>
          </tr>
        </tbody>
      </table>
    </div>
    <p class="enote">{{ t(
      '说明：Ogg Vorbis 与 Ogg Opus 的 Ogg 页面包含随机流序列号，因此基准对这两种格式校验稳定头部前缀与精确输出长度；其余 8 种编码器逐次比对完整输出字节哈希。编码正确性由 42 个集成测试中的往返解码与 PCM 误差断言覆盖。',
      'Note: Ogg Vorbis and Ogg Opus pages carry a random stream serial number, so the harness verifies a stable header prefix and exact output length for those two. The other eight encoders are checked with a full-output hash on every call. Round-trip decoding and PCM-error assertions in the 42 integration tests cover correctness.'
    ) }}</p>

    <h3>{{ t('压测期间的内存', 'Memory during the encode stress') }}</h3>
    <div class="emem-grid">
      <div><span>{{ t('压测前 JVM 堆', 'Heap before stress') }}</span><strong>{{ mib(stress.memory.heapUsedStartBytes) }}</strong></div>
      <div><span>{{ t('压测结束时 JVM 堆', 'Heap at end of stress') }}</span><strong>{{ mib(stress.memory.heapUsedEndBytes) }}</strong></div>
      <div><span>{{ t('采样到的堆峰值', 'Sampled heap peak') }}</span><strong>{{ mib(stress.system.maxHeapUsedBytes) }}</strong></div>
      <div class="good"><span>{{ t('GC 后 JVM 堆', 'Heap after explicit GC') }}</span><strong>{{ mib(stress.memory.heapUsedAfterGcBytes) }}</strong></div>
    </div>
    <p class="enote">{{ t(
      '编码器大量输出为临时 byte[]，GC 后堆占用回落到约 9 MiB，未观察到持续性增长；V8/WASM 原生内存不计入该指标。',
      'Encoders create many short-lived output byte arrays; after GC the heap fell back to roughly 9 MiB with no persistent growth observed. V8/WASM native memory is outside this metric.'
    ) }}</p>
  </div>
</template>

<style scoped>
.estress { margin: 24px 0 8px; }
.emeta { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 18px; }
.emeta span { padding: 4px 10px; border-radius: 999px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); color: var(--vp-c-text-2); font-size: 12px; font-variant-numeric: tabular-nums; }
.estat-grid { display: grid; grid-template-columns: 1.25fr repeat(3, 1fr); gap: 12px; margin: 0 0 24px; }
.estat { display: flex; flex-direction: column; gap: 4px; padding: 18px; border: 1px solid var(--vp-c-divider); border-radius: 14px; background: var(--vp-c-bg-soft); min-width: 0; }
.estat--main { border-color: color-mix(in srgb, #f59e0b 46%, var(--vp-c-divider)); background: linear-gradient(145deg, rgba(245, 158, 11, 0.13), var(--vp-c-bg-soft)); }
.elabel { color: var(--vp-c-text-2); font-size: 12px; font-weight: 600; letter-spacing: 0.02em; }
.estat strong { font-size: clamp(23px, 3vw, 30px); line-height: 1.15; letter-spacing: -0.03em; font-variant-numeric: tabular-nums; }
.estat--main strong { color: #b45309; }
.dark .estat--main strong { color: #fbbf24; }
.estat strong.ok { color: #059669; }
.dark .estat strong.ok { color: #34d399; }
.estat small { color: var(--vp-c-text-2); font-size: 12px; }
h3 { margin: 30px 0 10px; font-size: 19px; letter-spacing: -0.01em; }
.elat-grid { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 10px; }
.elat-grid > div, .emem-grid > div { display: flex; flex-direction: column; gap: 3px; padding: 12px 14px; border-radius: 10px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); }
.elat-grid span, .emem-grid span { color: var(--vp-c-text-2); font-size: 12px; }
.elat-grid strong, .emem-grid strong { font-size: 16px; font-variant-numeric: tabular-nums; }
.enote { color: var(--vp-c-text-2); font-size: 13px; line-height: 1.7; }
.etable-wrap { overflow-x: auto; border: 1px solid var(--vp-c-divider); border-radius: 14px; background: var(--vp-c-bg-soft); }
.etable { width: 100%; min-width: 920px; border-collapse: collapse; font-size: 13px; }
.etable th { padding: 11px 12px; text-align: left; color: var(--vp-c-text-2); font-size: 11px; font-weight: 700; letter-spacing: 0.05em; text-transform: uppercase; border-bottom: 1px solid var(--vp-c-divider); white-space: nowrap; }
.etable td { padding: 11px 12px; border-bottom: 1px solid var(--vp-c-divider); vertical-align: middle; }
.etable tr:last-child td { border-bottom: none; }
.etable .num { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
.efmt { display: block; font-weight: 650; }
.efixture { display: block; margin-top: 2px; color: var(--vp-c-text-3); font-size: 11px; white-space: nowrap; }
.ebar-col { width: 23%; min-width: 180px; }
.ebar-line { display: flex; align-items: center; gap: 8px; }
.ebar-track { flex: 1; height: 7px; border-radius: 999px; background: var(--vp-c-default-soft); overflow: hidden; }
.ebar-fill { height: 100%; border-radius: inherit; background: linear-gradient(90deg, #f59e0b, #ec4899); }
.ebar-value { width: 78px; text-align: right; font-size: 12px; font-variant-numeric: tabular-nums; white-space: nowrap; }
.erealtime { display: inline-flex; flex-direction: column; align-items: flex-end; gap: 3px; }
.emin-track { width: 64px; height: 3px; border-radius: 999px; background: var(--vp-c-default-soft); overflow: hidden; }
.emin-fill { height: 100%; border-radius: inherit; background: #14b8a6; }
.zero { display: inline-block; min-width: 20px; padding: 1px 6px; border-radius: 999px; background: rgba(16, 185, 129, 0.12); color: #059669; font-weight: 700; text-align: center; }
.dark .zero { color: #34d399; }
.emem-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.emem-grid .good { border-color: rgba(16, 185, 129, 0.35); }
.emem-grid .good strong { color: #059669; }
.dark .emem-grid .good strong { color: #34d399; }
@media (max-width: 860px) {
  .estat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .elat-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .emem-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 520px) {
  .estat-grid, .emem-grid { grid-template-columns: 1fr; }
}
</style>
