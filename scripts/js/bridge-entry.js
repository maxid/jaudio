// jaudio bridge: bundled by scripts/build-js.mjs with esbuild into a single IIFE.
// The build script selects which upstream @audio/decode registrations are present in
// ./.jaudio-upstream.js (core: permissive-declared codecs; full: the entire umbrella).
import decode from './.jaudio-upstream.js';
import getType from 'audio-type';

// Javet embeds a bare V8 isolate, not a browser or Node.js host. Some Emscripten glue
// (libopenmpt) probes browser globals and otherwise falls into an unsupported d8 shell path.
if (typeof globalThis.window === 'undefined') {
  globalThis.window = globalThis;
}
if (typeof globalThis.performance === 'undefined') {
  globalThis.performance = { now: () => Date.now() };
}
if (typeof globalThis.crypto === 'undefined') {
  globalThis.crypto = {
    getRandomValues(view) {
      const bytes = new Uint8Array(view.buffer, view.byteOffset, view.byteLength);
      for (let i = 0; i < bytes.length; i++) bytes[i] = (Math.random() * 256) | 0;
      return view;
    }
  };
}

function errorPayload(error) {
  if (error && typeof error === 'object') {
    return {
      name: error.name || 'Error',
      message: error.message || String(error),
      stack: typeof error.stack === 'string' ? error.stack : ''
    };
  }
  return { name: 'Error', message: String(error), stack: '' };
}

function collect(result, format) {
  const source = result && Array.isArray(result.channelData) ? result.channelData : [];
  return {
    // Always materialize a standalone view. Upstream trims some decoders' output with
    // subarray(), leaving frames past the view length in the backing ArrayBuffer; copying
    // guarantees that both Java's TypedArray reader and any other embedder see exactly
    // samplesDecoded frames with no stale tail.
    channels: source.map(channel => {
      const view = channel instanceof Float32Array ? channel : new Float32Array(channel);
      return new Float32Array(view);
    }),
    sampleRate: result && result.sampleRate ? result.sampleRate : 0,
    format: format || ''
  };
}

async function decodeRaw(bytes, format) {
  if (format) {
    if (typeof decode[format] !== 'function') throw new Error('No decoder for ' + format);
    // Whole-buffer decoding by format is upstream's decode.<format>(bytes). It emits a
    // deprecation warning on that path, which is not meaningful for embedded callers.
    const warn = console.warn;
    console.warn = () => {};
    try {
      return collect(await decode[format](bytes), format);
    } finally {
      console.warn = warn;
    }
  }
  const view = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  const detected = getType(view) || '';
  return collect(await decode(view), detected);
}

const formats = Object.keys(decode)
  .filter(name => typeof decode[name] === 'function')
  .sort();

// Every method resolves to { ok: true, value } or { ok: false, error }. Failures never
// reject, so callers get deterministic error objects without unhandled-rejection noise.
globalThis.__jaudioBridge = {
  version: '4.4.0',
  formats,
  async decode(bytes, format) {
    try {
      return { ok: true, value: await decodeRaw(bytes, format || '') };
    } catch (error) {
      return { ok: false, error: errorPayload(error) };
    }
  },
  detect(bytes) {
    try {
      const view = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
      return { ok: true, value: getType(view) || '' };
    } catch (error) {
      return { ok: false, error: errorPayload(error) };
    }
  }
};
