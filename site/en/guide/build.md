---
title: Build & Release
description: Build jaudio from source, regenerate the upstream JS/WASM bundle, run benchmarks and deploy the bilingual VitePress site to GitHub Pages.
---

# Build & Release

## Toolchain

- **JDK 11+** and Maven 3.8+ for the Java library.
- **Node.js 20+** for the VitePress site; Node.js 18+ can run the bundle builder.
- **Git** for fetching the pinned upstream commit and for page timestamps.
- **GPG and Maven Central credentials** only when actually deploying to Central.

The generated `jaudio-bundle.js` is checked in, so building the Java library does not require Node.js.

## Build the Java library

```bash
mvn clean verify
```

This runs 30 integration tests and produces:

- `target/jaudio-4.4.0.jar`: regular Maven library jar, about 1.1 MB;
- `target/jaudio-4.4.0-all.jar`: universal jar with classifier `all`, about 79 MB, bundling five-platform V8 natives, upstream JS/WASM and license material.

Published coordinates:

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.4.0</version>
</dependency>
```

Run `mvn install` for the local repository, or `mvn deploy` once signing and Central Portal credentials are configured.

## Version policy

jaudio tracks the wrapped upstream `@audio/decode` version: both are **4.4.0**. CI runs `node scripts/check-version.mjs` to keep these three locations equal:

1. the project `<version>` in `pom.xml`;
2. `UPSTREAM_VERSION` in `scripts/build-js.mjs`;
3. the bridge `version` exposed by `scripts/js/bridge-entry.js`.

When upgrading upstream, also update `site/package.json`, README files, artifact names in docs, and rerun tests and benchmarks.

## Regenerate the upstream bundle

```bash
node scripts/build-js.mjs
```

The script fetches pinned commit `audiojs/decode@58c36d894fb2f59e0d943d61f1b584d2777db7a2`, runs the upstream `npm ci` against its lockfile, keeps only allow-listed core registrations, bundles everything into one IIFE and writes `src/main/resources/io/github/maxid/jaudio/jaudio-bundle.js` with a SHA-256 record.

The full bundle containing GPL/LGPL decoders requires an explicit output path:

```bash
node scripts/build-js.mjs --full --out src/main/resources/io/github/maxid/jaudio/jaudio-bundle.js
```

## Run stress and concurrency benchmarks

The dependency-free harness lives in `benchmarks/` and uses JDK 17 management APIs to sample CPU, load and heap:

```bash
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs
```

Results land in `benchmarks/results/`:

- `environment.json`: CPU, RAM, OS, JDK, V8, Javet and upstream versions;
- `stress-results.json`: per-format sustained stress, 15-second mixed workload, latency percentiles, JVM heap and sampling;
- `concurrency-results.json`: 1/2/4/8 independent engines with throughput, speedup, efficiency, latency and the shared-engine check.

Adjust durations with `--format-ms`, `--mixed-ms`, `--rounds` and `--target-ms`. Site components import the synced JSON directly, so rerunning the harness and syncing refreshes the performance pages. The published pages show the checked-in snapshot in `benchmarks/results/`, not a live monitor.

## Build the bilingual documentation site

The site uses VitePress 1.6.4 under `site/`:

```bash
cd site
npm ci
npm run build      # output: site/.vitepress/dist
npm run preview    # preview the production build
```

Development mode:

```bash
cd site
npm run dev        # http://localhost:5173/jaudio/
```

Content layout:

```text
site/index.md                         Chinese home
site/en/index.md                      English home
site/guide/*.md                       Chinese guides
site/en/guide/*.md                    English guides
site/performance/*.md                 Chinese stress / concurrency / system-load pages
site/en/performance/*.md              English performance pages
site/architecture.md                  Chinese architecture
site/en/architecture.md               English architecture
site/.vitepress/theme/components/     Vue tables and charts driven by measured JSON
```

## Automatic GitHub Pages deployment

[.github/workflows/pages.yml](https://github.com/maxid/jaudio/blob/main/.github/workflows/pages.yml) is included:

1. runs on pushes to `main` or manual `workflow_dispatch`;
2. installs and builds the site with Node.js 22 (`npm ci && npm run build`);
3. uploads `site/.vitepress/dist` as the Pages artifact;
4. deploys with `actions/deploy-pages`; the resulting site is served at `https://bit.uscan.cn/jaudio/`.

`site/.vitepress/config.mjs` pins `base` to `/jaudio/`, matching the project-site path. The repository must first have Pages enabled with **Settings → Pages → Build and deployment → Source** set to **GitHub Actions**, or be enabled through the Pages API with a token that has repository administration permission.

The user site `maxid/maxid.github.io` binds the custom domain `bit.uscan.cn`, which GitHub Pages project sites inherit. The API reports `https://bit.uscan.cn/jaudio/` as the project URL, and `https://maxid.github.io/jaudio/` redirects there. If that user-site custom domain is removed later, update `SITE` in `.vitepress/config.mjs` and the README links.

After pushing to `main`, the deployed URL appears in the Actions `deploy` job output or repository Pages settings. The result is a static site and needs no extra server.

## Maven Central release checklist

`pom.xml` already provides:

- namespace `io.github.maxid`, matching GitHub account `maxid`;
- project URL, developer, SCM, issue management and license metadata;
- main jar, `all` classifier, tests and version check.

Before the first Central release:

1. Sign in to [Central Portal](https://central.sonatype.com/) with GitHub account `maxid` and confirm the `io.github.maxid` namespace is Verified.
2. Add `maven-source-plugin`, `maven-javadoc-plugin`, `maven-gpg-plugin` and `central-publishing-maven-plugin` in a `release` profile; decide whether to publish the ~79 MB `all` classifier (publishing it only on GitHub Releases is recommended).
3. Create a GPG key and publish its public key; store the Central user token and passphrase in CI secrets or `~/.m2/settings.xml`.
4. Review third-party and LGPL obligations; make sure tag `v4.4.0` matches SCM metadata.
5. Upload in manual-publish mode, inspect Portal validation and then publish. Published Central coordinates are immutable.
