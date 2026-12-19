# 第三方组件与许可证声明

jaudio 自身的 Java 代码、桥接脚本与构建脚本采用 [Apache License 2.0](LICENSE)。
本文件说明默认产物中包含的第三方组件，以及可选 full 构建的许可证提示。它不是法律意见；发布二进制前请根据你的使用场景复核。

## 1. 嵌入式运行时：Javet / V8

| 组件 | 版本 | 许可证 | 说明 |
|---|---|---|---|
| [Javet](https://github.com/caoccao/Javet) core | 6.0.5 | Apache-2.0 | JVM 与 V8 之间的 JNI 绑定；Maven 运行时依赖 |
| Javet V8 原生库（macOS arm64/x86_64、Linux arm64/x86_64、Windows x86_64） | 6.0.5 | Apache-2.0；内含 V8 的 BSD 风格许可证 | `jaudio-*-all.jar` 一并打包；普通 jar 通过 Maven 传递依赖获得 |

Javet 原生 jar 自带的 `META-INF/LICENSE`、`META-INF/LICENSE.v8` 与 `META-INF/LICENSE.node` 会保留在产物中；副本见 [licenses/javet](licenses/javet)。

## 2. 默认（core）解码包

默认资源 `io/github/maxid/jaudio/jaudio-bundle.js` 由 `scripts/build-js.mjs` 从上游
[audiojs/decode](https://github.com/audiojs/decode) `4.4.0`（提交
`58c36d894fb2f59e0d943d61f1b584d2777db7a2`）重新生成。它只注册以下编解码器：
`mp3, flac, opus, oga, wav, qoa, aiff, caf, amr, gsm, wv, tta, mpc, dsf, dff, mod, xm, s3m, it`。

上游各包在 `package.json` 中声明的许可证如下。完整正文位于
[licenses/third-party](licenses/third-party)，每个包的 `package-metadata.txt` 记录了对应的版本、作者与仓库。

| 组件 | 版本 | 声明许可证 | 许可证材料 |
|---|---|---|---|
| `@audio/decode`（umbrella 调度逻辑） | 4.4.0 | MIT | [audio-decode-LICENSE.txt](licenses/third-party/audio-decode-LICENSE.txt) |
| `audio-type` | 2.8.0 | MIT | [audio-type/license](licenses/third-party/audio-type/license) |
| `@audio/decode-mp3` | 1.3.1 | MIT | [decode-mp3/LICENSE](licenses/third-party/decode-mp3/LICENSE) |
| `mpg123-decoder`（打入 MP3 包） | 1.0.3 | MIT（按包元数据） | 发布包未附独立许可证文件；见 [package-metadata.txt](licenses/third-party/mpg123-decoder/package-metadata.txt) |
| `@wasm-audio-decoders/common` | 9.0.7 | MIT（按包元数据） | 发布包未附独立许可证文件；见 [package-metadata.txt](licenses/third-party/wasm-audio-decoders-common/package-metadata.txt) |
| `@audio/decode-flac` | 2.0.0 | MIT | [decode-flac/LICENSE](licenses/third-party/decode-flac/LICENSE) |
| `@wasm-audio-decoders/flac` | 0.2.10 | MIT（按包元数据） | 发布包未附独立许可证文件；见 [package-metadata.txt](licenses/third-party/wasm-audio-decoders-flac/package-metadata.txt) |
| **`codec-parser`**（上游打入 FLAC/Vorbis/Opus 包） | **2.5.0** | **LGPL-3.0-or-later** | [codec-parser/LICENSE](licenses/third-party/codec-parser/LICENSE) |
| `@audio/decode-opus` | 1.3.3 | MIT；内嵌 libopus 为 BSD 风格 | [LICENSE](licenses/third-party/decode-opus/LICENSE)、[LICENSE.libopus](licenses/third-party/decode-opus/LICENSE.libopus) |
| `@audio/decode-vorbis` | 1.3.4 | MIT | [decode-vorbis/LICENSE](licenses/third-party/decode-vorbis/LICENSE) |
| `@wasm-audio-decoders/ogg-vorbis` | 0.1.20 | MIT（按包元数据） | 发布包未附独立许可证文件；见 [package-metadata.txt](licenses/third-party/wasm-audio-decoders-ogg-vorbis/package-metadata.txt) |
| `@audio/decode-wav` | 2.0.1 | MIT | [decode-wav/LICENSE](licenses/third-party/decode-wav/LICENSE) |
| `@audio/decode-qoa` | 2.0.0 | MIT | [decode-qoa/LICENSE](licenses/third-party/decode-qoa/LICENSE) |
| `qoa-format` | 1.0.1 | MIT | [qoa-format/LICENSE.md](licenses/third-party/qoa-format/LICENSE.md) |
| `@thi.ng/bitstream` | 2.4.44 | Apache-2.0 | [thi.ng-bitstream/LICENSE](licenses/third-party/thi.ng-bitstream/LICENSE) |
| `@thi.ng/errors` | 2.6.6 | Apache-2.0 | [thi.ng-errors/LICENSE](licenses/third-party/thi.ng-errors/LICENSE) |
| `simple-yenc` | 1.0.4 | MIT | [simple-yenc/LICENSE](licenses/third-party/simple-yenc/LICENSE) |
| `@eshaz/web-worker` | 1.2.2 | Apache-2.0 | [eshaz-web-worker/LICENSE](licenses/third-party/eshaz-web-worker/LICENSE) |
| `@audio/decode-aiff` | 1.3.1 | MIT | [decode-aiff/LICENSE](licenses/third-party/decode-aiff/LICENSE) |
| `@audio/decode-caf` | 1.4.2 | MIT | [decode-caf/LICENSE](licenses/third-party/decode-caf/LICENSE) |
| `@audio/decode-amr` | 1.3.1 | Apache-2.0 | [decode-amr/LICENSE](licenses/third-party/decode-amr/LICENSE) |
| `@audio/decode-gsm` | 0.1.0 | MIT | [decode-gsm/LICENSE](licenses/third-party/decode-gsm/LICENSE) |
| `@audio/decode-wavpack` | 2.0.0 | BSD-3-Clause；内嵌 WavPack 为 BSD-3-Clause | [LICENSE](licenses/third-party/decode-wavpack/LICENSE)、[LICENSE.wavpack](licenses/third-party/decode-wavpack/LICENSE.wavpack) |
| `@audio/decode-tta` | 2.0.0 | MIT；参考实现声明为 BSD 风格 | [LICENSE](licenses/third-party/decode-tta/LICENSE)、[LICENSE.ttadec](licenses/third-party/decode-tta/LICENSE.ttadec) |
| `@audio/decode-mpc` | 1.0.0 | BSD-3-Clause；内嵌 libmpcdec 为 BSD 风格 | [LICENSE](licenses/third-party/decode-mpc/LICENSE)、[LICENSE.libmpcdec](licenses/third-party/decode-mpc/LICENSE.libmpcdec) |
| `@audio/decode-dsd` | 1.0.0 | MIT | [decode-dsd/LICENSE](licenses/third-party/decode-dsd/LICENSE) |
| `@audio/decode-mod` | 1.0.0 | BSD-3-Clause；内嵌 libopenmpt 为 BSD-3-Clause | [LICENSE](licenses/third-party/decode-mod/LICENSE)、[LICENSE.libopenmpt](licenses/third-party/decode-mod/LICENSE.libopenmpt) |

### 重要提示：默认包并非“全部宽松许可”

- 上游 `codec-parser@2.5.0` 明确声明为 **LGPL-3.0-or-later**，并且已经被上游预打包进
  `@audio/decode-flac`、`@audio/decode-vorbis`、`@audio/decode-opus` 的发布文件中。
  因此默认 core 包虽然不包含下文的 GPL/LGPL-2.1 系列解码器，但包含这一 LGPL-3.0-or-later 组件。
  若你的合规策略不允许 LGPL，请不要直接分发 core 包，或移除 FLAC/Vorbis/Opus 后自行构建。
- `mpg123-decoder`、`@wasm-audio-decoders/*` 的 npm 元数据声明 MIT，部分发布包未附独立许可证正文；
  上表如实记录该情况，未替代任何法律判断。
- 更详细信息以上游仓库和各包许可证正文为准。

## 3. 默认（core）编码包

默认资源 `io/github/maxid/jaudio/jaudio-encode-bundle.js` 由 `scripts/build-js.mjs` 从上游
[audiojs/encode](https://github.com/audiojs/encode) `1.13.0`（提交
`ec691796d760d1f5481d0a7499ff42b75c3e7fc0`）重新生成。它只注册以下编码器：
`wav, aiff, caf, qoa, flac, ogg, opus, webm, wv, gsm`。

默认编码包不包含 LGPL-2.0-or-later 的 LAME、LGPL-2.1-or-later 的 FFmpeg AAC 编码器或 FDK-AAC；
其直接依赖与预打包组件均声明为 MIT、BSD、Apache 或 TU-Berlin 许可。完整正文位于
[licenses/third-party-encode](licenses/third-party-encode)。

| 组件 | 版本 | 声明许可证 | 许可证材料 |
|---|---|---|---|
| `@audio/encode`（umbrella 调度逻辑） | 1.13.0 | MIT | [audio-encode-LICENSE.txt](licenses/third-party-encode/audio-encode-LICENSE.txt) |
| `@audio/encode-wav` | 1.5.4 | MIT | [encode-wav/LICENSE](licenses/third-party-encode/encode-wav/LICENSE) |
| `@audio/encode-aiff` | 1.4.2 | MIT | [encode-aiff/LICENSE](licenses/third-party-encode/encode-aiff/LICENSE) |
| `@audio/encode-caf` | 1.3.2 | MIT | [encode-caf/LICENSE](licenses/third-party-encode/encode-caf/LICENSE) |
| `@audio/encode-qoa` | 1.3.1 | MIT | [encode-qoa/LICENSE](licenses/third-party-encode/encode-qoa/LICENSE) |
| `qoa-format`（编码 QOA 使用） | 1.0.1 | MIT | [qoa-format/LICENSE.md](licenses/third-party-encode/dependencies/qoa-format/LICENSE.md) |
| `@thi.ng/bitstream`（qoa-format 依赖） | 2.4.54 | Apache-2.0 | [bitstream/LICENSE](licenses/third-party-encode/dependencies/thi.ng_bitstream/LICENSE) |
| `@thi.ng/errors`（上述依赖链） | 2.6.16 | Apache-2.0 | [errors/LICENSE](licenses/third-party-encode/dependencies/thi.ng_errors/LICENSE) |
| `@audio/encode-flac` | 1.4.4 | MIT AND BSD-3-Clause；WASM 为 libFLAC via libflac.js（MIT/BSD 声明） | [LICENSE](licenses/third-party-encode/encode-flac/LICENSE)、[LICENSE.libflac](licenses/third-party-encode/encode-flac/LICENSE.libflac) |
| `@audio/encode-ogg` | 1.3.2 | MIT AND BSD-3-Clause AND Apache-2.0；内嵌 libogg、libvorbis、三份 `@swc/helpers` 与 wasm-media-encoders | [encode-ogg](licenses/third-party-encode/encode-ogg) 下的 LICENSE* 正文 |
| `@audio/encode-opus` | 1.3.3 | MIT AND BSD-3-Clause；内嵌 libopus | [LICENSE](licenses/third-party-encode/encode-opus/LICENSE)、[LICENSE.libopus](licenses/third-party-encode/encode-opus/LICENSE.libopus) |
| `@audio/resample-polyphase`（Opus/WebM 重采样） | 1.1.0 | MIT（按包元数据，无独立 LICENSE 文件） | [package-metadata.txt](licenses/third-party-encode/dependencies/audio-resample-polyphase/package-metadata.txt) |
| `@audio/encode-webm` | 1.3.1 | MIT；内含依赖 `@audio/encode-opus`（见上行） | [encode-webm/LICENSE](licenses/third-party-encode/encode-webm/LICENSE) |
| `@audio/encode-wavpack` | 1.0.2 | BSD-3-Clause；内嵌 libwavpack 为 BSD-3-Clause | [LICENSE](licenses/third-party-encode/encode-wavpack/LICENSE)、[LICENSE.wavpack](licenses/third-party-encode/encode-wavpack/LICENSE.wavpack) |
| `@audio/encode-gsm` | 0.1.1 | MIT AND TU-Berlin-2.0；内嵌 libgsm 的声明要求保留版权与免责声明 | [LICENSE](licenses/third-party-encode/encode-gsm/LICENSE)、[LICENSE.libgsm](licenses/third-party-encode/encode-gsm/LICENSE.libgsm) |

编码包的 npm 元数据与锁定版本略有差异时，以实际签入 bundle 的上表锁定版本为准。
`@audio/encode-webm` 的 Opus 编码核心来自 `@audio/encode-opus`，其 libopus BSD 正文同样适用。

## 4. 未进入默认包的 GPL/LGPL 与 FDK 组件

为了不让默认产物承担 GPL/LGPL/FDK 义务，以下上游包没有进入 core 包：

| 上游包 | 上游声明许可证 |
|---|---|
| `@audio/decode-aac`（AAC/ALAC） | GPL-2.0 |
| `@audio/decode-ac3`（AC-3） | GPL-2.0-or-later |
| `@audio/decode-dts`（DTS） | GPL-2.0-or-later |
| `@audio/decode-ape`（Monkey's Audio） | LGPL-2.1-or-later |
| `@audio/decode-eac3`（E-AC-3） | LGPL-2.1-or-later |
| `@audio/decode-wma`（WMA） | LGPL-2.1-or-later |
| `@audio/decode-mp4`、`@audio/decode-webm`、`@audio/decode-avi`（容器解复用） | 包本身声明 MIT，但依赖 AAC/AC-3/DTS/E-AC-3 等 GPL/LGPL 解码器，因此也不在 core 中 |
| `@audio/encode-mp3`（MP3，LAME WASM） | MIT AND LGPL-2.0-or-later AND Apache-2.0，见 [LICENSE.lame](licenses/third-party-encode/encode-mp3/LICENSE.lame) |
| `@audio/encode-aac`（AAC，FFmpeg AAC WASM；WebCodecs 不可用的嵌入环境也走 WASM） | MIT AND LGPL-2.1-or-later，见 [LICENSE.ffmpeg](licenses/third-party-encode/encode-aac/LICENSE.ffmpeg) |
| `@audio/encode-aac-fdk`（可选 HE-AAC/HEv2 编码器） | MIT AND FDK-AAC（Fraunhofer FDK 许可，不授予专利许可），见 [LICENSE.fdk-aac](licenses/third-party-encode/encode-aac-fdk/LICENSE.fdk-aac) |
| `@audio/encode-mp4`、`@audio/encode-alac`（M4A/MP4 容器与 ALAC） | 包声明 MIT / Apache-2.0，但依赖 AAC、MP3 编码器；ALAC 仅通过 m4a/mp4 的 `codec: "alac"` 路由，因此也不在 core 中。许可证材料见 [encode-mp4](licenses/third-party-encode/encode-mp4)、[encode-alac](licenses/third-party-encode/encode-alac) |

可通过 `node scripts/build-js.mjs --full` 在本地把解码与编码的完整 bundle 生成到默认资源目录
（或加 `--out-dir <目录>` 输出到别处），随后 `mvn -DskipTests package`。完整 bundle **不是**默认交付物，
解码侧含 GPL-2.0-only、GPL-2.0-or-later、LGPL-2.1-or-later、LGPL-3.0-or-later 等组件；编码侧含
LAME（LGPL-2.0-or-later）、FFmpeg AAC（LGPL-2.1-or-later）以及随可选依赖安装的 FDK-AAC
（Fraunhofer FDK 许可，不授予专利许可，HE-AAC/HEv2 可能因此不可用于商业分发）。MIT、BSD、Apache-2.0
与 TU-Berlin-2.0 组件同时存在；如要分发完整构建，请自行核对每一项上游许可证并履行相应义务。

## 5. 测试素材

`src/test/resources/fixtures` 中的测试音频来自：

- 由 ffmpeg 6.1.1 生成的合成 440 Hz / 880 Hz 立体声正弦波（`tone.*`、`unsupported.m4a`），仅用于测试；
- 由 jaudio 测试脚本生成的 1-bit sigma-delta 测试信号（`tone.dsf`、`tone.dff`）；
- 从上游 `@audio/decode` 4.4.0 测试夹具复制的文件（`tone.qoa`、`tone-nb.amr`、`tone-wb.amr`、`tone.gsm`、`stereo16.*`、`stereo24.wv`、`standard.mpc`、`test.*`），遵循对应上游包的许可证（MIT / Apache-2.0 / BSD-3-Clause），详见 [src/test/resources/fixtures/README.md](src/test/resources/fixtures/README.md)。
