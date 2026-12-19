#!/usr/bin/env node
/**
 * Keeps jaudio's release version and its two upstream pins consistent.
 * Checks:
 *  - pom.xml project version == site/package.json version (jaudio release)
 *  - pom.xml decode.version / encode.version == scripts/build-js.mjs pins
 *  - bridge version literals in scripts/js/{bridge,encode-bridge}-entry.js
 *  - upstream commits in scripts/build-js.mjs match the documented pins
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const read = relative => fs.readFileSync(path.join(root, relative), 'utf8');
const fail = message => {
  console.error(message);
  process.exit(1);
};

const pom = read('pom.xml');
const artifact = pom.match(/<artifactId>jaudio<\/artifactId>[\s\S]*?<version>([^<]+)<\/version>/);
const property = name => {
  const match = pom.match(new RegExp(`<${name}>([^<]+)</${name}>`));
  return match ? match[1].trim() : null;
};
const builder = read('scripts/build-js.mjs');
const block = name => {
  const match = builder.match(new RegExp(`const ${name} = \\{([\\s\\S]*?)\\n\\};`));
  if (!match) return null;
  const version = match[1].match(/version:\s*'([^']+)'/);
  const commit = match[1].match(/commit:\s*'([^']+)'/);
  return { version: version && version[1], commit: commit && commit[1] };
};
const sitePackage = JSON.parse(read('site/package.json'));
const decodeBridge = read('scripts/js/bridge-entry.js');
const encodeBridge = read('scripts/js/encode-bridge-entry.js');

const actual = {
  'pom.xml project version': artifact && artifact[1].trim(),
  'site/package.json version': sitePackage.version,
  'pom.xml decode.version': property('decode.version'),
  'pom.xml encode.version': property('encode.version'),
  'scripts/build-js.mjs DECODE.version': block('DECODE')?.version,
  'scripts/build-js.mjs ENCODE.version': block('ENCODE')?.version,
  'scripts/js/bridge-entry.js version': decodeBridge.match(/version:\s*'([^']+)'/)?.[1],
  'scripts/js/encode-bridge-entry.js version': encodeBridge.match(/version:\s*'([^']+)'/)?.[1]
};

for (const [label, value] of Object.entries(actual)) {
  if (!value) fail(`Unable to find ${label}`);
  console.log(`${label}: ${value}`);
}

const errors = [];
if (actual['pom.xml project version'] !== actual['site/package.json version']) {
  errors.push('jaudio release version differs between pom.xml and site/package.json');
}
for (const upstream of ['decode', 'encode']) {
  const key = `pom.xml ${upstream}.version`;
  const pin = actual[`scripts/build-js.mjs ${upper(upstream)}.version`];
  const bridgeKey = `scripts/js/${upstream === 'decode' ? 'bridge' : 'encode-bridge'}-entry.js version`;
  if (actual[key] !== pin || pin !== actual[bridgeKey]) {
    errors.push(`@audio/${upstream} pins differ: ${actual[key]} / ${pin} / ${actual[bridgeKey]}`);
  }
}
const decodePin = block('DECODE');
const encodePin = block('ENCODE');
const expectedCommits = {
  DECODE: '58c36d894fb2f59e0d943d61f1b584d2777db7a2',
  ENCODE: 'ec691796d760d1f5481d0a7499ff42b75c3e7fc0'
};
if (decodePin?.commit !== expectedCommits.DECODE) errors.push('unexpected decode commit pin: ' + decodePin?.commit);
if (encodePin?.commit !== expectedCommits.ENCODE) errors.push('unexpected encode commit pin: ' + encodePin?.commit);
if (errors.length) fail('Version mismatch:\n - ' + errors.join('\n - '));
console.log(`OK: jaudio ${actual['pom.xml project version']} bundles @audio/decode ${actual['pom.xml decode.version']} + @audio/encode ${actual['pom.xml encode.version']}.`);

function upper(text) {
  return text.toUpperCase();
}
