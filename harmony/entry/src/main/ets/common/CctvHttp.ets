







import { http } from '@kit.NetworkKit';








let sharedHttp: http.HttpRequest | null = null;

function httpOf(): http.HttpRequest {
  if (sharedHttp === null) {
    sharedHttp = http.createHttp();
  }
  return sharedHttp;
}

export async function fetchRemote(url: string, accept: string, timeoutMs: number = 15000): Promise<Uint8Array> {
  return fetchRemoteWith(url, accept, {}, timeoutMs);
}








export async function fetchRemoteWith(url: string, accept: string,
  headers: Record<string, string>, timeoutMs: number = 15000): Promise<Uint8Array> {
  const client: http.HttpRequest = httpOf();   
  {
    const h: Record<string, string> = { 'Accept': accept };
    for (const k of Object.keys(headers)) {
      h[k] = headers[k];
    }
    const resp = await client.request(url, {
      method: http.RequestMethod.GET,
      header: h,
      connectTimeout: timeoutMs,
      readTimeout: timeoutMs,
      expectDataType: http.HttpDataType.ARRAY_BUFFER,
    });
    if (resp.responseCode < 200 || resp.responseCode >= 300) {
      throw new Error('HTTP ' + resp.responseCode);
    }
    const r = resp.result;
    if (r instanceof ArrayBuffer) {
      return new Uint8Array(r as ArrayBuffer);
    }
    
    const s = String(r);
    const u8 = new Uint8Array(s.length);
    for (let i = 0; i < s.length; i++) {
      u8[i] = s.charCodeAt(i) & 0xff;
    }
    return u8;
  }
}
