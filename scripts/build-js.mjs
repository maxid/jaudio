#!/usr/bin/env node
/**
 * Rebuilds the JavaScript/WASM bundle embedded in jaudio.
 *
 * Default (core): vendors the @audio/decode 4.4.0 umbrella with its MIT/BSD/Apache-declared
 * codec packages and without the GPL / LGPL-2.1 codec packages. Note that upstream still
 * bundles codec-parser (LGPL-3.0-or-later) inside FLAC, Vorbis and Opus; see
 * THIRD_PARTY_NOTICES.md for the exact third-party license picture.
 *
 * --full: uses every upstream codec, including GPL/LGPL ones. It requires an explicit
 * --out path so the permissive default resource cannot be overwritten by accident.
 *
 * Requirements: git, Node.js 18+, npm and network access on the first run.
 * Version policy: UPSTREAM_VERSION must match the Maven project version and the bridge
 * version; `node scripts/check-version.mjs` enforces this in CI.
 */
import { execFileSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const UPSTREAM_REPO = 'https://github.com/audiojs/decode.git';
const UPSTREAM_COMMIT = '58c36d894fb2f59e0d943d61f1b584d2777db7a2';
const UPSTREAM_VERSION = '4.4.0';
const DEFAULT_OUT = path.join(ROOT, 'src/main/resources/io/github/maxid/jaudio/jaudio-bundle.js');

// Formats whose upstream packages are declared MIT / BSD / Apache-2.0 and which do not
// depend on a GPL or LGPL-2.1 codec package. codec-parser (LGPL-3.0-or-later) is still
// bundled inside the FLAC, Vorbis and Opus packages; it is disclosed in THIRD_PARTY_NOTICES.md.
const CORE_REGISTRATIONS = new Set([
  'mp3', 'flac', 'opus', 'oga',
  'wav', 'qoa', 'aiff', 'caf',
  'amr', 'gsm', 'wv', 'tta',
  'mpc', 'dsf', 'dff',
  'mod', 'xm', 's3m', 'it'
]);

function parseArgs(argv) {
  const parsed = { full: false, out: null, help: false };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === '--full') parsed.full = true;
    else if (arg === '--out') {
      if (!argv[i + 1]) throw new Error('--out needs a file path');
      parsed.out = path.resolve(argv[++i]);
    } else if (arg === '--help' || arg === '-h') parsed.help = true;
    else throw new Error('Unknown argument: ' + arg);
  }
  return parsed;
}

function run(command, args, options = {}) {
  return execFileSync(command, args, { stdio: 'inherit', ...options });
}

function runCapture(command, args, options = {}) {
  return execFileSync(command, args, {
    encoding: 'utf8',
    stdio: ['ignore', 'pipe', 'pipe'],
    ...options
  }).trim();
}

function ensureUpstream(buildDir) {
  const upstreamDir = path.join(buildDir, 'upstream');
  if (!fs.existsSync(path.join(upstreamDir, '.git'))) {
    fs.rmSync(upstreamDir, { recursive: true, force: true });
    fs.mkdirSync(upstreamDir, { recursive: true });
    run('git', ['init', '-q'], { cwd: upstreamDir });
    run('git', ['remote', 'add', 'origin', UPSTREAM_REPO], { cwd: upstreamDir });
    run('git', ['fetch', '--depth', '1', 'origin', UPSTREAM_COMMIT], { cwd: upstreamDir });
    run('git', ['checkout', '-q', '--detach', 'FETCH_HEAD'], { cwd: upstreamDir });
  }
  const head = runCapture('git', ['rev-parse', 'HEAD'], { cwd: upstreamDir });
  if (head !== UPSTREAM_COMMIT) {
    throw new Error(`Refusing to build from unexpected upstream commit ${head}; expected ${UPSTREAM_COMMIT}. `
      + `Delete ${upstreamDir} to re-fetch the pinned commit.`);
  }
  return upstreamDir;
}

function ensureNodeModules(upstreamDir, buildDir) {
  const npm = process.platform === 'win32' ? 'npm.cmd' : 'npm';
  const esbuild = path.join(upstreamDir, 'node_modules', '.bin',
    process.platform === 'win32' ? 'esbuild.cmd' : 'esbuild');
  if (!fs.existsSync(esbuild)) {
    console.log('Installing pinned upstream npm dependencies (npm ci)...');
    run(npm, ['ci', '--no-audit', '--no-fund'], {
      cwd: upstreamDir,
      env: {
        ...process.env,
        npm_config_cache: path.join(buildDir, 'npm-cache'),
        npm_config_update_notifier: 'false'
      }
    });
  }
  if (!fs.existsSync(esbuild)) throw new Error('esbuild is missing after npm ci');
  return esbuild;
}

