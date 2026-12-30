




class VarintResult {
  value: number = 0;
  n: number = 0;

  constructor(value: number, n: number) {
    this.value = value;
    this.n = n;
  }
}


function readVarint(b: Uint8Array, start: number): VarintResult {
  

  let v = 0;
  let s = 0;
  for (let i = start; i < b.length; i++) {
    v += (b[i] & 0x7F) * Math.pow(2, s);
    if (b[i] < 0x80) {
      return new VarintResult(v, i - start + 1);
    }
    s += 7;
    if (s > 56) {
      break;
    }
  }
  return new VarintResult(0, 0);
}













function parseEpgProgram(b: Uint8Array): string {
  let id = '';
  let title = '';
  let startSec = 0;
  let endSec = 0;
  let startHm = '';
  let endHm = '';
  let dur = 0;
  

  let replayFlag = '';
  let off = 0;
  while (off < b.length) {
    const tagRes = readVarint(b, off);
    const tag = tagRes.value;
    if (tagRes.n === 0) {
      break;
    }
    off += tagRes.n;
    const fnum = tag >> 3;
    const wtype = tag & 0x7;
    if (wtype === 0) { 
      const vRes = readVarint(b, off);
      off += vRes.n;
      if (fnum === 3) {
        startSec = vRes.value;
      } else if (fnum === 4) {
        endSec = vRes.value;
      } else if (fnum === 7) {
        dur = vRes.value;
      }
    } else if (wtype === 2) { 
      const lenRes = readVarint(b, off);
      off += lenRes.n;
      const length = lenRes.value;
      const s = bytesToString(b.subarray(off, off + length));
      off += length;
      if (fnum === 1) {
        id = s;
      } else if (fnum === 2) {
        title = s;
      } else if (fnum === 5) {
        startHm = s;
      } else if (fnum === 6) {
        endHm = s;
      } else if (fnum === 10) {
        replayFlag = s;
      }
    } else {
      
      if (wtype === 1) {
        off += 8;
      } else if (wtype === 5) {
        off += 4;
      } else {
        break; 
      }
    }
  }
  if (title === '') {
    return '';
  }
  
  const st = startSec > 0 ? String(startSec) : startHm;
  const et = endSec > 0 ? String(endSec) : endHm;
  const titleEsc = title.replace(/\\/g, '\\\\').replace(/"/g, '\\"');
  
  const rp = replayFlag === '2' ? 0 : 1;
  return `{"id":"${id}","title":"${titleEsc}","start":"${st}","end":"${et}","dur":${dur},"rp":${rp}}`;
}

function pad2(n: number): string {
  return n < 10 ? '0' + String(n) : String(n);
}


export function decodeEpgProtobuf(data: Uint8Array): string {
  const jsonParts: string[] = [];
  let off = 0;
  while (off < data.length) {
    const tagRes = readVarint(data, off);
    if (tagRes.n === 0) {
      break;
    }
    off += tagRes.n;
    const fnum = tagRes.value >> 3;
    const wtype = tagRes.value & 0x7;
    if (wtype === 0) { 
      const vRes = readVarint(data, off);
      off += vRes.n;
      
    } else if (wtype === 2) { 
      const lenRes = readVarint(data, off);
      off += lenRes.n;
      const length = lenRes.value;
      const sub = data.subarray(off, off + length);
      off += length;
      if (fnum === 2) { 
        const prog = parseEpgProgram(sub);
        if (prog !== '') {
          jsonParts.push(prog);
        }
      }
    } else {
      break;
    }
  }
  return '[' + jsonParts.join(',') + ']';
}


function bytesToString(b: Uint8Array): string {
  let s = '';
  let i = 0;
  while (i < b.length) {
    const c = b[i];
    if (c < 0x80) {
      s += String.fromCharCode(c);
      i += 1;
    } else if (c < 0xE0) {
      s += String.fromCharCode(((c & 0x1F) << 6) | (b[i + 1] & 0x3F));
      i += 2;
    } else if (c < 0xF0) {
      s += String.fromCharCode(((c & 0x0F) << 12) | ((b[i + 1] & 0x3F) << 6) | (b[i + 2] & 0x3F));
      i += 3;
    } else {
      s += String.fromCharCode(((c & 0x07) << 18) | ((b[i + 1] & 0x3F) << 12) | ((b[i + 2] & 0x3F) << 6) | (b[i + 3] & 0x3F));
      i += 4;
    }
  }
  return s;
}
