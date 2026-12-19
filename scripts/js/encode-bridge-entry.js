// jaudio encoder bridge: bundled by scripts/build-js.mjs into a single IIFE.
// The build script selects upstream registrations into ./.jaudio-encode-upstream.js
// (core: permissive-declared encoders; full: every @audio/encode 1.13.0 format).
import encode from './.jaudio-encode-upstream.js';

// ---------------------------------------------------------------------------------------
// Bare V8 host shims. These complement the shims in bridge-entry.js; when both bundles
// run in one Javet isolate the guards make repeated installation harmless.
// ---------------------------------------------------------------------------------------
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
if (typeof globalThis.TextEncoder === 'undefined') {
  globalThis.TextEncoder = class TextEncoder {
    encode(input = '') {
      const str = String(input);
      const out = [];
      for (let i = 0; i < str.length; i++) {
        let c = str.charCodeAt(i);
        if (c >= 0xd800 && c <= 0xdbff && i + 1 < str.length) {
          const low = str.charCodeAt(i + 1);
          if (low >= 0xdc00 && low <= 0xdfff) {
            c = 0x10000 + ((c - 0xd800) << 10) + (low - 0xdc00);
            i++;
          }
        }
        if (c < 0x80) out.push(c);
        else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 63));
        else if (c < 0x10000) out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
        else out.push(0xf0 | (c >> 18), 0x80 | ((c >> 12) & 63), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
      }
      return new Uint8Array(out);
    }

    encodeInto(source, destination) {
      const bytes = this.encode(source);
      const written = Math.min(bytes.length, destination.length);
      destination.set(bytes.subarray(0, written));
      return { read: source.length, written };
    }
  };
}
if (typeof globalThis.TextDecoder === 'undefined') {
  globalThis.TextDecoder = class TextDecoder {
    constructor(label = 'utf-8') {
      this.encoding = String(label).toLowerCase();
    }

    decode(input = new Uint8Array()) {
      const bytes = input instanceof Uint8Array
        ? input
        : new Uint8Array(input.buffer || input, input.byteOffset || 0, input.byteLength || 0);
      let out = '';
      for (let i = 0; i < bytes.length;) {
        const b = bytes[i++];
        let c = b;
        if (b > 127) {
          let n = b > 239 ? 3 : b > 223 ? 2 : b > 191 ? 1 : 0;
          c = b & (63 >> n);
          for (; n--;) c = c << 6 | bytes[i++] & 63;
        }
        if (c > 65535) {
          c -= 65536;
          out += String.fromCharCode(55296 | c >> 10, 56320 | c & 1023);
        } else {
          out += String.fromCharCode(c);
        }
      }
      return out;
    }
  };
}
if (typeof globalThis.atob === 'undefined') {
  globalThis.atob = input => {
    const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
    const s = String(input).replace(/[\t\n\f\r ]/g, '');
    let out = '';
    for (let i = 0; i < s.length; i += 4) {
      const a = chars.indexOf(s[i]);
      const b = chars.indexOf(s[i + 1]);
      const c = chars.indexOf(s[i + 2]);
      const d = chars.indexOf(s[i + 3]);
      out += String.fromCharCode((a << 2) | (b >> 4));
      if (c >= 0) out += String.fromCharCode(((b & 15) << 4) | (c >> 2));
      if (d >= 0) out += String.fromCharCode(((c & 3) << 6) | d);
    }
    return out;
  };
}
if (typeof globalThis.btoa === 'undefined') {
  globalThis.btoa = input => {
    const s = String(input);
    const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
    let out = '';
    for (let i = 0; i < s.length; i += 3) {
      const a = s.charCodeAt(i) & 255;
      const b = i + 1 < s.length ? s.charCodeAt(i + 1) & 255 : NaN;
      const c = i + 2 < s.length ? s.charCodeAt(i + 2) & 255 : NaN;
      out += chars[a >> 2]
        + chars[((a & 3) << 4) | (isNaN(b) ? 0 : b >> 4)]
        + (isNaN(b) ? '=' : chars[((b & 15) << 2) | (isNaN(c) ? 0 : c >> 6)])
        + (isNaN(c) ? '=' : chars[c & 63]);
    }
    return out;
  };
}

