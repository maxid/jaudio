#!/usr/bin/env node
/**
 * Keeps jaudio's Maven version aligned with the wrapped @audio/decode version.
 * Checks the project version in pom.xml, UPSTREAM_VERSION in scripts/build-js.mjs and
 * the bridge version literal exposed by scripts/js/bridge-entry.js.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const read = relative => fs.readFileSync(path.join(root, relative), 'utf8');

const pom = read('pom.xml');
const pomMatch = pom.match(/<artifactId>jaudio<\/artifactId>[\s\S]*?<version>([^<]+)<\/version>/);
const builder = read('scripts/build-js.mjs');
const upstreamMatch = builder.match(/const UPSTREAM_VERSION = '([^']+)'/);
const bridge = read('scripts/js/bridge-entry.js');
const bridgeMatch = bridge.match(/version:\s*'([^']+)'/);

const version = (source, match) => {
  if (!match || !match[1]) {
    console.error('Unable to find ' + source + '; update scripts/check-version.mjs if the format changed.');
    process.exit(1);
  }
  return match[1].trim();
};

const versions = {
  'pom.xml project version': version('the project version in pom.xml', pomMatch),
  'scripts/build-js.mjs UPSTREAM_VERSION': version('UPSTREAM_VERSION in scripts/build-js.mjs', upstreamMatch),
  'scripts/js/bridge-entry.js bridge version': version('the version in scripts/js/bridge-entry.js', bridgeMatch)
};

const distinct = new Set(Object.values(versions));
for (const [source, value] of Object.entries(versions)) {
  console.log(`${source}: ${value}`);
}
if (distinct.size !== 1) {
  console.error('Version mismatch: jaudio must stay aligned with @audio/decode. Update all three locations together.');
  process.exit(1);
}
console.log(`OK: jaudio ${[...distinct][0]} tracks @audio/decode ${[...distinct][0]}.`);
