import { Injectable } from '@angular/core';

/** The configuration the deployment gives the MFE when it starts, rather than when it is built. */
interface RuntimeConfigFile {
  /** Identifies this MFE to the API gateway (gateway.api-keys). */
  apiKey?: string;
}

/**
 * The MFE's configuration from /config.json, which the deployment provides.
 *
 * <p>The API key comes from there, not from the bundle: when the gateway rejects a key that was
 * abused or compromised, the deployment replaces /config.json with a new key, without a rebuild.
 * The key is public, because the browser gets it, but it is treated as confidential.
 */
@Injectable({ providedIn: 'root' })
export class RuntimeConfig {
  /** The MFE's API key, or empty until it is loaded or when it can't be. */
  apiKey = '';

  /** Loads /config.json past every cache, so that a replaced key is used at the next start. */
  async load(): Promise<void> {
    try {
      const response = await fetch('/config.json', { cache: 'no-store' });
      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
      }
      const config = (await response.json()) as RuntimeConfigFile;
      this.apiKey = config.apiKey ?? '';
    } catch (error) {
      // The MFE still starts; without a key the API gateway answers 403
      console.error('The MFE could not load /config.json, so it sends no API key', error);
    }
  }
}