// Emscripten glue in the FLAC encoder probes document.currentScript after detecting the
// browser-like `window` shim. It never touches the DOM for an in-memory, inline WASM build.
if (typeof globalThis.document === 'undefined') {
  globalThis.document = { currentScript: null, title: '' };
}

// wasm-media-encoders' Vorbis wrapper decodes its inline data: URI via Buffer.from when
// fetch/instantiateStreaming are absent. Provide the small Buffer surface the libraries use.
if (typeof globalThis.Buffer === 'undefined') {
  class ByteBuffer extends Uint8Array {
    static from(value, encoding) {
      if (typeof value === 'string') {
        const enc = (encoding || 'utf8').toLowerCase();
        if (enc === 'base64') {
          const binary = atob(value);
          const out = new ByteBuffer(binary.length);
          for (let i = 0; i < binary.length; i++) out[i] = binary.charCodeAt(i) & 255;
          return out;
        }
        if (enc === 'hex') {
          const out = new ByteBuffer(value.length >> 1);
          for (let i = 0; i < out.length; i++) out[i] = parseInt(value.substr(i * 2, 2), 16);
          return out;
        }
        return new ByteBuffer(new TextEncoder().encode(value));
      }
      if (value instanceof ArrayBuffer) return new ByteBuffer(value);
      if (ArrayBuffer.isView(value)) {
        return new ByteBuffer(value.buffer.slice(value.byteOffset, value.byteOffset + value.byteLength));
      }
      return new ByteBuffer(value || 0);
    }

    static alloc(size, fill) {
      const out = new ByteBuffer(size);
      if (fill !== undefined) out.fill(typeof fill === 'string' ? fill.charCodeAt(0) : fill);
      return out;
    }

    static isBuffer(value) {
      return value instanceof ByteBuffer;
    }

    static concat(list, totalLength) {
      let total = totalLength;
      if (total === undefined) total = list.reduce((sum, item) => sum + item.length, 0);
      const out = new ByteBuffer(total);
      let offset = 0;
      for (const item of list) {
        out.set(item.subarray(0, Math.max(0, total - offset)), offset);
        offset += item.length;
        if (offset >= total) break;
      }
      return out;
    }

    toString(encoding) {
      if ((encoding || 'utf8').toLowerCase() === 'base64') {
        let s = '';
        for (let i = 0; i < this.length; i++) s += String.fromCharCode(this[i]);
        return btoa(s);
      }
      let s = '';
      for (let i = 0; i < this.length; i++) s += String.fromCharCode(this[i]);
      return s;
    }
  }
  globalThis.Buffer = ByteBuffer;
}

// ---------------------------------------------------------------------------------------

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

// Derive the real registration set rather than exposing upstream's static formats array,
// which names every codec even when a build only registered a subset.
const formats = Object.keys(encode)
  .filter(name => typeof encode[name] === 'function')
  .sort();

globalThis.__jaudioEncodeBridge = {
  version: '1.13.0',
  formats,
  async encode(format, channels, optionsJson) {
    try {
      if (typeof encode[format] !== 'function') throw new Error('Unknown encode format: ' + format);
      const options = JSON.parse(optionsJson || '{}');
      const output = await encode[format](channels, options);
      // Copy into an exact-length, offset-zero view. Besides detaching from wasm memory,
      // this avoids the Javet backing-store issue documented for decode's Float32Array.
      return {
        ok: true,
        value: new Uint8Array(output),
        format,
        mimeType: encode.mime[format] || 'application/octet-stream'
      };
    } catch (error) {
      return { ok: false, error: errorPayload(error) };
    }
  }
};
