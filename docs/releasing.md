# jaudio 发布到 Maven Central 规范

jaudio 的发布流程参考 jmqx：修改与验证由 Agent 完成，**部署与 Central 控制台确认必须由人完成**。
本文件记录 jaudio 4.5.0 的发布配置、人工交接命令、上线后校验与回退规则。

## 1. 发布对象与不可变原则

- **坐标**：`io.github.maxid:jaudio:4.5.0`，packaging `jar`。
- **Central 构件**：POM、常规 `jaudio-4.5.0.jar`、`-sources.jar`、`-javadoc.jar`，以及各自的 `.asc` 与 `.sha1`。
- **不发布到 Central**：约 80 MB 的通用 `jaudio-4.5.0-all.jar`。发布 profile 会跳过 `maven-shade-plugin`，该单文件通用 jar 仍由 GitHub Releases 提供；Maven 消费者通过普通 jar 的依赖声明自动解析 Javet 平台原生包。
- **不可变**：Maven Central 上已发布的版本不可覆盖、替换或删除。已推送的 git tag 也不移动、不删除、不 force push。
- **版本号**：jaudio 发布版本与两个上游引脚独立。`4.5.0` 封装 `@audio/decode 4.4.0` 与 `@audio/encode 1.13.0`；后续按 jaudio 自身语义版本递增，由 `scripts/check-version.mjs` 校验。

## 2. 角色与权限边界

| 动作 | 人 | Agent |
|---|---|---|
| 决定发版、检查发布说明 | ✓ | 提供摘要 |
| 修改 POM 发布配置、发布脚本、文档、运行本地预检 | 可 | ✓ |
| 运行 `mvn package/verify -P nexus-central-release -Dgpg.skip=true` 预演打包 | 可 | ✓ |
| 执行 `mvn clean deploy -P nexus-central-release` | ✓ | **禁止** |
| 输入 GPG passphrase、操作 Central 控制台并点击 Publish | ✓ | **禁止** |
| 上线后只读校验 Central 制品 | 可 | ✓ |
| 推送 git main / tag / 版本分支 | 确认后 | ✓ |

Agent 不读取、打印或写入 `~/.m2/settings.xml` 凭据，不读取 GPG passphrase。
凭据只存在于本机 `settings.xml` 或人工操作的终端/控制台。

## 3. 本机与仓库前置条件

- JDK 17+、Maven 3.9+、Git、`curl`、`python3`、GPG。
- GPG 私钥可用，发布开发者邮箱与 POM `<developers>` 一致：`maxid <maxid@qq.com>`。
  本机有多个密钥，人工部署时显式指定 `maxid@qq.com` 对应的公钥 ID：
  `58949B19DC4348E1`（完整指纹 `79336D20715AF2371453B44958949B19DC4348E1`）。
- `~/.m2/settings.xml` 中有 id 为 `ossrh` 的 Central Portal User Token server。
  发布脚本只检查 id 是否存在，不打印 username/password/token。
- 当前分支 `main`、工作区干净；上线确认后推送 main 与 tag。
- 网络可访问 `repo1.maven.org` 与 Central Portal；本机需要 GitHub/网络时可使用用户已配置的代理。

只读检查：

```bash
bash scripts/release/check-prereqs.sh --phase publish --version 4.5.0 --allow-tag-ancestor
```

`--allow-tag-ancestor` 只用于本版本的历史原因：`v4.5.0` 在加入 Maven Central 发布配置之前
已经推送到 GitHub，指向功能实现提交 `0ce2d75`。发布配置提交位于其后，为遵守“不移动已推送 tag”
保留原 tag。后续版本的发布提交必须在打 tag 前完成，并去掉该选项，要求 tag 精确指向 HEAD。

## 4. 发布配置

`pom.xml` 的 `nexus-central-release` profile 包含：

| 插件 | 版本 | 作用 |
|---|---|---|
| `maven-source-plugin` | 3.3.1 | 在 `package` 阶段附加 `-sources.jar` |
| `maven-javadoc-plugin` | 3.12.0 | 在 `package` 阶段生成并附加 `-javadoc.jar`，`release=11`、UTF-8、`doclint all,-missing` |
| `maven-gpg-plugin` | 3.2.5 | 在 `verify` 阶段为发布构件生成 `.asc` 签名 |
| `central-publishing-maven-plugin` | 0.10.0 | 通过 `ossrh` server 上传 Central Portal；`autoPublish=false`，必须人工确认 |
| `maven-shade-plugin` | 3.6.0 | profile 内 `<skip>true</skip>`，不附加也不发布 `-all` jar |

