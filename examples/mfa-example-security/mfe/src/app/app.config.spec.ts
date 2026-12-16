import { TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { appConfig } from './app.config';
import { environment } from '../environments/environment';

describe('appConfig', () => {
  afterEach(() => vi.restoreAllMocks());

  it('repeats the CSRF token from the MFA\'s cookie in the header of a write, next to the API key', () => {
    // A stub, because the test's page isn't served over HTTPS, so it can't set a __Host- cookie
    vi.spyOn(document, 'cookie', 'get').mockReturnValue('other=1; __Host-XSRF-TOKEN=a-csrf-token');
    TestBed.configureTestingModule({ providers: [...appConfig.providers, provideHttpClientTesting()] });

    TestBed.inject(HttpClient).post('/auth/logout', null).subscribe();

    const sent = TestBed.inject(HttpTestingController).expectOne('/auth/logout');
    expect(sent.request.headers.get('X-XSRF-TOKEN')).toBe('a-csrf-token');
    expect(sent.request.headers.get('X-API-Key')).toBe(environment.apiKey);
  });
});
