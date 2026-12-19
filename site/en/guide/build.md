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

The generated decode `jaudio-bundle.js` and encode `jaudio-encode-bundle.js` are checked in, so building the Java library does not require Node.js.

## Build the Java library

```bash
mvn clean verify
```

This runs 42 integration tests and produces:

- `target/jaudio-4.5.0.jar`: regular Maven library jar, about 1.7 MB;
- `target/jaudio-4.5.0-all.jar`: universal jar with classifier `all`, about 79 MB, bundling five-platform V8 natives, upstream JS/WASM and license material.

Published coordinates:

```xml
<dependency>
  <groupId>io.github.maxid</groupId>
  <artifactId>jaudio</artifactId>
  <version>4.5.0</version>
</dependency>
```

Run `mvn install` for the local repository. The `nexus-central-release` profile configures sources, Javadoc, GPG signing and Central Publishing; deployment must be run by the maintainer and confirmed in the Portal as described in [docs/releasing.md](https://github.com/maxid/jaudio/blob/main/docs/releasing.md).

## Version policy

jaudio uses its own semantic release version. `4.5.0` is the feature release that keeps compatibility with `@audio/decode 4.4.0` and adds `@audio/encode 1.13.0`. The release version and upstream pins are separate; CI runs `node scripts/check-version.mjs` to verify:

1. the project `<version>` in `pom.xml` equals `version` in `site/package.json` (`4.5.0`);
2. `<decode.version>4.4.0</decode.version>` in `pom.xml` == `DECODE.version` in `scripts/build-js.mjs` == the `version` literal in `scripts/js/bridge-entry.js`;
3. `<encode.version>1.13.0</encode.version>` == `ENCODE.version` == `scripts/js/encode-bridge-entry.js` `version`;
4. both upstream commit pins match the documented SHAs.

When upgrading either upstream, update those locations, README files and artifact names in docs, then rerun all tests and benchmarks.

## Regenerate the upstream bundle

```bash
node scripts/build-js.mjs
```

The script fetches pinned commits `audiojs/decode@58c36d894fb2f59e0d943d61f1b584d2777db7a2` and `audiojs/encode@ec691796d760d1f5481d0a7499ff42b75c3e7fc0`, runs each upstream's `npm ci` from its own lockfile, keeps 19 decode registrations and 10 encode registrations (dropping metadata writers for excluded formats), bundles each side into an IIFE and writes `jaudio-bundle.js` and `jaudio-encode-bundle.js` under `src/main/resources/io/github/maxid/jaudio/` with SHA-256 records.

Pass `--full` for full bundles containing GPL/LGPL/FDK codecs. They overwrite the default resources unless `--out-dir` is supplied; use `--target decode|encode` to build one side:

```bash
node scripts/build-js.mjs --full
node scripts/build-js.mjs --full --out-dir /tmp/jaudio-full
node scripts/build-js.mjs --full --target encode --out-dir /tmp/jaudio-full
```

## Run stress and concurrency benchmarks

The dependency-free harness lives in `benchmarks/` and uses JDK 17 management APIs to sample CPU, load and heap:

```bash
mvn -DskipTests package
benchmarks/run-benchmarks.sh
node benchmarks/sync-site-data.mjs
```

Results land in `benchmarks/results/`:

- `environment.json`: CPU, RAM, OS, JDK, V8, Javet and both upstream pins;
- `stress-results.json`: 16-format decode stress, 15-second mixed workload, latency percentiles, JVM heap and samples;
- `concurrency-results.json`: decode with 1/2/4/8 independent engines, throughput, speedup, efficiency, latency, shared-engine check and CPU samples;
- `encode-stress-results.json`: 10-format encode stress, 15-second mixed workload, output sizes, latency, heap and samples;
- `encode-concurrency-results.json`: 1/2/4/8 independent engines encoding FLAC, shared-engine check and CPU samples.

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

## Maven Central release

`pom.xml` already provides:

- namespace `io.github.maxid`, matching GitHub account `maxid`;
- project URL, developer `maxid` with email, HTTPS SCM (tag `v${project.version}`), issue management and Apache-2.0 metadata;
- the `nexus-central-release` profile with `maven-source-plugin`, `maven-javadoc-plugin`, `maven-gpg-plugin` and `central-publishing-maven-plugin` (`publishingServerId=ossrh`, `autoPublish=false`);
- the release profile skips `maven-shade-plugin`, so Central receives the ~1.7 MB regular jar, sources jar, Javadoc jar and POM; the ~80 MB universal `all` jar is not published to Central and remains on GitHub Releases;
- main jar, `all` classifier, 42 tests and version checks.

**Human gate:** deployment and the Central Portal Publish action must be performed by a person; agents do not run `mvn deploy`. The command handed to the maintainer is:

```bash
# run by the maintainer; the passphrase is entered through GPG pinentry, never on the command line
mvn clean deploy -P nexus-central-release -Dgpg.keyname=58949B19DC4348E1
```

After confirmation, read-only verification:

```bash
bash scripts/release/verify-artifacts.sh \
  --version 4.5.0 --group io.github.maxid --artifact jaudio:jar
```

See [docs/releasing.md](https://github.com/maxid/jaudio/blob/main/docs/releasing.md) for preflight checks, human Portal confirmation, the existing `v4.5.0` tag note, rollback and credential boundaries. Published Central coordinates are immutable. Review third-party, decode LGPL and optional encode GPL/LGPL/FDK obligations before distribution.
