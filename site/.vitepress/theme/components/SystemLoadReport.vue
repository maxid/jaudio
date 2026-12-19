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
const mib = bytes => `${nf(bytes / 1024 / 1024, 1)} MiB`
const gib = bytes => `${nf(bytes / 1024 ** 3, 1)} GiB`
const loadTriple = values => values.slice(0, 3).map(value => nf(value, 2)).join(' / ')
const loadRange = (min, max) => `${nf(min, 2)} – ${nf(max, 2)}`

const decodeEight = concurrency.configs.find(item => item.threads === 8) || concurrency.configs[concurrency.configs.length - 1]
const encodeEight = encodeConcurrency.configs.find(item => item.threads === 8) || encodeConcurrency.configs[encodeConcurrency.configs.length - 1]
const sharedDecode = concurrency.sharedEngine
const sharedEncode = encodeConcurrency.sharedEngine
</script>

<template>
  <div class="load-report">
    <div class="lrun-meta">
      <span>{{ t('采样时间', 'Sampled') }}: {{ env.generatedAt }}</span>
      <span>{{ t('采样周期', 'Interval') }}: {{ env.benchmarkConfig.samplerIntervalMs }} ms</span>
      <span>{{ t('解码阶段采样点', 'Decode samples') }}: {{ stress.system.samples }}</span>
      <span>{{ t('编码阶段采样点', 'Encode samples') }}: {{ encodeStress.system.samples }}</span>
    </div>

    <h3>{{ t('测试环境', 'Test environment') }}</h3>
    <div class="env-grid">
      <div><span>CPU</span><strong>{{ env.cpuModel }}</strong><small>{{ env.logicalProcessors }} {{ t('逻辑核', 'logical CPUs') }} · {{ env.osArch }}</small></div>
      <div><span>{{ t('物理内存', 'Physical memory') }}</span><strong>{{ gib(env.physicalMemoryBytes) }}</strong><small>{{ nf(env.physicalMemoryBytes, 0) }} bytes</small></div>
      <div><span>{{ t('操作系统', 'Operating system') }}</span><strong>{{ env.osName }} {{ env.osVersion }}</strong><small>{{ t('内核架构', 'kernel arch') }} {{ env.osArch }}</small></div>
      <div><span>Java / JVM</span><strong>JDK {{ env.javaVersion }}</strong><small>{{ env.javaVendor }} · {{ env.javaVm }}</small></div>
      <div><span>JavaScript / WASM</span><strong>V8 {{ env.v8Version }}</strong><small>Javet {{ env.javetVersion }} · JDK 17</small></div>
      <div><span>{{ t('编解码后端', 'Codec backends') }}</span><strong>@audio/decode {{ env.upstreamVersion }}</strong><small>@audio/encode {{ env.encodeUpstream.version }} · jaudio {{ env.jaudioVersion }}</small></div>
    </div>

    <h3>{{ t('主机负载均值（1 / 5 / 15 分钟）', 'Host load averages (1 / 5 / 15 min)') }}</h3>
    <div class="load-grid">
      <div class="load-card">
        <span class="load-label">{{ t('解码压测前', 'Before decode stress') }}</span>
        <strong>{{ loadTriple(stress.loadAveragesBefore) }}</strong>
        <small>{{ t('来自 uptime', 'from uptime') }}</small>
      </div>
      <div class="load-card load-card--teal">
        <span class="load-label">{{ t('解码压测期间（1 分钟均值）', 'During decode stress (1m avg)') }}</span>
        <strong>{{ loadRange(stress.system.avgLoad1m, stress.system.maxLoad1m) }}</strong>
        <small>{{ t('均值 – 峰值 · 250 ms JMX 采样', 'avg – max · 250 ms JMX samples') }}</small>
      </div>
      <div class="load-card">
        <span class="load-label">{{ t('解码压测后', 'After decode stress') }}</span>
        <strong>{{ loadTriple(stress.loadAveragesAfter) }}</strong>
        <small>{{ t('并发压测开始前同为该值', 'also before decode concurrency') }}</small>
      </div>
      <div class="load-card">
        <span class="load-label">{{ t('编码压测前', 'Before encode stress') }}</span>
        <strong>{{ loadTriple(encodeStress.loadAveragesBefore) }}</strong>
        <small>{{ t('来自 uptime', 'from uptime') }}</small>
      </div>
      <div class="load-card load-card--amber">
        <span class="load-label">{{ t('编码压测期间（1 分钟均值）', 'During encode stress (1m avg)') }}</span>
        <strong>{{ loadRange(encodeStress.system.avgLoad1m, encodeStress.system.maxLoad1m) }}</strong>
        <small>{{ t('均值 – 峰值 · 当时背景负载升高', 'avg – max · host background load rose') }}</small>
      </div>
      <div class="load-card">
        <span class="load-label">{{ t('编码压测后', 'After encode stress') }}</span>
        <strong>{{ loadTriple(encodeStress.loadAveragesAfter) }}</strong>
        <small>{{ t('来自 uptime', 'from uptime') }}</small>
      </div>
    </div>
    <p class="lnote">{{ t(
      `主机共 ${env.logicalProcessors} 个逻辑核，是一台运行其他任务的共享开发机。解码压测时 1 分钟负载从约 ${nf(stress.loadAveragesBefore[0], 1)} 起伏；到编码压测阶段，主机背景负载升至约 16–20，而 JVM 进程仍只占整机容量约 ${nf(encodeStress.system.avgProcessCpuPercent, 1)}%。因此编码吞吐（尤其 8 并发）受到同机其他工作的明显影响，绝对值更适合作为同一环境下的趋势参考。`,
      `The host is a shared ${env.logicalProcessors}-logical-CPU development machine with other workloads. Decode stress saw 1-minute load fluctuating from about ${nf(stress.loadAveragesBefore[0], 1)}; by the encode phase background load had risen to roughly 16–20 while the JVM process still averaged about ${nf(encodeStress.system.avgProcessCpuPercent, 1)}% of total capacity. Encode throughput, especially at eight engines, was therefore noticeably affected by co-tenant work; treat absolute values as trends within this shared environment.`
    ) }}</p>

    <h3>{{ t('CPU 利用率采样', 'Sampled CPU utilisation') }}</h3>
    <div class="cpu-grid">
      <div class="cpu-card">
        <span class="cpu-tag cpu-tag--decode">{{ t('解码压测 · 单引擎', 'Decode stress · one engine') }}</span>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('主机 CPU 均值 / 峰值', 'Host CPU average / peak') }}</span><strong>{{ nf(stress.system.avgSystemCpuPercent, 1) }}% / {{ nf(stress.system.maxSystemCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--host" :style="{ width: stress.system.maxSystemCpuPercent + '%' }"></div></div>
        </div>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('JVM 进程均值 / 峰值', 'JVM process average / peak') }}</span><strong>{{ nf(stress.system.avgProcessCpuPercent, 1) }}% / {{ nf(stress.system.maxProcessCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--jvm" :style="{ width: stress.system.maxProcessCpuPercent + '%' }"></div></div>
        </div>
        <small>{{ nf(stress.system.samples, 0) }} {{ t('个采样点 · JVM 均值约占整机 ', 'samples · JVM average is about ') }}{{ nf(stress.system.avgProcessCpuPercent, 1) }}% {{ t('CPU 容量', 'of total CPU capacity') }}</small>
      </div>
      <div class="cpu-card cpu-card--amber">
        <span class="cpu-tag cpu-tag--encode">{{ t('编码压测 · 单引擎', 'Encode stress · one engine') }}</span>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('主机 CPU 均值 / 峰值', 'Host CPU average / peak') }}</span><strong>{{ nf(encodeStress.system.avgSystemCpuPercent, 1) }}% / {{ nf(encodeStress.system.maxSystemCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--host" :style="{ width: encodeStress.system.maxSystemCpuPercent + '%' }"></div></div>
        </div>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('JVM 进程均值 / 峰值', 'JVM process average / peak') }}</span><strong>{{ nf(encodeStress.system.avgProcessCpuPercent, 1) }}% / {{ nf(encodeStress.system.maxProcessCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--encode" :style="{ width: encodeStress.system.maxProcessCpuPercent + '%' }"></div></div>
        </div>
        <small>{{ nf(encodeStress.system.samples, 0) }} {{ t('个采样点 · 期间主机 1 分钟负载均值 ', 'samples · average host 1m load during run ') }}{{ nf(encodeStress.system.avgLoad1m, 2) }}</small>
      </div>
      <div class="cpu-card cpu-card--accent">
        <span class="cpu-tag cpu-tag--decode">{{ t('解码并发 · 8 线程独立引擎', 'Decode concurrency · 8 independent engines') }}</span>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('主机 CPU 均值 / 峰值', 'Host CPU average / peak') }}</span><strong>{{ nf(decodeEight.avgSystemCpuPercent, 1) }}% / {{ nf(decodeEight.maxSystemCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--host" :style="{ width: decodeEight.avgSystemCpuPercent + '%' }"></div></div>
        </div>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('JVM 进程均值 / 峰值', 'JVM process average / peak') }}</span><strong>{{ nf(decodeEight.avgProcessCpuPercent, 1) }}% / {{ nf(decodeEight.maxProcessCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--jvm" :style="{ width: decodeEight.maxProcessCpuPercent + '%' }"></div></div>
        </div>
        <small>{{ nf(decodeEight.avgProcessCpuPercent, 1) }}% {{ t('整机容量 ≈ ', 'of total capacity ≈ ') }}{{ nf(decodeEight.avgProcessCpuPercent / 100 * env.logicalProcessors, 1) }} {{ t('个逻辑核当量', 'logical-core equivalents') }}</small>
      </div>
      <div class="cpu-card cpu-card--amber">
        <span class="cpu-tag cpu-tag--encode">{{ t('编码并发 · 8 线程独立引擎', 'Encode concurrency · 8 independent engines') }}</span>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('主机 CPU 均值 / 峰值', 'Host CPU average / peak') }}</span><strong>{{ nf(encodeEight.avgSystemCpuPercent, 1) }}% / {{ nf(encodeEight.maxSystemCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--host" :style="{ width: encodeEight.avgSystemCpuPercent + '%' }"></div></div>
        </div>
        <div class="meter-row">
          <div class="meter-head"><span>{{ t('JVM 进程均值 / 峰值', 'JVM process average / peak') }}</span><strong>{{ nf(encodeEight.avgProcessCpuPercent, 1) }}% / {{ nf(encodeEight.maxProcessCpuPercent, 1) }}%</strong></div>
          <div class="meter"><div class="meter-fill meter-fill--encode" :style="{ width: encodeEight.maxProcessCpuPercent + '%' }"></div></div>
        </div>
        <small>{{ nf(encodeEight.avgProcessCpuPercent, 1) }}% {{ t('整机容量 ≈ ', 'of total capacity ≈ ') }}{{ nf(encodeEight.avgProcessCpuPercent / 100 * env.logicalProcessors, 1) }} {{ t('个逻辑核当量 · 共享主机上其他负载也占用 CPU', 'logical-core equivalents; co-tenant work also consumes CPU') }}</small>
      </div>
    </div>

    <div class="ltable-wrap">
      <table class="ltable">
        <thead>
          <tr>
            <th>{{ t('负载与并发配置', 'Workload / concurrency') }}</th>
            <th class="num">{{ t('JVM 进程 CPU 均值', 'JVM CPU avg') }}</th>
            <th class="num">{{ t('JVM 进程 CPU 峰值', 'JVM CPU peak') }}</th>
            <th class="num">{{ t('主机 CPU 均值', 'Host CPU avg') }}</th>
            <th class="num">{{ t('主机 CPU 峰值', 'Host CPU peak') }}</th>
            <th class="num">{{ t('期间主机 1 分钟负载均值', 'Avg host 1m load during') }}</th>
          </tr>
        </thead>
        <tbody>
          <tr class="group-row"><td colspan="6">{{ t('解码（FLAC）', 'Decode (FLAC)') }}</td></tr>
          <tr v-for="item in concurrency.configs" :key="'d' + item.threads">
            <td><strong>{{ item.threads }}</strong> {{ t('线程 / 独立引擎', 'threads / engines') }}</td>
            <td class="num">{{ nf(item.avgProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.maxProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.avgSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.maxSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.avgLoad1mDuring, 2) }}</td>
          </tr>
          <tr>
            <td><strong>8</strong> {{ t('线程 / 共享单引擎', 'threads / shared engine') }}</td>
            <td class="num">{{ nf(sharedDecode.system.avgProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(sharedDecode.system.maxProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(sharedDecode.system.avgSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(sharedDecode.system.maxSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(sharedDecode.system.avgLoad1m, 2) }}</td>
          </tr>
          <tr class="group-row group-row--encode"><td colspan="6">{{ t('编码（FLAC）', 'Encode (FLAC)') }}</td></tr>
          <tr v-for="item in encodeConcurrency.configs" :key="'e' + item.threads">
            <td><strong>{{ item.threads }}</strong> {{ t('线程 / 独立引擎', 'threads / engines') }}</td>
            <td class="num">{{ nf(item.avgProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.maxProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.avgSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.maxSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(item.avgLoad1mDuring, 2) }}</td>
          </tr>
          <tr>
            <td><strong>8</strong> {{ t('线程 / 共享单引擎', 'threads / shared engine') }}</td>
            <td class="num">{{ nf(sharedEncode.system.avgProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(sharedEncode.system.maxProcessCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(sharedEncode.system.avgSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(sharedEncode.system.maxSystemCpuPercent, 1) }}%</td>
            <td class="num">{{ nf(sharedEncode.system.avgLoad1m, 2) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p class="lnote">{{ t(
      'JVM 进程 CPU 百分比是相对整台机器全部逻辑处理能力的占比，而不是“单核跑满 = 100%”；在 10 逻辑核上，10% 约等于 1 个核当量。短时并发轮次仅包含数个 250 ms 样本，表中均值适合观察趋势，不应视为精密测量。',
      'JVM process CPU is a share of all logical CPU capacity on the host, not “100% = one busy core”. On 10 logical CPUs, 10% is roughly one core equivalent. Short concurrency rounds contain only a few 250 ms samples, so these averages show trends rather than precision measurements.'
    ) }}</p>

    <h3>{{ t('JVM 堆与内存', 'JVM heap and memory') }}</h3>
    <div class="mem-block">
      <h4>{{ t('解码压力测试', 'Decode stress') }}</h4>
      <div class="mem-grid">
        <div><span>{{ t('开始时堆占用', 'Heap at start') }}</span><strong>{{ mib(stress.memory.heapUsedStartBytes) }}</strong></div>
        <div><span>{{ t('结束时堆占用', 'Heap at end') }}</span><strong>{{ mib(stress.memory.heapUsedEndBytes) }}</strong></div>
        <div><span>{{ t('采样期间堆峰值', 'Sampled heap peak') }}</span><strong>{{ mib(stress.system.maxHeapUsedBytes) }}</strong></div>
        <div class="good"><span>{{ t('显式 GC 后堆占用', 'Heap after explicit GC') }}</span><strong>{{ mib(stress.memory.heapUsedAfterGcBytes) }}</strong></div>
      </div>
    </div>
    <div class="mem-block">
      <h4>{{ t('编码压力测试', 'Encode stress') }}</h4>
      <div class="mem-grid">
        <div><span>{{ t('开始时堆占用', 'Heap at start') }}</span><strong>{{ mib(encodeStress.memory.heapUsedStartBytes) }}</strong></div>
        <div><span>{{ t('结束时堆占用', 'Heap at end') }}</span><strong>{{ mib(encodeStress.memory.heapUsedEndBytes) }}</strong></div>
        <div><span>{{ t('采样期间堆峰值', 'Sampled heap peak') }}</span><strong>{{ mib(encodeStress.system.maxHeapUsedBytes) }}</strong></div>
        <div class="good"><span>{{ t('显式 GC 后堆占用', 'Heap after explicit GC') }}</span><strong>{{ mib(encodeStress.memory.heapUsedAfterGcBytes) }}</strong></div>
      </div>
    </div>
    <p class="lnote">{{ t(
      '两组压力测试结束时堆占用均在 140–290 MiB 之间；显式 GC 后分别回落到约 9 MiB 与 9 MiB，低于各组开始前的水平。该指标仅反映 JVM 堆，不包含 V8 Isolate、WASM 线性内存和原生库的常驻内存；macOS 沙箱下也未采集进程 RSS。',
      'The JVM heap ended both stress runs between roughly 140 and 290 MiB; after explicit GC it fell back to about 9 MiB in each, below the starting level. This metric covers only the JVM heap, not V8 isolate/WASM linear memory or native library residency; process RSS was not collected under the macOS sandbox.'
    ) }}</p>
  </div>
</template>

<style scoped>
.load-report { margin: 24px 0 8px; }
.lrun-meta { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 20px; }
.lrun-meta span { padding: 4px 10px; border-radius: 999px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); color: var(--vp-c-text-2); font-size: 12px; font-variant-numeric: tabular-nums; }
h3 { margin: 30px 0 12px; font-size: 19px; letter-spacing: -0.01em; }
h4 { margin: 16px 0 8px; font-size: 14px; color: var(--vp-c-text-2); }
.env-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.env-grid > div { display: flex; flex-direction: column; gap: 4px; padding: 14px 16px; border-radius: 12px; background: var(--vp-c-bg-soft); border: 1px solid var(--vp-c-divider); min-width: 0; }
.env-grid span { color: var(--vp-c-text-2); font-size: 11px; font-weight: 650; letter-spacing: 0.05em; text-transform: uppercase; }
.env-grid strong { font-size: 15px; line-height: 1.35; overflow-wrap: anywhere; }
.env-grid small { color: var(--vp-c-text-2); font-size: 11px; overflow-wrap: anywhere; }
.load-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.load-card { display: flex; flex-direction: column; gap: 5px; padding: 15px; border-radius: 12px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); min-width: 0; }
.load-card--teal { border-color: rgba(20, 184, 166, 0.4); background: linear-gradient(145deg, rgba(20, 184, 166, 0.08), var(--vp-c-bg-soft)); }
.load-card--amber { border-color: rgba(245, 158, 11, 0.4); background: linear-gradient(145deg, rgba(245, 158, 11, 0.08), var(--vp-c-bg-soft)); }
.load-label { color: var(--vp-c-text-2); font-size: 11px; font-weight: 650; text-transform: uppercase; letter-spacing: 0.04em; }
.load-card strong { font-size: 17px; line-height: 1.35; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.load-card > small { color: var(--vp-c-text-2); font-size: 11px; }
.cpu-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.cpu-card { padding: 18px; border-radius: 14px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); display: flex; flex-direction: column; gap: 12px; }
.cpu-card--accent { border-color: rgba(20, 184, 166, 0.35); }
.cpu-card--amber { border-color: rgba(245, 158, 11, 0.38); }
.cpu-tag { font-size: 12px; font-weight: 700; letter-spacing: 0.03em; }
.cpu-tag--decode { color: var(--vp-c-brand-1); }
.dark .cpu-tag--decode { color: var(--vp-c-brand-3); }
.cpu-tag--encode { color: #b45309; }
.dark .cpu-tag--encode { color: #fbbf24; }
.meter-row { display: flex; flex-direction: column; gap: 6px; }
.meter-head { display: flex; justify-content: space-between; gap: 10px; font-size: 12px; color: var(--vp-c-text-2); }
.meter-head strong { color: var(--vp-c-text-1); font-variant-numeric: tabular-nums; white-space: nowrap; }
.meter { height: 8px; border-radius: 999px; background: var(--vp-c-default-soft); overflow: hidden; }
.meter-fill { height: 100%; border-radius: inherit; }
.meter-fill--host { background: linear-gradient(90deg, #f59e0b, #ef4444); }
.meter-fill--jvm { background: linear-gradient(90deg, var(--vp-c-brand-3), #6366f1); }
.meter-fill--encode { background: linear-gradient(90deg, #f59e0b, #ec4899); }
.cpu-card > small { color: var(--vp-c-text-2); font-size: 11px; line-height: 1.6; }
.lnote { color: var(--vp-c-text-2); font-size: 13px; line-height: 1.75; }
.ltable-wrap { overflow-x: auto; margin-top: 16px; border-radius: 14px; border: 1px solid var(--vp-c-divider); background: var(--vp-c-bg-soft); }
.ltable { width: 100%; min-width: 800px; border-collapse: collapse; font-size: 13px; }
.ltable th { padding: 11px 12px; text-align: left; color: var(--vp-c-text-2); font-size: 11px; letter-spacing: 0.04em; text-transform: uppercase; border-bottom: 1px solid var(--vp-c-divider); white-space: nowrap; }
.ltable td { padding: 12px; border-bottom: 1px solid var(--vp-c-divider); white-space: nowrap; }
.ltable .num { text-align: right; font-variant-numeric: tabular-nums; }
.ltable tr.group-row td { padding: 7px 12px; background: rgba(20, 184, 166, 0.07); color: var(--vp-c-brand-1); font-size: 11px; font-weight: 750; letter-spacing: 0.07em; text-transform: uppercase; }
.ltable tr.group-row--encode td { background: rgba(245, 158, 11, 0.09); color: #b45309; }
.dark .ltable tr.group-row--encode td { color: #fbbf24; }
.mem-block { margin-top: 8px; }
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
