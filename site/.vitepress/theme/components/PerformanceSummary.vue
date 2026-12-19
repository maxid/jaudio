<script setup>
import { computed } from 'vue'
import env from '../../data/environment.json'
import stress from '../../data/stress-results.json'
import concurrency from '../../data/concurrency-results.json'
import encodeStress from '../../data/encode-stress-results.json'
import encodeConcurrency from '../../data/encode-concurrency-results.json'

const props = defineProps({ lang: { type: String, default: 'zh' } })
const isEn = computed(() => props.lang === 'en')
const t = (zh, en) => (isEn.value ? en : zh)
const nf = (value, digits = 1) => new Intl.NumberFormat(isEn.value ? 'en-US' : 'zh-CN', {
  minimumFractionDigits: digits,
  maximumFractionDigits: digits
}).format(value)

const eight = concurrency.configs.find(item => item.threads === 8) || concurrency.configs[concurrency.configs.length - 1]
const eightEncode = encodeConcurrency.configs.find(item => item.threads === 8) || encodeConcurrency.configs[encodeConcurrency.configs.length - 1]
const gib = env.physicalMemoryBytes / 1024 ** 3
</script>

<template>
  <div class="perf-summary">
    <div class="perf-card perf-card--accent">
      <div class="perf-kicker">{{ t('解码 · 混合压力测试', 'Decode · mixed stress') }}</div>
      <div class="perf-value">{{ nf(stress.mixed.decodesPerSecond, 0) }}<small> decodes/s</small></div>
      <p>{{ t(
        `连续 ${nf(stress.mixed.durationMs / 1000, 0)} 秒轮转解码 16 种格式，${nf(stress.mixed.decodes, 0)} 次调用零错误，折合实时播放 ${nf(stress.mixed.audioSecondsPerSecond, 0)}×。`,
        `A ${nf(stress.mixed.durationMs / 1000, 0)}-second round-robin run across 16 formats: ${nf(stress.mixed.decodes, 0)} decodes, zero errors, ${nf(stress.mixed.audioSecondsPerSecond, 0)}× realtime audio.`
      ) }}</p>
      <div class="perf-foot">
        <span>p50 {{ nf(stress.mixed.p50LatencyMs, 2) }} ms</span>
        <span>p99 {{ nf(stress.mixed.p99LatencyMs, 2) }} ms</span>
      </div>
    </div>

    <div class="perf-card perf-card--amber">
      <div class="perf-kicker">{{ t('编码 · 混合压力测试', 'Encode · mixed stress') }}</div>
      <div class="perf-value">{{ nf(encodeStress.mixed.encodesPerSecond, 0) }}<small> encodes/s</small></div>
      <p>{{ t(
        `连续 ${nf(encodeStress.mixed.durationMs / 1000, 0)} 秒轮转编码 10 种格式，${nf(encodeStress.mixed.encodes, 0)} 次编码零错误，折合实时处理 ${nf(encodeStress.mixed.audioSecondsPerSecond, 0)}× 输入音频。`,
        `A ${nf(encodeStress.mixed.durationMs / 1000, 0)}-second round-robin encode across 10 formats: ${nf(encodeStress.mixed.encodes, 0)} encodes, zero errors, ${nf(encodeStress.mixed.audioSecondsPerSecond, 0)}× realtime input audio.`
      ) }}</p>
      <div class="perf-foot">
        <span>p50 {{ nf(encodeStress.mixed.p50LatencyMs, 2) }} ms</span>
        <span>p99 {{ nf(encodeStress.mixed.p99LatencyMs, 2) }} ms</span>
      </div>
    </div>

    <div class="perf-card">
      <div class="perf-kicker">{{ t('解码 · 多引擎并发', 'Decode · concurrent throughput') }}</div>
      <div class="perf-value">{{ nf(eight.medianDecodesPerSecond, 0) }}<small> decodes/s</small></div>
      <p>{{ t(
        `8 个独立引擎并行解码 FLAC，相比单引擎加速 ${nf(eight.speedup, 2)}×；全部轮次零错误。`,
        `Eight independent engines decoding FLAC in parallel reached ${nf(eight.speedup, 2)}× the single-engine throughput, with zero errors.`
      ) }}</p>
      <div class="perf-foot">
        <span>{{ t('并发扩展', 'Scaling') }} {{ nf(eight.speedup, 2) }}×</span>
        <span>{{ t('效率', 'Efficiency') }} {{ nf(eight.efficiencyPercent, 1) }}%</span>
      </div>
    </div>

    <div class="perf-card perf-card--amber">
      <div class="perf-kicker">{{ t('编码 · 多引擎并发', 'Encode · concurrent throughput') }}</div>
      <div class="perf-value">{{ nf(eightEncode.medianEncodesPerSecond, 0) }}<small> encodes/s</small></div>
      <p>{{ t(
        `8 个独立引擎并行 FLAC 编码，相比单引擎加速 ${nf(eightEncode.speedup, 2)}×，全部轮次零错误。`,
        `Eight independent engines encoding FLAC in parallel reached ${nf(eightEncode.speedup, 2)}× single-engine throughput, with zero errors.`
      ) }}</p>
      <div class="perf-foot">
        <span>{{ t('加速', 'Scaling') }} {{ nf(eightEncode.speedup, 2) }}×</span>
        <span>{{ t('效率', 'Efficiency') }} {{ nf(eightEncode.efficiencyPercent, 1) }}%</span>
      </div>
    </div>

    <div class="perf-card">
      <div class="perf-kicker">{{ t('测试期间系统负载', 'Host load during tests') }}</div>
      <div class="perf-value">{{ nf(stress.system.avgLoad1m, 2) }}<small> {{ t('解码压测 1 分钟负载均值', 'decode-stress avg 1m load') }}</small></div>
      <p>{{ t(
        `${env.logicalProcessors} 个逻辑核的共享开发机。解码压测期间主机 CPU 采样均值 ${nf(stress.system.avgSystemCpuPercent, 1)}%、JVM 进程均值 ${nf(stress.system.avgProcessCpuPercent, 1)}%；编码压测期间 JVM 进程均值 ${nf(encodeStress.system.avgProcessCpuPercent, 1)}%。`,
        `Shared ${env.logicalProcessors}-logical-CPU development host. During decode stress the sampled host CPU averaged ${nf(stress.system.avgSystemCpuPercent, 1)}% and the JVM process ${nf(stress.system.avgProcessCpuPercent, 1)}%; during encode stress the JVM process averaged ${nf(encodeStress.system.avgProcessCpuPercent, 1)}%.`
      ) }}</p>
      <div class="perf-foot">
        <span>{{ t('解码采样', 'Decode samples') }} {{ nf(stress.system.samples, 0) }}</span>
        <span>{{ t('编码采样', 'Encode samples') }} {{ nf(encodeStress.system.samples, 0) }}</span>
      </div>
    </div>

    <div class="perf-card">
      <div class="perf-kicker">{{ t('实测环境', 'Measured on') }}</div>
      <div class="perf-value perf-value--small">{{ env.cpuModel }}</div>
      <p>{{ t(
        `${env.logicalProcessors} 逻辑核 / ${nf(gib, 0)} GiB 内存 / macOS ${env.osVersion}。JDK ${env.javaVersion}，Javet ${env.javetVersion}，V8 ${env.v8Version}。`,
        `${env.logicalProcessors} logical CPUs / ${nf(gib, 0)} GiB RAM / macOS ${env.osVersion}. JDK ${env.javaVersion}, Javet ${env.javetVersion}, V8 ${env.v8Version}.`
      ) }}</p>
      <div class="perf-foot">
        <span>jaudio {{ env.jaudioVersion }}</span>
        <span>@audio/decode {{ env.upstreamVersion }}</span>
        <span>@audio/encode {{ env.encodeUpstream.version }}</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.perf-summary {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  margin: 28px 0 12px;
}

