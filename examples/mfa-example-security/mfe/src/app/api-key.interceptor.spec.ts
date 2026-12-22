import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { apiKeyInterceptor } from './api-key.interceptor';
import { RuntimeConfig } from './runtime-config';

describe('apiKeyInterceptor', () => {
  function sendThroughInterceptor(apiKey: string) {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiKeyInterceptor])), provideHttpClientTesting()]
    });
    TestBed.inject(RuntimeConfig).apiKey = apiKey;
    TestBed.inject(HttpClient).get('/v1/dutch/familyties/lastnames/Smit').subscribe();
    const sent = TestBed.inject(HttpTestingController).expectOne('/v1/dutch/familyties/lastnames/Smit');
    return sent.request;
  }

  it('sends the MFE API key that the runtime configuration holds', () => {
    const request = sendThroughInterceptor('a-replaced-key');

    expect(request.headers.get('X-API-Key')).toBe('a-replaced-key');
  });

  it('sends no API key when the runtime configuration holds none', () => {
    const request = sendThroughInterceptor('');

    expect(request.headers.has('X-API-Key')).toBe(false);
  });

  it('sets none of the headers only the API gateway may set', () => {
    const request = sendThroughInterceptor('a-replaced-key');

    expect(request.headers.has('X-API-Key-Validated')).toBe(false);
    expect(request.headers.has('X-API-Key-Scope')).toBe(false);
  });
});
