---
title: 压力测试
description: jaudio 4.5.0 在解码 16 种格式与编码 10 种格式下的实测吞吐、延迟、完整性校验和 JVM 堆表现。
pageClass: wide-page
aside: false
---

# 压力测试

压力测试同时覆盖解码与编码：验证持续高频调用时吞吐和尾延迟是否稳定、每次输出是否仍然正确，以及堆内存能否在 GC 后回落。两侧测试各自使用一个 `JaudioEngine`，先逐格式预热与压测，再进行 15 秒轮转混合负载。

## 公共方法

- **逐格式阶段**：每种格式预热 3 次，然后以 2,000 ms 为时长持续调用；记录每次调用延迟。
- **混合阶段**：按固定顺序轮转该方向全部格式，持续 15,000 ms。
- **正确性检查**：解码每次验证采样率、声道数、帧数并比较首尾声道 PCM 指纹；编码每次比较规范格式名、精确输出字节数与完整字节哈希。Ogg Vorbis/Opus 带随机流序列号，编码侧改用稳定头部前缀 + 精确长度校验（详见编码结果说明）。
- **延迟定义**：p50/p95/p99/max 仅计 `decode`/`encode` 调用时间，不含事后校验；吞吐与实时倍速包含校验开销。
- **系统采样**：独立守护线程每 250 ms 读取 JVM 与主机 CPU、负载和堆指标；分组汇总与内存数据见[系统负载](/performance/system-load)。

## 解码压力实测

夹具为 `src/test/resources/fixtures` 的小型音频：WAV/MP3/FLAC/Ogg Vorbis/Opus/AIFF/CAF/QOA/AMR/GSM/WavPack/TTA/MPC/DSF/DFF/MOD，共 16 种。长度与复杂度不同，因此应同时看吞吐、实时倍速和延迟。

<StressReport lang="zh" />

### 解码观察

1. **JS 与 WASM 路径都在亚毫秒到数毫秒级**：纯 JS 的 WAV/AIFF/CAF 中位约 0.11–0.19 ms；TTA 为最重夹具，中位 3.66 ms，约 266.7 decodes/s。
2. **混合负载没有累积退化**：15 秒内 11,570 次解码全部通过，p50 1.009 ms、p99 3.856 ms；不同格式共用同一个 isolate 和已编译 WASM 缓存。
3. **JVM 堆在 GC 后回落**：解码压测结束堆约 282.1 MiB，显式 GC 后约 9.1 MiB，低于压测前约 15.9 MiB（堆占用随 GC 时机波动）。V8/WASM 原生内存不在该指标内。
4. **共享主机背景负载明显**：环境采样 1 分钟负载约 10.33，解码压测期间 JVM 进程平均只占整机 CPU 容量 10.7%。

## 编码压力实测

输入 PCM 来自 `tone.wav` 解码后的 48 kHz 双声道 0.30 秒样本（GSM 使用 8 kHz 单声道、2.0 秒的 `tone.gsm` 解码结果）。核心 10 个编码器全部参与；设置见组件上方说明：FLAC `compression=5`、Ogg `quality=5`、Opus/WebM `bitrate=96, application=audio`，其余默认。

<EncodeStressReport lang="zh" />

### 编码观察

1. **封装写入类编码器极快**：WAV 中位 0.109 ms、约 5,371 encodes/s；AIFF/CAF 约 0.36 ms。PCM 位深写入与容器封装在 JVM 内完成，没有进程间拷贝。
2. **WASM 压缩居中**：FLAC compression=5 为 1.30 ms 中位（约 714 encodes/s，实时 214×）；Opus/WebM 约 3.9–4.1 ms；WavPack 约 1.64 ms；GSM 输入只有 2 秒语音，实时倍速 1,757×。
3. **Ogg Vorbis 是编码侧重负载**：libvorbis 单次约 27.3 ms 中位（36 encodes/s），编码 0.3 秒立体声仍相当于约 10.8× 实时；但混合负载中每 10 次就会遇到一次它，把 p95/p99 提高到约 27–28 ms。服务端应按格式分离队列或使用引擎池。
4. **完整性稳定**：15 秒混合编码 3,396 次、零错误，输出约 77 MB，编码实时吞吐 106.2× 输入音频。GC 后堆回落到约 9.0 MiB。

更多主机与内存数据见[系统负载](/performance/system-load)；并行扩展见[并发测试](/performance/concurrency)。
