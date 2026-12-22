import { TestBed } from '@angular/core/testing';
import { appConfig } from '../../app.config';
import { RelationshipsService } from './relationships.service';

describe('RelationshipsService', () => {
  afterEach(() => vi.restoreAllMocks());

  async function headersOfAddRelationship(cookies: string): Promise<Headers> {
    vi.spyOn(document, 'cookie', 'get').mockReturnValue(cookies);
    // A new answer per call: the app also fetches its runtime configuration, /config.json, at startup
    const fetch = vi.spyOn(globalThis, 'fetch')
      .mockImplementation(() => Promise.resolve(new Response('{}', { status: 201 })));
    TestBed.configureTestingModule({ providers: appConfig.providers });

    await TestBed.inject(RelationshipsService).addRelationship({
      vanVoornaam: 'Jan', vanAchternaam: 'Smit', naarVoornaam: 'Piet', naarAchternaam: 'Smit', soort: 'parent'
    });

    const addRelationship = fetch.mock.calls.find(([url]) => url !== '/config.json');
    return new Headers(addRelationship?.[1]?.headers);
  }

  it('sends the CSRF token with a new relationship, but no API key', async () => {
    const headers = await headersOfAddRelationship('__Host-XSRF-TOKEN=a-csrf-token');

    expect(headers.get('X-XSRF-TOKEN')).toBe('a-csrf-token');
    expect(headers.has('X-API-Key')).toBe(false);
  });

  it('sends no token header when the browser has no token', async () => {
    const headers = await headersOfAddRelationship('');

    expect(headers.has('X-XSRF-TOKEN')).toBe(false);
  });
});
