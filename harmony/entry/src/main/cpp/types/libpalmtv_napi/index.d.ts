























export const yspSelfGenCKey: (tsSec: number, cnlid: string, guid: string) => string;


export const yspSelfVersion: () => string;




















export const yspSm4Decrypt: (data: ArrayBuffer | Uint8Array, pid: string) => ArrayBuffer | undefined;


export const yspSm4LastSlices: () => number;


export const yspSm4LastReason: () => string;


export const yspSm4Version: () => string;
















export const jstvSignQuery: (streamId: string, unixSec: number) => string;


export const jstvTxTime: (unixSec: number) => string;


export const jstvMd5Hex: (s: string) => string;


export const jstvSignVersion: () => string;


export const jstvSignLastError: () => string;
