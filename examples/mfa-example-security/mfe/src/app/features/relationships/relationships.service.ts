import { HttpXsrfTokenExtractor } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';

export interface PersonResponse {
  voornaam: string;
  achternaam: string;
}

export interface RelationshipRequest {
  vanVoornaam: string;
  vanAchternaam: string;
  naarVoornaam: string;
  naarAchternaam: string;
  soort: string;
}

export interface RelationshipResponse {
  id: string;
  vanPersoonId: string;
  naarPersoonId: string;
  soort: string;
}

/**
 * Intentionally uses the native Fetch API instead of Angular's HttpClient so that
 * requests bypass the apiKeyInterceptor.  This demonstrates what happens when a
 * caller has no API key: the API gateway answers 403 Forbidden and the request
 * never reaches the MFA.
 *
 * HttpClient would also send the MFA's CSRF token with a write, so this service does that itself.
 */
@Injectable({ providedIn: 'root' })
export class RelationshipsService {

  private readonly csrfToken = inject(HttpXsrfTokenExtractor);

  addRelationship(rel: RelationshipRequest): Promise<RelationshipResponse> {
    // Read for every write, because the MFA renews the token at login
    const token = this.csrfToken.getToken();
    return fetch('/v1/dutch/familyties/relationships', {
      method: 'POST',
      headers: {
        'Accept': 'application/json',
        'Content-Type': 'application/json',
        ...(token ? { 'X-XSRF-TOKEN': token } : {})
      },
      body: JSON.stringify(rel)
    }).then(response => {
      if (!response.ok) {
        return response.json().then(err => Promise.reject(err));
      }
      return response.json() as Promise<RelationshipResponse>;
    });
  }

  findRelations(type: string, lastName: string): Promise<PersonResponse[]> {
    return fetch(
      `/v1/dutch/familyties/relationships/${encodeURIComponent(type)}/lastnames/${encodeURIComponent(lastName)}`,
      { headers: { 'Accept': 'application/json' } }
    ).then(response => {
      if (!response.ok) {
        return response.json().then(err => Promise.reject(err));
      }
      return response.json() as Promise<PersonResponse[]>;
    });
  }
}

