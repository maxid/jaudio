# Test fixtures

These small audio files exist only to test jaudio's decoders and error paths.

## Generated for jaudio

`tone.wav`, `tone.mp3`, `tone.flac`, `tone.ogg`, `tone.opus`, `tone.aiff`, `tone.caf`,
`unsupported.m4a` and `tone.aac` (not checked in) were generated with ffmpeg 6.1.1. The
source is a 0.30 s stereo signal: 440 Hz left, 880 Hz right, amplitude 0.5 before the
source filter attenuated it. `unsupported.m4a` exists to verify the core build's clean
rejection of M4A/AAC, which is only available in the opt-in full bundle.

`tone.dsf` and `tone.dff` are 0.02 s, two-channel DSF/DSDIFF containers generated from a
first-order 1-bit sigma-delta modulated 1000 Hz / 1500 Hz tone. They can be regenerated
with `node scripts/generate-dsd-fixtures.mjs src/test/resources/fixtures`; the format is
documented in upstream `packages/decode-dsd/test.js`.

## Copied from upstream audiojs/decode 4.4.0

Commit `58c36d894fb2f59e0d943d61f1b584d2777db7a2`:

| Fixture | Upstream path | Upstream package license |
|---|---|---|
| `tone.qoa` | `fixtures/qoa-sample.qoa` | MIT (umbrella) |
| `tone-nb.amr`, `tone-wb.amr` | `packages/decode-amr/fixtures/test-{nb,wb}.amr` | Apache-2.0 |
| `tone.gsm` | `packages/decode-gsm/fixtures/lena-2s.gsm` | MIT |
| `stereo16.wv`, `stereo24.wv` | `packages/decode-wavpack/fixtures/` | BSD-3-Clause |
| `stereo16.tta` | `packages/decode-tta/fixtures/stereo16.tta` | MIT |
| `standard.mpc` | `packages/decode-mpc/fixtures/standard.mpc` | BSD-3-Clause |
| `test.mod`, `test.xm`, `test.mptm` | `packages/decode-mod/fixtures/` (libopenmpt regression fixtures) | BSD-3-Clause |

`test.s3m` is intentionally not included: the upstream fixture loops for the renderer's
600 s safety cap (28.8 million stereo frames), which is unsuitable for a fast unit test.
