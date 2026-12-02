import type { PharmacyChain } from '../types';

export class UpstreamError extends Error {
  readonly chain: PharmacyChain | 'cbs' | 'nominatim';
  readonly statusCode?: number;

  constructor(
    chain: PharmacyChain | 'cbs' | 'nominatim',
    message: string,
    statusCode?: number,
  ) {
    super(message);
    this.name = 'UpstreamError';
    this.chain = chain;
    this.statusCode = statusCode;
  }
}
