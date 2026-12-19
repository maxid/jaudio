import fs from 'node:fs';
const concat = (...parts) => { const n=parts.reduce((s,p)=>s+p.length,0), out=new Uint8Array(n); let o=0; for(const p of parts){out.set(p,o);o+=p.length;} return out; };
const u16be=v=>Uint8Array.of((v>>>8)&255,v&255), u32be=v=>Uint8Array.of((v>>>24)&255,(v>>>16)&255,(v>>>8)&255,v&255);
const u32le=v=>Uint8Array.of(v&255,(v>>>8)&255,(v>>>16)&255,(v>>>24)&255);
const u64le=v=>{const hi=Math.floor(v/0x100000000)>>>0;return concat(u32le(v>>>0),u32le(hi));};
const u64be=v=>{const hi=Math.floor(v/0x100000000)>>>0;return concat(u32be(hi),u32be(v>>>0));};
const ascii=s=>Uint8Array.from(s,c=>c.charCodeAt(0));
const dsdRate=2822400, seconds=0.02, n=Math.round(dsdRate*seconds);
function modulate(freq, amp) {
  const bits=new Uint8Array(n); let x=0,y=-1;
  for(let i=0;i<n;i++){const input=amp*Math.sin(2*Math.PI*freq*i/dsdRate); x+=input-y; y=x>=0?1:-1; bits[i]=y>0?1:0;}
  return bits;
}
function packLSB(bits){const out=new Uint8Array(Math.ceil(bits.length/8));for(let i=0;i<bits.length;i++)if(bits[i])out[i>>3]|=1<<(i&7);return out;}
function packMSB(bits){const out=new Uint8Array(Math.ceil(bits.length/8));for(let i=0;i<bits.length;i++)if(bits[i])out[i>>3]|=0x80>>(i&7);return out;}
function buildDsf(channels){
  const nCh=channels.length, blockSize=4096, numBlocks=Math.ceil(Math.ceil(n/8)/blockSize);
  const padded=channels.map(bits=>{const p=new Uint8Array(numBlocks*blockSize);p.set(packLSB(bits));return p;});
  const dataBody=new Uint8Array(numBlocks*blockSize*nCh);
  for(let g=0;g<numBlocks;g++)for(let c=0;c<nCh;c++)dataBody.set(padded[c].subarray(g*blockSize,(g+1)*blockSize),(g*nCh+c)*blockSize);
  const fmtBody=concat(u32le(1),u32le(0),u32le(nCh===1?1:2),u32le(nCh),u32le(dsdRate),u32le(1),u64le(n),u32le(blockSize),u32le(0));
  const fmtChunk=concat(ascii('fmt '),u64le(12+fmtBody.length),fmtBody);
  const dataChunk=concat(ascii('data'),u64le(12+dataBody.length),dataBody);
  const fileSize=28+fmtChunk.length+dataChunk.length;
  return concat(ascii('DSD '),u64le(28),u64le(fileSize),u64le(0),fmtChunk,dataChunk);
}
function iffChunk(id,body){const pad=body.length&1?new Uint8Array(1):new Uint8Array(0);return concat(ascii(id),u64be(body.length),body,pad);}
function buildDff(channels){
  const nCh=channels.length, bytesPer=channels.map(packMSB), nBytes=Math.max(...bytesPer.map(b=>b.length));
  const dataBody=new Uint8Array(nBytes*nCh);
  for(let i=0;i<nBytes;i++)for(let c=0;c<nCh;c++)dataBody[i*nCh+c]=bytesPer[c][i]||0;
  const fver=iffChunk('FVER',u32be(0x01050000));
  const fs=iffChunk('FS  ',u32be(dsdRate));
  const ids=nCh===1?['SLFT']:['SLFT','SRGT'];
  const chnl=iffChunk('CHNL',concat(u16be(nCh),...ids.map(ascii)));
  const name='not compressed';
  const cmpr=iffChunk('CMPR',concat(ascii('DSD '),Uint8Array.of(name.length),ascii(name)));
  const prop=iffChunk('PROP',concat(ascii('SND '),fs,chnl,cmpr));
  const frm=concat(ascii('DSD '),fver,prop,iffChunk('DSD ',dataBody));
  return concat(ascii('FRM8'),u64be(frm.length),frm);
}
const out=process.argv[2];
fs.writeFileSync(out+'/tone.dsf',buildDsf([modulate(1000,0.5),modulate(1500,0.4)]));
fs.writeFileSync(out+'/tone.dff',buildDff([modulate(1000,0.5),modulate(1500,0.4)]));
console.log('dsf',fs.statSync(out+'/tone.dsf').size,'dff',fs.statSync(out+'/tone.dff').size);
