---
title: 构建与发布
description: 从源码构建 jaudio、重新生成上游 JS/WASM bundle、运行基准测试并部署 VitePress 双语文档站点。
---

# 构建与发布

## 工具链

- **JDK 11+** 与 Maven 3.8+：构建和测试 Java 库。
- **Node.js 20+**：构建 VitePress 站点；Node.js 18+ 可运行 bundle 构建脚本。
- **Git**：bundle 构建脚本按固定提交获取上游；站点更新时间读取 Git 元数据。
- **GPG / Maven Central 凭据**：只有实际部署到 Central 时才需要。

仓库已经签入生成好的解码 `jaudio-bundle.js` 与编码 `jaudio-encode-bundle.js`，只构建 Java 库不需要 Node.js。

## 构建 Java 库

```bash
mvn clean verify
```

该命令执行 42 个集成测试并生成：

- `target/jaudio-4.5.0.jar`：普通 Maven 库 jar，约 1.7 MB；
- `target/jaudio-4.5.0-all.jar`：附带 classifier `all` 的通用 jar，约 79 MB，内含五个平台的 V8 原生库、上游 JS/WASM 与许可证材料。

本地 Maven 仓库坐标：

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.5.0</version>
</dependency>
```

可执行 `mvn install` 安装到本地仓库。面向 Maven Central 的 `nexus-central-release` profile 已配置源码、Javadoc、GPG 签名与 Central Publishing，实际部署须由维护者人工执行并完成 Portal 确认，流程见 [docs/releasing.md](https://github.com/maxid/jaudio/blob/main/docs/releasing.md)。

## 版本策略

jaudio 使用自己的语义化发布版本；`4.5.0` 是在保持 `@audio/decode 4.4.0` 兼容的同时加入 `@audio/encode 1.13.0` 的功能版本。两个上游引脚与发布版本分开记录，CI 运行 `node scripts/check-version.mjs` 校验：

1. `pom.xml` 项目 `<version>` 与 `site/package.json` 的 `version` 相等（当前 `4.5.0`）；
2. `pom.xml` 的 `<decode.version>4.4.0</decode.version>` == `scripts/build-js.mjs` 的 `DECODE.version` == `scripts/js/bridge-entry.js` 的 `version`；
3. `pom.xml` 的 `<encode.version>1.13.0</encode.version>` == `ENCODE.version` == `scripts/js/encode-bridge-entry.js` 的 `version`；
4. 两个上游 commit 与声明的固定提交匹配。

升级任一上游时同步以上位置、README 与产物名，并重新运行全量测试与基准测试。

## 重新生成上游 bundle

```bash
node scripts/build-js.mjs
```

脚本会：

1. 获取固定提交 `audiojs/decode@58c36d894fb2f59e0d943d61f1b584d2777db7a2` 与 `audiojs/encode@ec691796d760d1f5481d0a7499ff42b75c3e7fc0`；
2. 按各自上游 `package-lock.json` 执行 `npm ci`；
3. 解码白名单保留 19 个格式注册，编码白名单保留 10 个注册（并移除未纳入格式的元数据 writer）；
4. 分别打成单个 IIFE，写入 `src/main/resources/io/github/maxid/jaudio/jaudio-bundle.js` 与 `jaudio-encode-bundle.js`，记录各自 SHA-256 与来源。

完整 bundle（含 GPL/LGPL/FDK 编解码器）显式传入 `--full`；默认覆盖两个资源，也可输出到别处或只构建一侧：

```bash
node scripts/build-js.mjs --full
node scripts/build-js.mjs --full --out-dir /tmp/jaudio-full
node scripts/build-js.mjs --full --target encode --out-dir /tmp/jaudio-full
```

## 运行压力与并发基准

基准程序位于 `benchmarks/`，不依赖第三方库，使用 JDK 17 的管理 API 采样 CPU、负载与堆：

```bash
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs
```

结果写入 `benchmarks/results/`：

- `environment.json`：CPU、内存、系统、JDK、V8、Javet 与两个上游 pin；
- `stress-results.json`：解码 16 种格式持续压力、15 秒混合负载、延迟分位、JVM 堆与采样；
- `concurrency-results.json`：解码 1/2/4/8 个独立引擎的吞吐、加速比、效率、延迟、共享单引擎验证与 CPU 采样；
- `encode-stress-results.json`：编码 10 种格式持续压力、15 秒混合负载、编码大小、延迟、堆与采样；
- `encode-concurrency-results.json`：1/2/4/8 个独立引擎的 FLAC 编码并发、共享单引擎与 CPU 采样。

可通过 `--format-ms`、`--mixed-ms`、`--rounds`、`--target-ms` 调整时长。站点组件直接导入同步后的 JSON，因此重新运行基准并同步即可刷新性能页面。当前页面展示的是 `benchmarks/results/` 中签入的实测快照，不伪称实时监控。

## 构建双语文档站点

站点使用 VitePress 1.6.4，源码位于 `site/`：

```bash
cd site
npm ci
npm run build      # 输出 site/.vitepress/dist
npm run preview    # 本地预览构建结果
```

开发模式：

```bash
cd site
npm run dev        # http://localhost:5173/jaudio/
```

站点内容结构：

```text
site/index.md                         中文首页
site/en/index.md                      英文首页
site/guide/*.md                       中文指南
site/en/guide/*.md                    英文指南
site/performance/*.md                 中文压力/并发/系统负载页面
site/en/performance/*.md              英文性能页面
site/architecture.md                  中文架构
site/en/architecture.md               英文架构
site/.vitepress/theme/components/     读取实测 JSON 的 Vue 图表与表格组件
```

## GitHub Pages 自动部署

仓库已包含 [.github/workflows/pages.yml](https://github.com/maxid/jaudio/blob/main/.github/workflows/pages.yml)：

1. 推送到 `main` 或手动 `workflow_dispatch` 触发；
2. 使用 Node.js 22 执行 `npm ci && npm run build`；
3. 上传 `site/.vitepress/dist` 为 Pages artifact；
4. 由 `actions/deploy-pages` 部署；实际访问地址为 `https://bit.uscan.cn/jaudio/`。

`site/.vitepress/config.mjs` 将 `base` 固定为 `/jaudio/`，匹配项目站点路径。仓库需要先在 GitHub
**Settings → Pages → Build and deployment → Source** 选择 **GitHub Actions**，或由具有仓库管理权限的 token 通过 Pages API 启用。

`maxid/maxid.github.io` 用户站绑定了自定义域名 `bit.uscan.cn`，GitHub Pages 的项目站点会继承它，因此
GitHub API 返回的正式 URL 是 `https://bit.uscan.cn/jaudio/`；默认的 `https://maxid.github.io/jaudio/` 会重定向到此。
如果以后解除用户站的自定义域名，请同步修改 `.vitepress/config.mjs` 的 `SITE` 与 README 链接。

推送到 `main` 后，Pages URL 可在 Actions 的 `deploy` job 输出或仓库 Pages 设置中查看。站点为纯静态资源，不需要额外服务器。

## 发布到 Maven Central

当前 `pom.xml` 已配置：

- 命名空间 `io.github.maxid`（对应 GitHub 账号 `maxid`）；
- 项目 URL、开发者 `maxid` 及邮箱、HTTPS SCM（tag `v${project.version}`）、issueManagement 与 Apache-2.0 元数据；
- `nexus-central-release` profile：`maven-source-plugin`、`maven-javadoc-plugin`、`maven-gpg-plugin` 与 `central-publishing-maven-plugin`（`publishingServerId=ossrh`、`autoPublish=false`）；
- 发布 profile 跳过 `maven-shade-plugin`，Central 仅接收约 1.7 MB 常规 jar、源码 jar、Javadoc jar 与 POM；约 80 MB 的通用 `all` jar 不在 Central 发布，仍由 GitHub Releases 提供；
- 主 jar、`all` classifier、42 个测试与版本检查。

**人工门禁**：部署与 Central 控制台 Publish 必须由人执行，Agent 不运行 `mvn deploy`。默认 workflow 与人工交接命令：

```bash
# 由维护者在终端执行；口令通过 GPG pinentry 输入，不写入命令行
mvn clean deploy -P nexus-central-release -Dgpg.keyname=58949B19DC4348E1
```

上线后只读校验：

```bash
bash scripts/release/verify-artifacts.sh \
  --version 4.5.0 --group io.github.maxid --artifact jaudio:jar
```

完整的前置检查、人工上线确认、`v4.5.0` 既有 tag 说明、失败回滚与凭据边界见 [docs/releasing.md](https://github.com/maxid/jaudio/blob/main/docs/releasing.md)。Central 上已发布的 GAV 不可覆盖或删除；第三方许可证、解码侧 LGPL 与可选编码侧 GPL/LGPL/FDK 合规须在分发前核对。
