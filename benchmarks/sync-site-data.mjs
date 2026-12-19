#!/usr/bin/env node
/** Copies the measured JSON results into the VitePress data directory. */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const files = [
  'environment.json',
  'stress-results.json',
  'concurrency-results.json',
  'encode-stress-results.json',
  'encode-concurrency-results.json'
];
const target = path.join(root, 'site/.vitepress/data');
fs.mkdirSync(target, { recursive: true });
for (const file of files) {
  fs.copyFileSync(path.join(root, 'benchmarks/results', file), path.join(target, file));
  console.log('synced', file);
}
