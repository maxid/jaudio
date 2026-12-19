# jaudio documentation site

VitePress 1.6.4 构建的中英文双语文档与编解码性能实测站点，部署在 GitHub Pages 项目站点 <https://bit.uscan.cn/jaudio/>。`maxid` 账号的用户站绑定了自定义域名 `bit.uscan.cn`，项目站点继承该域名；GitHub 默认地址 `https://maxid.github.io/jaudio/` 会重定向到此。

## 本地开发与构建

要求 Node.js 20+。

```bash
npm ci
npm run dev       # http://localhost:5173/jaudio/
npm run preview   # 预览生产构建
npm run build     # 输出 .vitepress/dist
```

`base` 在 `.vitepress/config.mjs` 中固定为 `/jaudio/`，用于匹配 GitHub 项目 Pages 路径。若迁移到自定义域名或用户站点，需要同时调整 `base`、`head` 中的 favicon 绝对路径与 `.github/workflows/pages.yml`。

## 内容结构

| 路径 | 内容 |
|---|---|
| `index.md`、`en/index.md` | 中英文首页（VitePress home layout + 解码/编码实测摘要） |
| `guide/getting-started.md`、`en/guide/getting-started.md` | 解码快速开始、简要编码示例、API、错误与生命周期 |
| `guide/encoding.md`、`en/guide/encoding.md` | 编码指南：依赖、PCM 输入、10 个编码器、`EncodeOptions`、标签、错误 |
| `guide/workflows.md`、`en/guide/workflows.md` | 转码、无损归档、语音、Web/游戏素材、分析编辑与并发服务场景 |
| `guide/formats.md`、`en/guide/formats.md` | 19 个解码标签 + 10 个编码器、许可证、排除项与 full 构建 |
| `guide/build.md`、`en/guide/build.md` | 版本策略、双 bundle 重建、42 测试、基准输出、发布与 Pages |
| `architecture.md`、`en/architecture.md` | 双 bundle 流水线、裸 V8 垫片、编码/解码数据通道、线程与许可证边界 |
| `performance/index.md` | 解码+编码性能总览与摘要表 |
| `performance/stress.md` | 解码与编码压力测试页面，嵌入 `<StressReport>`、`<EncodeStressReport>` |
| `performance/concurrency.md` | 解码与编码并发页面，嵌入 `<ConcurrencyReport>`、`<EncodeConcurrencyReport>` |
| `performance/system-load.md` | 系统负载，嵌入 `<SystemLoadReport>` |
| `.vitepress/config.mjs` | 中英文 locales、导航、侧栏、本地搜索、主题配置 |
| `.vitepress/theme/` | 品牌主题样式与 Vue 性能组件 |
| `.vitepress/data/*.json` | 从 `benchmarks/results/` 同步的五份实测快照 |
| `public/` | logo、robots.txt 等静态资源 |

`site/README.md` 通过 `srcExclude: ['**/README.md']` 排除，不参与页面构建。

## 性能数据如何进入页面

组件在构建时直接导入 `.vitepress/data/*.json`，因此是静态可索引内容，不是浏览器端实时请求。更新数据的流程：

```bash
# 在仓库根目录
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs
cd site && npm run build
```

当前页面数字对应 2026-12-19 的实测快照；环境、采样方法、共享主机限制与原始 JSON 位置均在性能页面与 `benchmarks/README.md` 说明。

## 主题与组件

- 品牌色以青绿到靛蓝渐变为主，解码卡片使用青绿/靛蓝，编码卡片使用琥珀/粉色；同时支持浅色与深色模式。
- `PerformanceSummary.vue`：首页与性能总览的六张摘要卡片（解码/编码的混合压力与并发）。
- `StressReport.vue`、`EncodeStressReport.vue`：混合负载统计、逐格式压力表、实时倍速条、JVM 堆摘要。
- `ConcurrencyReport.vue`、`EncodeConcurrencyReport.vue`：吞吐扩展柱状图、并发明细表、共享单引擎线程安全卡片。
- `SystemLoadReport.vue`：测试环境（含两个上游 pin）、六种负载/阶段卡、四组 CPU 仪表、解码/编码并发 CPU 表与两组 JVM 堆。
- 性能页面设置 `pageClass: wide-page` 与 `aside: false`，在 `custom.css` 放宽内容宽度以容纳数据表。

## GitHub Pages 部署

[`.github/workflows/pages.yml`](../.github/workflows/pages.yml) 在 `main` push 或手动触发时：

1. `actions/configure-pages@v5` 读取已启用的 Pages 配置；
2. 在 `site/` 执行 `npm ci && npm run build`；
3. 上传 `.vitepress/dist`；
4. 用 `actions/deploy-pages@v4` 部署。

`GITHUB_TOKEN` 无法首次创建 Pages 站点（曾报 `Resource not accessible by integration`），因此仓库管理员需在首次时于 **Settings → Pages → Build and deployment → Source** 选择 **GitHub Actions**，或使用具有仓库管理权限的 token 调用 Pages API 启用。之后每次推送 `main` 自动部署。CI 的 `VitePress bilingual site` job 会在 pull request 阶段单独构建站点。
