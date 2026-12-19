#!/usr/bin/env node
/**
 * Rebuilds the JavaScript/WASM bundles embedded in jaudio.
 *
 * Default (core): vendors @audio/decode 4.4.0 and @audio/encode 1.13.0 with the MIT/BSD/
 * Apache-declared codec packages, excluding GPL and LGPL-2.1 encoder packages and the
 * copyleft decoder packages. Note that upstream decode still bundles codec-parser
 * (LGPL-3.0-or-later) inside FLAC, Vorbis and Opus; see THIRD_PARTY_NOTICES.md.
 *
 * --full: uses every upstream codec, including GPL/LGPL/FDK components. It overwrites the
 * default resources unless --out-dir points somewhere else. Use only for local builds.
 *
 * Requirements: git, Node.js 18+, npm and network access on the first run.
 * Version policy: DECODE.version and ENCODE.version must match pom.xml properties and the
 * version literals in the two bridge entries; scripts/check-version.mjs enforces this.
 */
import { execFileSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const BUILD_DIR = path.join(ROOT, '.build');
const RESOURCE_DIR = path.join(ROOT, 'src/main/resources/io/github/maxid/jaudio');

const DECODE = {
  id: 'decode',
  display: 'decoder',
  repository: 'https://github.com/audiojs/decode.git',
  dir: 'upstream',
  commit: '58c36d894fb2f59e0d943d61f1b584d2777db7a2',
  version: '4.4.0',
  source: 'audio-decode.js',
  upstreamCopy: '.jaudio-upstream.js',
  entrySource: 'scripts/js/bridge-entry.js',
  entryTarget: '.jaudio-entry.js',
  resourceName: 'jaudio-bundle.js',
  importMetaUrl: 'file:///jaudio/jaudio-bundle.js',
  rawBase: 'jaudio-bundle',
  // Non-copyleft decode registrations. codec-parser (LGPL-3.0-or-later) is still bundled
  // by upstream inside FLAC/Vorbis/Opus; the notice file discloses that exception.
  core: new Set([
    'mp3', 'flac', 'opus', 'oga',
    'wav', 'qoa', 'aiff', 'caf',
    'amr', 'gsm', 'wv', 'tta',
    'mpc', 'dsf', 'dff',
    'mod', 'xm', 's3m', 'it'
  ])
};

const ENCODE = {
  id: 'encode',
  display: 'encoder',
  repository: 'https://github.com/audiojs/encode.git',
  dir: 'upstream-encode',
  commit: 'ec691796d760d1f5481d0a7499ff42b75c3e7fc0',
  version: '1.13.0',
  source: 'audio-encode.js',
  upstreamCopy: '.jaudio-encode-upstream.js',
  entrySource: 'scripts/js/encode-bridge-entry.js',
  entryTarget: '.jaudio-encode-entry.js',
  resourceName: 'jaudio-encode-bundle.js',
  importMetaUrl: 'file:///jaudio/jaudio-encode-bundle.js',
  rawBase: 'jaudio-encode-bundle',
  // These packages do not depend on LAME (LGPL-2.0-or-later), FFmpeg AAC (LGPL-2.1+),
  // FDK-AAC or encode-mp4/encode-alac. They are MIT/BSD/Apache/TU-Berlin licensed.
  core: new Set(['wav', 'aiff', 'caf', 'qoa', 'flac', 'ogg', 'opus', 'webm', 'wv', 'gsm'])
};

function parseArgs(argv) {
  const parsed = { full: false, target: 'all', outDir: null, help: false };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === '--full') parsed.full = true;
    else if (arg === '--target') {
      const value = argv[++i];
      if (!['all', 'decode', 'encode'].includes(value)) throw new Error('--target must be all, decode or encode');
      parsed.target = value;
    } else if (arg === '--out-dir') {
      if (!argv[i + 1]) throw new Error('--out-dir needs a directory');
      parsed.outDir = path.resolve(argv[++i]);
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

function ensureUpstream(cfg) {
  const upstreamDir = path.join(BUILD_DIR, cfg.dir);
  const marker = path.join(upstreamDir, '.jaudio-upstream-commit');
  let valid = false;
  if (fs.existsSync(path.join(upstreamDir, '.git'))) {
    try {
      valid = runCapture('git', ['rev-parse', 'HEAD'], { cwd: upstreamDir }) === cfg.commit;
    } catch {
      valid = false;
    }
  } else if (fs.existsSync(marker) && fs.readFileSync(marker, 'utf8').trim() === cfg.commit) {
    valid = true;
  }
  if (!valid) {
    fs.rmSync(upstreamDir, { recursive: true, force: true });
    fs.mkdirSync(upstreamDir, { recursive: true });
    console.log(`Fetching @audio/${cfg.id}@${cfg.version} from ${cfg.repository} ...`);
    run('git', ['init', '-q'], { cwd: upstreamDir });
    run('git', ['remote', 'add', 'origin', cfg.repository], { cwd: upstreamDir });
    run('git', ['fetch', '--depth', '1', 'origin', cfg.commit], { cwd: upstreamDir });
    run('git', ['checkout', '-q', '--detach', 'FETCH_HEAD'], { cwd: upstreamDir });
    const head = runCapture('git', ['rev-parse', 'HEAD'], { cwd: upstreamDir });
    if (head !== cfg.commit) {
      throw new Error(`Refusing to build from unexpected upstream commit ${head}; expected ${cfg.commit}.`);
    }
  }
  fs.writeFileSync(marker, cfg.commit + '\n');
  return upstreamDir;
}

function ensureNodeModules(upstreamDir, cfg) {
  const npm = process.platform === 'win32' ? 'npm.cmd' : 'npm';
  const esbuild = path.join(upstreamDir, 'node_modules', '.bin',
    process.platform === 'win32' ? 'esbuild.cmd' : 'esbuild');
  if (!fs.existsSync(esbuild)) {
    console.log(`Installing pinned @audio/${cfg.id} npm dependencies (npm ci)...`);
    run(npm, ['ci', '--no-audit', '--no-fund', '--registry=https://registry.npmjs.org/'], {
      cwd: upstreamDir,
      env: {
        ...process.env,
        npm_config_cache: path.join(BUILD_DIR, 'npm-cache-' + cfg.id),
        npm_config_update_notifier: 'false'
      }
    });
  }
  if (!fs.existsSync(esbuild)) throw new Error('esbuild is missing after npm ci');
  return esbuild;
}

function decodeCoreSource(source) {
  const kept = [];
  const seen = new Set();
  for (const line of source.split('\n')) {
    const match = line.trim().match(/^reg\('([^']+)'/);
    if (match) {
      seen.add(match[1]);
      if (!DECODE.core.has(match[1])) continue;
    }
    kept.push(line);
  }
  const missing = [...DECODE.core].filter(name => !seen.has(name));
  if (missing.length) {
    throw new Error('Pinned decode upstream no longer matches the core registration list; missing: ' + missing.join(', '));
  }
  return kept.join('\n') + '\n';
}

function encodeCoreSource(source) {
  const lines = source.split('\n');
  const kept = [];
  const seen = new Set();
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    const trimmed = line.trim();
    const reg = trimmed.match(/^reg\('([^']+)'/);
    if (reg) {
      seen.add(reg[1]);
      if (!ENCODE.core.has(reg[1])) continue;
      kept.push(line);
      continue;
    }
    // META_WRITERS entries are eager dynamic imports; drop writers for excluded codecs so
    // MP3 metadata helpers are not vendored in the core encoder bundle.
    const meta = trimmed.match(/^([a-z0-9]+): \(\) => import\('@audio\/encode-([a-z0-9]+)\/meta'\)/);
    if (meta && !ENCODE.core.has(meta[1])) continue;
    // Registering m4a/mp4 and routing ALAC through encode-mp4 pulls AAC/MP3 dependencies.
    if (trimmed.startsWith("for (let name of ['m4a', 'mp4'])")) {
      let depth = 0;
      let end = -1;
      for (let j = i; j < lines.length; j++) {
        for (const ch of lines[j]) {
          if (ch === '{') depth++;
          else if (ch === '}') depth--;
        }
        if (j > i && depth === 0) {
          end = j;
          break;
        }
      }
      if (end < 0) throw new Error('Could not locate end of encode m4a/mp4 registration block');
      kept.push('// jaudio core bundle omits m4a/mp4/alac registrations');
      i = end;
      continue;
    }
    kept.push(line);
  }
  const missing = [...ENCODE.core].filter(name => !seen.has(name));
  if (missing.length) {
    throw new Error('Pinned encode upstream no longer matches the core registration list; missing: ' + missing.join(', '));
  }
  return kept.join('\n') + '\n';
}

function buildTarget(cfg, args) {
  const upstreamDir = ensureUpstream(cfg);
  const esbuild = ensureNodeModules(upstreamDir, cfg);
  const source = fs.readFileSync(path.join(upstreamDir, cfg.source), 'utf8');
  const registrations = args.full ? source : (cfg.id === 'decode' ? decodeCoreSource(source) : encodeCoreSource(source));
  fs.writeFileSync(path.join(upstreamDir, cfg.upstreamCopy), registrations);
  fs.copyFileSync(path.join(ROOT, cfg.entrySource), path.join(upstreamDir, cfg.entryTarget));

  const rawOut = path.join(BUILD_DIR, `${cfg.rawBase}-${args.full ? 'full' : 'core'}.js`);
  run(esbuild, [
    cfg.entryTarget,
    '--bundle',
    '--format=iife',
    '--platform=browser',
    '--target=es2020',
    `--define:import.meta.url="${cfg.importMetaUrl}"`,
    '--minify-syntax',
    '--minify-whitespace',
    '--log-level=warning',
    '--outfile=' + rawOut
  ], { cwd: upstreamDir });

  const mode = args.full ? 'full (includes copyleft/FDK codecs)' : 'core';
  const header = `/*! jaudio embedded ${cfg.display} bundle | mode: ${mode} | @audio/${cfg.id} ${cfg.version} | upstream audiojs/${cfg.id}@${cfg.commit} | generated by scripts/build-js.mjs | bundled third-party licenses: see THIRD_PARTY_NOTICES.md */\n`;
  const output = Buffer.concat([Buffer.from(header, 'utf8'), fs.readFileSync(rawOut)]);
  const outDir = args.outDir || RESOURCE_DIR;
  fs.mkdirSync(outDir, { recursive: true });
  const outFile = path.join(outDir, cfg.resourceName);
  fs.writeFileSync(outFile, output);
  const info = {
    mode: args.full ? 'full' : 'core',
    upstreamRepository: cfg.repository,
    upstreamCommit: cfg.commit,
    upstreamVersion: cfg.version,
    outputFile: path.relative(ROOT, outFile) || outFile,
    bytes: output.length,
    sha256: crypto.createHash('sha256').update(output).digest('hex'),
    header
  };
  fs.writeFileSync(path.join(BUILD_DIR, `${cfg.id}-bundle-info.json`), JSON.stringify(info, null, 2) + '\n');
  console.log(`Wrote ${path.relative(ROOT, outFile) || outFile}: ${output.length} bytes, sha256 ${info.sha256}`);
  return info;
}

function main() {
  const args = parseArgs(process.argv.slice(2));
  if (args.help) {
    console.log('Usage: node scripts/build-js.mjs [--full] [--target all|decode|encode] [--out-dir <dir>]');
    console.log('  default        rebuild both core bundles into src/main/resources');
    console.log('  --full         rebuild both full bundles (GPL/LGPL/FDK warnings) into resources or --out-dir');
    return;
  }
  fs.mkdirSync(BUILD_DIR, { recursive: true });
  const targets = args.target === 'all' ? [DECODE, ENCODE] : [args.target === 'decode' ? DECODE : ENCODE];
  const infos = {};
  for (const cfg of targets) {
    infos[cfg.id] = buildTarget(cfg, args);
  }
  fs.writeFileSync(path.join(BUILD_DIR, 'bundle-info.json'), JSON.stringify(infos, null, 2) + '\n');
  if (args.full) {
    console.warn('WARNING: full bundles include copyleft codecs (decode: GPL/LGPL; encode: LAME LGPL-2.0-or-later, FFmpeg AAC LGPL-2.1-or-later, optional FDK-AAC). Review all upstream licenses and notices before distributing.');
  }
}

try {
  main();
} catch (error) {
  console.error('build-js: ' + (error && error.message ? error.message : String(error)));
  process.exitCode = 1;
}