.perf-card {
  position: relative;
  overflow: hidden;
  padding: 22px 22px 18px;
  border: 1px solid var(--vp-c-divider);
  border-radius: 16px;
  background:
    radial-gradient(120% 120% at 100% 0%, rgba(20, 184, 166, 0.09), transparent 48%),
    var(--vp-c-bg-soft);
  transition: border-color 0.25s ease, transform 0.25s ease;
}

.perf-card:hover {
  border-color: var(--vp-c-brand-2);
  transform: translateY(-2px);
}

.perf-card--accent {
  border-color: color-mix(in srgb, var(--vp-c-brand-2) 42%, var(--vp-c-divider));
  background:
    radial-gradient(120% 130% at 100% 0%, rgba(99, 102, 241, 0.16), transparent 50%),
    linear-gradient(145deg, rgba(20, 184, 166, 0.12), var(--vp-c-bg-soft) 60%);
}

.perf-card--amber {
  background:
    radial-gradient(120% 130% at 100% 0%, rgba(245, 158, 11, 0.12), transparent 52%),
    var(--vp-c-bg-soft);
}

.perf-card--amber .perf-kicker {
  color: #b45309;
}

.dark .perf-card--amber .perf-kicker {
  color: #fbbf24;
}

.perf-kicker {
  margin-bottom: 10px;
  color: var(--vp-c-brand-1);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.dark .perf-kicker {
  color: var(--vp-c-brand-3);
}

.perf-value {
  color: var(--vp-c-text-1);
  font-size: clamp(28px, 4vw, 38px);
  font-weight: 750;
  letter-spacing: -0.035em;
  line-height: 1.08;
}

.perf-value--small {
  font-size: clamp(23px, 3vw, 30px);
}

.perf-value small {
  color: var(--vp-c-text-2);
  font-size: 14px;
  font-weight: 500;
  letter-spacing: 0;
}

.perf-card p {
  margin: 12px 0 18px;
  color: var(--vp-c-text-2);
  font-size: 14px;
  line-height: 1.65;
}

.perf-foot {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.perf-foot span {
  padding: 3px 9px;
  border: 1px solid var(--vp-c-divider);
  border-radius: 999px;
  background: var(--vp-c-bg);
  color: var(--vp-c-text-2);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

@media (max-width: 720px) {
  .perf-summary {
    grid-template-columns: 1fr;
  }
}
</style>
