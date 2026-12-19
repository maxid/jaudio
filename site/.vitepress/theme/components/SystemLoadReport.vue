<script setup>
import { computed } from 'vue'
import env from '../../data/environment.json'
import stress from '../../data/stress-results.json'
import concurrency from '../../data/concurrency-results.json'

const props = defineProps({ lang: { type: String, default: 'zh' } })
const isEn = computed(() => props.lang === 'en')
const t = (zh, en) => (isEn.value ? en : zh)
const nf = (value, digits = 1) => new Intl.NumberFormat(isEn.value ? 'en-US' : 'zh-CN', {
  minimumFractionDigits: digits,
  maximumFractionDigits: digits
}).format(value)
const mib = bytes => `${nf(bytes / 1024 / 1024, 1)} MiB`
const gib = bytes => `${nf(bytes / 1024 ** 3, 1)} GiB`
const loadTriple = values => values.map(value => nf(value, 2)).join(' / ')
const share = (a, b) => `${nf((a / b) * 100, 1)}%`

const eight = concurrency.configs.find(item => item.threads === 8) || concurrency.configs[concurrency.configs.length - 1]
const shared = concurrency.sharedEngine
const peakHeap = stress.system.maxHeapUsedBytes
</script>

<template>
  <div class="load-report">
    <div class="lrun-meta">
      <span>{{ t('采样时间', 'Sampled') }}: {{ env.generatedAt }}</span>
      <span>{{ t('采样周期', 'Interval') }}: {{ env.benchmarkConfig.samplerIntervalMs }} ms</span>
      <span>{{ t('压力阶段采样点', 'Stress samples') }}: {{ stress.system.samples }}</span>
    </div>

    <h3>{{ t('测试环境', 'Test environment') }}</h3>
    <div class="env-grid">
      <div><span>CPU</span><strong>{{ env.cpuModel }}</strong><small>{{ env.logicalProcessors }} {{ t('逻辑核', 'logical CPUs') }} · {{ env.osArch }}</small></div>
      <div><span>{{ t('物理内存', 'Physical memory') }}</span><strong>{{ gib(env.physicalMemoryBytes) }}</strong><small>{{ nf(env.physicalMemoryBytes, 0) }} bytes</small></div>
      <div><span>{{ t('操作系统', 'Operating system') }}</span><strong>{{ env.osName }} {{ env.osVersion }}</strong><small>{{ t('内核架构', 'kernel arch') }} {{ env.osArch }}</small></div>
      <div><span>Java / JVM</span><strong>JDK {{ env.javaVersion }}</strong><small>{{ env.javaVendor }} · {{ env.javaVm }}</small></div>
      <div><span>JavaScript / WASM</span><strong>V8 {{ env.v8Version }}</strong><small>Javet {{ env.javetVersion }} · JDK 17</small></div>
      <div><span>{{ t('解码后端', 'Decoder backend') }}</span><strong>@audio/decode {{ env.upstreamVersion }}</strong><small>jaudio {{ env.jaudioVersion }} · {{ env.upstreamCommit.slice(0, 8) }}</small></div>
    </div>

    <h3>{{ t('主机负载均值（1 / 5 / 15 分钟）', 'Host load averages (1 / 5 / 15 min)') }}</h3>
    <div class="load-grid">
      <div class="load-card">
        <span class="load-label">{{ t('压力测试前', 'Before stress') }}</span>
        <strong>{{ loadTriple(stress.loadAveragesBefore) }}</strong>
        <small>{{ t('来自 uptime', 'from uptime') }}</small>
      </div>
      <div class="load-card load-card--warn">
        <span class="load-label">{{ t('压力测试期间（1 分钟均值）', 'During stress (1m average)') }}</span>
        <strong>{{ nf(stress.system.avgLoad1m, 2) }} <small>avg</small> · {{ nf(stress.system.maxLoad1m, 2) }} <small>max</small></strong>
        <small>{{ t('250 ms JMX 采样', '250 ms JMX samples') }}</small>
      </div>
      <div class="load-card">
        <span class="load-label">{{ t('压力测试后', 'After stress') }}</span>
        <strong>{{ loadTriple(stress.loadAveragesAfter) }}</strong>
        <small>{{ t('并发测试前同为该值', 'also before concurrency') }}</small>
      </div>
      <div class="load-card">
        <span class="load-label">{{ t('并发测试后', 'After concurrency') }}</span>
        <strong>{{ loadTriple(concurrency.loadAveragesAfter) }}</strong>
        <small>{{ t('来自 uptime', 'from uptime') }}</small>
      </div>
    </div>
    <p class="lnote">{{ t(
      `主机共 ${env.logicalProcessors} 个逻辑核，测试开始时 1 分钟负载约 ${nf(stress.loadAveragesBefore[0], 1)}，说明共享开发机上还有其他工作负载；绝对吞吐会受其影响，但两组测试使用同一环境，便于观察压力下的稳定性与相对扩展趋势。`,
      `The host exposes ${env.logicalProcessors} logical CPUs and started with a 1-minute load average near ${nf(stress.loadAveragesBefore[0], 1)}, indicating other activity on this shared development machine. Absolute throughput is affected, but both suites ran in the same environment, making stability and relative scaling trends meaningful.`
    ) }}</p>

    <h3>{{ t('CPU 利用率采样', 'Sampled CPU utilisation') }}</h3>
    <div class="cpu-grid">
      <div class="cpu-card">
        <span class="cpu-tag">{{ t('压力测试 · 单引擎', 'Stress · one engine') }}</span>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('主机 CPU 均值', 'Host CPU average') }}</span><strong>{{ nf(stress.system.avgSystemCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--host" :style="{ width: stress.system.avgSystemCpuPercent + '%' }"></div></div>
        </div>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('主机 CPU 峰值', 'Host CPU peak') }}</span><strong>{{ nf(stress.system.maxSystemCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--host" :style="{ width: stress.system.maxSystemCpuPercent + '%' }"></div></div>
        </div>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('JVM 进程均值 / 峰值', 'JVM process average / peak') }}</span><strong>{{ nf(stress.system.avgProcessCpuPercent, 1) }}% / {{ nf(stress.system.maxProcessCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--jvm" :style="{ width: stress.system.maxProcessCpuPercent + '%' }"></div></div>
        </div>
        <small>{{ nf(stress.system.samples, 0) }} {{ t('个采样点 · 约占 ', 'samples · about ') }}{{ share(stress.system.avgProcessCpuPercent, 100) }} {{ t('整机 CPU 容量', 'of total logical CPU capacity') }}</small>
      </div>
      <div class="cpu-card cpu-card--accent">
        <span class="cpu-tag">{{ t('并发测试 · 8 线程独立引擎', 'Concurrency · 8 independent engines') }}</span>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('主机 CPU 均值', 'Host CPU average') }}</span><strong>{{ nf(eight.avgSystemCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--host" :style="{ width: eight.avgSystemCpuPercent + '%' }"></div></div>
        </div>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('主机 CPU 峰值', 'Host CPU peak') }}</span><strong>{{ nf(eight.maxSystemCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--host" :style="{ width: eight.maxSystemCpuPercent + '%' }"></div></div>
        </div>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('JVM 进程均值 / 峰值', 'JVM process average / peak') }}</span><strong>{{ nf(eight.avgProcessCpuPercent, 1) }}% / {{ nf(eight.maxProcessCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--jvm" :style="{ width: eight.maxProcessCpuPercent + '%' }"></div></div>
        </div>
        <small>{{ nf(eight.avgProcessCpuPercent, 1) }}% {{ t('整机容量 ≈ ', 'of total capacity ≈ ') }}{{ nf(eight.avgProcessCpuPercent / 100 * env.logicalProcessors, 1) }} {{ t('个逻辑核当量；共享主机上其他负载也占用 CPU', 'logical-core equivalents; co-tenant work also consumes CPU') }}</small>
      </div>
    </div>

    <div class="ltable-wrap">
      <table class="ltable">
        <thead>
          <tr>
            <th>{{ t('并发配置', 'Concurrency') }}</th>
            <th class="num">{{ t('JVM 进程 CPU 均值', 'JVM CPU avg') }}</th>
            <th class="num">{{ t('JVM 进程 CPU 峰值', 'JVM CPU peak') }}</th>
            <th class="num">{{ t('主机 CPU 均值', 'Host CPU avg') }}</th>
            <th class="num">{{ t('主机 CPU 峰值', 'Host CPU peak') }}</th>
            <th class="num">{{ t('期间 1 分钟负载均值', 'Avg 1m load during') }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in concurrency.configs" :key="item.threads">
            <td><strong>{{ item.threads }}</strong> {{ t('线程 / 独立引擎', 'threads / engines') }}</td>
            <td class="num">{{ nf(item.avgProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.maxProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.avgSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.maxSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.avgLoad1mDuring, 2) }}</td>
          </tr>
          <tr>
            <td><strong>8</strong> {{ t('线程 / 共享单引擎', 'threads / shared engine') }}</td>
            <td class="num">{{ nf(shared.system.avgProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(shared.system.maxProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(shared.system.avgSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(shared.system.maxSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(shared.system.avgLoad1m, 2) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p class="lnote">{{ t(
      'JVM 进程 CPU 百分比是相对整台机器全部逻辑处理能力的占比，而不是“单核跑满 = 100%”；在 10 逻辑核上，10% 约等于 1 个核当量。短时并发轮次仅包含数个 250 ms 样本，表中均值适合观察趋势，不应视为精密测量。',
      'JVM process CPU is a share of all logical CPU capacity on the host, not “100% = one busy core”. On 10 logical CPUs, 10% is roughly one core equivalent. Short concurrency rounds contain only a few 250 ms samples, so these averages show trends rather than precision measurements.'
    ) }}</p>

    <h3>{{ t('JVM 堆与内存', 'JVM heap and memory') }}</h3>
    <div class="mem-grid">
      <div>
        <span>{{ t('压测开始时堆占用', 'Heap at start') }}</span>
        <strong>{{ mib(stress.memory.heapUsedStartBytes) }}</strong>
      </div>
      <div>
        <span>{{ t('压测结束时堆占用', 'Heap at end') }}</span>
        <strong>{{ mib(stress.memory.heapUsedEndBytes) }}</strong>
      </div>
      <div>
        <span>{{ t('采样期间堆峰值', 'Sampled heap peak') }}</span>
        <strong>{{ mib(peakHeap) }}</strong>
      </div>
      <div class="good">
        <span>{{ t('显式 GC 后堆占用', 'Heap after explicit GC') }}</span>
        <strong>{{ mib(stress.memory.heapUsedAfterGcBytes) }}</strong>
      </div>
    </div>
    <p class="lnote">{{ t(
      `压测期间共记录 ${nf(stress.system.samples, 0)} 个采样点。堆峰值来自混合负载进行中的高水位；显式 GC 后堆占用回落到 ${mib(stress.memory.heapUsedAfterGcBytes)}，低于压力开始前的 ${mib(stress.memory.heapUsedStartBytes)}。该指标仅反映 JVM 堆，不包含 V8 Isolate、WASM 线性内存和原生库的常驻内存；macOS 沙箱下也未采集进程 RSS。`,
      `The stress run recorded ${nf(stress.system.samples, 0)} samples. The heap peak is the high-water mark during mixed work; after explicit GC the heap fell to ${mib(stress.memory.heapUsedAfterGcBytes)}, below the ${mib(stress.memory.heapUsedStartBytes)} observed before the run. This metric covers the JVM heap only, not V8 Isolate/WASM linear memory or native library residency; process RSS was not collected under the macOS sandbox.`
    ) }}</p>
  </div>
</template>

<style scoped>
.load-report { margin: 24px 0 8px; }
.lrun-meta { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 20px; }
.lrun-meta span { padding: 4px 10px; border-radius: 999px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); color: var(--vp-c-text-2); font-size: 12px; font-variant-numeric: tabular-nums; }
h3 { margin: 30px 0 12px; font-size: 19px; letter-spacing: -0.01em; }
.env-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.env-grid > div { display: flex; flex-direction: column; gap: 4px; padding: 14px 16px; border-radius: 12px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); min-width: 0; }
.env-grid span { color: var(--vp-c-text-2); font-size: 11px; font-weight: 650; letter-spacing: 0.05em; text-transform: uppercase; }
.env-grid strong { font-size: 15px; line-height: 1.35; overflow-wrap: anywhere; }
.env-grid small { color: var(--vp-c-text-2); font-size: 11px; overflow-wrap: anywhere; }
.load-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.load-card { display: flex; flex-direction: column; gap: 5px; padding: 15px; border-radius: 12px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); min-width: 0; }
.load-card--warn { border-color: rgba(245, 158, 11, 0.4); background: linear-gradient(145deg, rgba(245, 158, 11, 0.08), var(--vp-c-bg-soft)); }
.load-label { color: var(--vp-c-text-2); font-size: 11px; font-weight: 650; text-transform: uppercase; letter-spacing: 0.04em; }
.load-card strong { font-size: 17px; line-height: 1.35; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.load-card strong small { font-size: 11px; color: var(--vp-c-text-2); font-weight: 500; }
.load-card > small { color: var(--vp-c-text-2); font-size: 11px; }
.cpu-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.cpu-card { padding: 18px; border-radius: 14px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); display: flex; flex-direction: column; gap: 12px; }
.cpu-card--accent { border-color: color-mix(in srgb, var(--vp-c-brand-2) 42%, var(--vp-c-divider)); }
.cpu-tag { font-size: 12px; font-weight: 700; color: var(--vp-c-brand-1); letter-spacing: 0.03em; }
.dark .cpu-tag { color: var(--vp-c-brand-3); }
.meter-row { display: flex; flex-direction: column; gap: 6px; }
.meter-head { display: flex; justify-content: space-between; gap: 10px; font-size: 12px; color: var(--vp-c-text-2); }
.meter-head strong { color: var(--vp-c-text-1); font-variant-numeric: tabular-nums; white-space: nowrap; }
.meter { height: 8px; border-radius: 999px; background: var(--vp-c-default-soft); overflow: hidden; }
.meter-fill { height: 100%; border-radius: inherit; }
.meter-fill--host { background: linear-gradient(90deg, #f59e0b, #ef4444); }
.meter-fill--jvm { background: linear-gradient(90deg, var(--vp-c-brand-3), #6366f1); }
.cpu-card > small { color: var(--vp-c-text-2); font-size: 11px; line-height: 1.6; }
.lnote { color: var(--vp-c-text-2); font-size: 13px; line-height: 1.75; }
.ltable-wrap { overflow-x: auto; margin-top: 16px; border-radius: 14px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); }
.ltable { width: 100%; min-width: 760px; border-collapse: collapse; font-size: 13px; }
.ltable th { padding: 11px 12px; text-align: left; color: var(--vp-c-text-2); font-size: 11px; letter-spacing: 0.04em; text-transform: uppercase; border-bottom: 1px solid var(--vp-c-divider); white-space: nowrap; }
.ltable td { padding: 12px; border-bottom: 1px solid var(--vp-c-divider); white-space: nowrap; }
.ltable tr:last-child td { border-bottom: none; }
.ltable .num { text-align: right; font-variant-numeric: tabular-nums; }
.mem-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.mem-grid > div { display: flex; flex-direction: column; gap: 4px; padding: 14px 16px; border-radius: 12px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); }
.mem-grid span { color: var(--vp-c-text-2); font-size: 11px; }
.mem-grid strong { font-size: 18px; font-variant-numeric: tabular-nums; }
.mem-grid .good { border-color: rgba(16, 185, 129, 0.35); }
.mem-grid .good strong { color: #059669; }
.dark .mem-grid .good strong { color: #34d399; }
@media (max-width: 860px) {
  .env-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .load-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .mem-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 620px) {
  .cpu-grid { grid-template-columns: 1fr; }
}
@media (max-width: 480px) {
  .env-grid, .load-grid, .mem-grid { grid-template-columns: 1fr; }
}
</style>