function main() {
  const args = parseArgs(process.argv.slice(2));
  if (args.help) {
    console.log('Usage: node scripts/build-js.mjs [--full --out <file>]');
    return;
  }
  if (args.full && !args.out) {
    throw new Error('--full bundles GPL/LGPL codecs. Pass an explicit --out <file> to avoid overwriting the default core bundle.');
  }
  const outFile = args.out || DEFAULT_OUT;
  const buildDir = path.join(ROOT, '.build');
  fs.mkdirSync(buildDir, { recursive: true });

  const upstreamDir = ensureUpstream(buildDir);
  const esbuild = ensureNodeModules(upstreamDir, buildDir);

  const source = fs.readFileSync(path.join(upstreamDir, 'audio-decode.js'), 'utf8');
  let registrations = source;
  if (!args.full) {
    const kept = [];
    const seen = new Set();
    for (const line of source.split('\n')) {
      const match = line.trim().match(/^reg\('([^']+)'/);
      if (match) {
        const name = match[1];
        seen.add(name);
        if (!CORE_REGISTRATIONS.has(name)) continue;
        kept.push(line);
      } else {
        kept.push(line);
      }
    }
    const missing = [...CORE_REGISTRATIONS].filter(name => !seen.has(name));
    if (missing.length) {
      throw new Error('Pinned upstream no longer matches the core registration list; missing: ' + missing.join(', '));
    }
    registrations = kept.join('\n');
  }
  fs.writeFileSync(path.join(upstreamDir, '.jaudio-upstream.js'), registrations);
  fs.copyFileSync(path.join(ROOT, 'scripts/js/bridge-entry.js'), path.join(upstreamDir, '.jaudio-entry.js'));

  const rawOut = path.join(buildDir, args.full ? 'jaudio-bundle-full.js' : 'jaudio-bundle-core.js');
  const defineImportMeta = '--define:import.meta.url="file:///jaudio/jaudio-bundle.js"';
  run(esbuild, [
    '.jaudio-entry.js',
    '--bundle',
    '--format=iife',
    '--platform=browser',
    '--target=es2020',
    defineImportMeta,
    '--minify-syntax',
    '--minify-whitespace',
    '--log-level=warning',
    '--outfile=' + rawOut
  ], { cwd: upstreamDir });

  const mode = args.full ? 'full (includes GPL/LGPL codecs)' : 'core';
  const header = `/*! jaudio embedded decoder bundle | mode: ${mode} | @audio/decode ${UPSTREAM_VERSION} | upstream audiojs/decode@${UPSTREAM_COMMIT} | generated by scripts/build-js.mjs | bundled third-party licenses: see THIRD_PARTY_NOTICES.md */\n`;
  const output = Buffer.concat([Buffer.from(header, 'utf8'), fs.readFileSync(rawOut)]);
  fs.mkdirSync(path.dirname(outFile), { recursive: true });
  fs.writeFileSync(outFile, output);

  const info = {
    mode: args.full ? 'full' : 'core',
    upstreamRepository: UPSTREAM_REPO,
    upstreamCommit: UPSTREAM_COMMIT,
    upstreamVersion: UPSTREAM_VERSION,
    bytes: output.length,
    sha256: crypto.createHash('sha256').update(output).digest('hex'),
    header
  };
  fs.writeFileSync(path.join(buildDir, 'bundle-info.json'), JSON.stringify(info, null, 2) + '\n');
  console.log(`Wrote ${path.relative(ROOT, outFile) || outFile}: ${output.length} bytes, sha256 ${info.sha256}`);
  if (args.full) {
    console.warn('WARNING: the full bundle contains GPL-2.0-only, GPL-2.0-or-later, LGPL-2.1-or-later, BSD-3-Clause and other code. Review all upstream licenses before distributing it.');
  }
}

try {
  main();
} catch (error) {
  console.error('build-js: ' + (error && error.message ? error.message : String(error)));
  process.exitCode = 1;
}