POM 对 Central 声明的元数据：名称、描述、项目 URL、Apache-2.0 许可证、开发者 `maxid` 及邮箱、
GitHub HTTPS SCM（tag `v${project.version}`）、Issue 管理地址。POM 的 `maven.compiler.release=11`
保持 Java 11 字节码兼容；发布工具链使用 JDK 17。

## 5. 发布前预演（Agent 已完成配置验证时使用）

不应通过 `deploy` 预演。只验证构件生成、测试与 Javadoc，跳过 GPG 签名：

```bash
mvn clean package -P nexus-central-release -Dgpg.skip=true
```

要求：

- 42 个测试全部通过；
- `target/` 生成 `jaudio-4.5.0.jar`、`jaudio-4.5.0-sources.jar`、`jaudio-4.5.0-javadoc.jar`；
- 发布 profile 下**不生成** `jaudio-4.5.0-all.jar`；
- 常规 jar 含源码编译类、两个 bundle、`META-INF/LICENSE`、`META-INF/THIRD_PARTY_NOTICES.md` 与许可证材料；
- sources jar 仅含源码，javadoc jar 可解压出完整文档；
- `scripts/check-version.mjs`、`git diff --check` 通过。

建议由人在自己终端先做一次真实 GPG 签名验证（Agent 不处理口令）：

```bash
mvn clean verify -P nexus-central-release -Dgpg.keyname=58949B19DC4348E1
```

命令会触发 GPG，可能弹出 pinentry 输入私钥 passphrase；验证失败时停止发布并修复，不得带失败部署。

## 6. 人工部署交接单

在确认工作区、测试、签名与版本后，由人在终端或本会话 `!` 命令中执行：

```bash
mvn clean deploy -P nexus-central-release -Dgpg.keyname=58949B19DC4348E1
```

注意：

- **必须由人执行**，Agent 不运行这条命令。
- 不把 GPG passphrase 写入命令行、脚本、环境文件或对话。
- `central-publishing-maven-plugin` 将 Deployment 上传到 Central Portal；`autoPublish=false` 不会自动上线。
  终端会显示 Deployment ID / Portal URL（或提示等待校验）；人在 Central Portal 检查校验状态与构件列表，
  确认无误后点击 **Publish** 并告知“已上线”。
- 若插件终端等待状态，人在浏览器完成点击后命令结束；若终端在点击前返回，记录 URL 后人工发布。

## 7. 上线后只读校验

人工确认已上线后，Agent 可用以下命令只读检查 Central（公共仓库可能有索引延迟，脚本默认重试）：

```bash
bash scripts/release/verify-artifacts.sh \
  --version 4.5.0 --group io.github.maxid \
  --artifact jaudio:jar
```

检查项：

- `io/github/maxid/jaudio/maven-metadata.xml` 包含 `4.5.0`；
- `jaudio-4.5.0.pom`、`.pom.asc`、`.pom.sha1`；
- `jaudio-4.5.0.jar`、`-sources.jar`、`-javadoc.jar` 及各自 `.asc`、`.sha1`；
- 不应把 `-all.jar` 作为 Central 发布缺件报错（它不由 Central 发布）。

网络需经代理时，在运行脚本的终端设置 `HTTPS_PROXY` 等代理环境变量即可，`curl` 会自动遵循。

然后人工确认推送 git：若发布提交尚未推送，执行 `git push origin main`（以及需要的话 tag/版本分支）。
已推送的 `v4.5.0` 不需要也不能重复推送。

## 8. 失败处理与回滚

| 失败时点 | 是否已上线 | 处置 |
|---|---|---|
| 本地 `package/verify` 失败 | 否 | 停止发布，修复后重跑 |
| GPG 签名失败 | 否 | 由人确认 pinentry/keyname，不要修改或上传不完整构件 |
| `deploy` 校验失败 / Portal 待确认 | 否 | 在 Portal 丢弃未通过的 deployment，修复后重发同一版本（尚未上线时允许） |
| 已点击 Publish 上线但短暂查不到制品 | 是 | 等待索引传播后重跑只读校验，不得重复上传/覆盖 |
| 已上线且缺件 | 是 | 版本不可变，不再重发 4.5.0；按新的 patch 版本处理 |
| 已推送 tag 但发布失败 | — | 不移动/不删除已推送 tag；修复后发布新 patch 版本 |

## 9. 安全与审计

- 凭据只在本机 `~/.m2/settings.xml`；不复制到仓库、临时文件、命令输出或日志。
- 发布脚本只做只读检查或读取公共仓库，不调用 `mvn deploy`。
- 发布记录保留坐标、版本、tag（`v4.5.0`）、提交、CI run、人工上线确认、制品校验结果。
- 本次 `4.5.0` 功能实现、文档与站点已通过五平台 CI 和 Pages 部署；Maven Central 配置提交在
  `main` 上准备完成后，由人工按第 6 节部署。
