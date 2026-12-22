import { ApplicationInitStatus } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { appConfig } from './app.config';

describe('appConfig', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('loads the runtime configuration at startup, and sends its API key next to the CSRF token of a write', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ apiKey: '<a-replaced-key>' }))));
    // A stub, because the test's page isn't served over HTTPS, so it can't set a __Host- cookie
    vi.spyOn(document, 'cookie', 'get').mockReturnValue('other=1; __Host-XSRF-TOKEN=a-csrf-token');
    TestBed.configureTestingModule({ providers: [...appConfig.providers, provideHttpClientTesting()] });
    await TestBed.inject(ApplicationInitStatus).donePromise;

    TestBed.inject(HttpClient).post('/auth/logout', null).subscribe();

    const sent = TestBed.inject(HttpTestingController).expectOne('/auth/logout');
    expect(sent.request.headers.get('X-XSRF-TOKEN')).toBe('a-csrf-token');
    expect(sent.request.headers.get('X-API-Key')).toBe('<a-replaced-key>');
  });
});
