import { TestBed } from '@angular/core/testing';
import { RuntimeConfig } from './runtime-config';

describe('RuntimeConfig', () => {
  afterEach(() => vi.unstubAllGlobals());

  function respond(response: Promise<Response>) {
    const fetch = vi.fn().mockReturnValue(response);
    vi.stubGlobal('fetch', fetch);
    return fetch;
  }

  it('has no API key before it is loaded', () => {
    expect(TestBed.inject(RuntimeConfig).apiKey).toBe('');
  });

  it('loads the API key from /config.json, which the deployment provides, past every cache', async () => {
    const fetch = respond(Promise.resolve(new Response(JSON.stringify({ apiKey: '<a-replaced-key>' }))));
    const config = TestBed.inject(RuntimeConfig);

    await config.load();

    expect(fetch).toHaveBeenCalledWith('/config.json', { cache: 'no-store' });
    expect(config.apiKey).toBe('<a-replaced-key>');
  });

  it('keeps no API key, and says why, when /config.json is missing', async () => {
    respond(Promise.resolve(new Response('not found', { status: 404 })));
    const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const config = TestBed.inject(RuntimeConfig);

    await config.load();

    expect(config.apiKey).toBe('');
    expect(error).toHaveBeenCalledWith(expect.stringContaining('/config.json'), expect.anything());
  });

  it('keeps no API key, and says why, when /config.json can\'t be fetched', async () => {
    respond(Promise.reject(new TypeError('Failed to fetch')));
    const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const config = TestBed.inject(RuntimeConfig);

    await config.load();

    expect(config.apiKey).toBe('');
    expect(error).toHaveBeenCalledWith(expect.stringContaining('/config.json'), expect.anything());
  });
});
