import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { apiKeyInterceptor } from './api-key.interceptor';
import { environment } from '../environments/environment';

describe('apiKeyInterceptor', () => {
  function sendThroughInterceptor() {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiKeyInterceptor])), provideHttpClientTesting()]
    });
    TestBed.inject(HttpClient).get('/v1/dutch/familyties/lastnames/Smit').subscribe();
    const sent = TestBed.inject(HttpTestingController).expectOne('/v1/dutch/familyties/lastnames/Smit');
    return sent.request;
  }

  it('sends the MFE API key from the environment configuration', () => {
    const request = sendThroughInterceptor();

    expect(environment.apiKey).toBeTruthy();
    expect(request.headers.get('X-API-Key')).toBe(environment.apiKey);
  });

  it('sets none of the headers only the API gateway may set', () => {
    const request = sendThroughInterceptor();

    expect(request.headers.has('X-API-Key-Validated')).toBe(false);
    expect(request.headers.has('X-API-Key-Scope')).toBe(false);
  });
});
