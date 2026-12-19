# 第三方组件与许可证声明

jaudio 自身的 Java 代码、桥接脚本与构建脚本采用 [Apache License 2.0](LICENSE)。
本文件说明默认产物中包含的第三方组件。它不是法律意见；发布二进制前请根据你的使用场景复核。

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

## 3. 未进入默认包的 GPL/LGPL 解码器

为了不让默认产物承担 GPL 系列义务，以下上游包没有进入 core 包：

| 上游包 | 上游声明许可证 |
|---|---|
| `@audio/decode-aac`（AAC/ALAC） | GPL-2.0 |
| `@audio/decode-ac3`（AC-3） | GPL-2.0-or-later |
| `@audio/decode-dts`（DTS） | GPL-2.0-or-later |
| `@audio/decode-ape`（Monkey's Audio） | LGPL-2.1-or-later |
| `@audio/decode-eac3`（E-AC-3） | LGPL-2.1-or-later |
| `@audio/decode-wma`（WMA） | LGPL-2.1-or-later |
| `@audio/decode-mp4`、`@audio/decode-webm`、`@audio/decode-avi`（容器解复用） | 包本身声明 MIT，但依赖 AAC/AC-3/DTS/E-AC-3 等 GPL/LGPL 解码器，因此也不在 core 中 |

可通过 `node scripts/build-js.mjs --full --out <文件>` 在本地生成包含上述全部编解码器的
完整 bundle。该 bundle **不是**默认交付物，包含 GPL-2.0-only、GPL-2.0-or-later、
LGPL-2.1-or-later、LGPL-3.0-or-later、BSD-3-Clause、Apache-2.0 与 MIT 等多项条款；
如要分发，请自行核对每一项上游许可证并履行相应义务。

## 4. 测试素材

`src/test/resources/fixtures` 中的测试音频来自：

- 由 ffmpeg 6.1.1 生成的合成 440 Hz / 880 Hz 立体声正弦波（`tone.*`、`unsupported.m4a`），仅用于测试；
- 由 jaudio 测试脚本生成的 1-bit sigma-delta 测试信号（`tone.dsf`、`tone.dff`）；
- 从上游 `@audio/decode` 4.4.0 测试夹具复制的文件（`tone.qoa`、`tone-nb.amr`、`tone-wb.amr`、`tone.gsm`、`stereo16.*`、`stereo24.wv`、`standard.mpc`、`test.*`），遵循对应上游包的许可证（MIT / Apache-2.0 / BSD-3-Clause），详见 [src/test/resources/fixtures/README.md](src/test/resources/fixtures/README.md)。
