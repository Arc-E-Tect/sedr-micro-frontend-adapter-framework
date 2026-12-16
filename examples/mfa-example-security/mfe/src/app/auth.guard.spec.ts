import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot } from '@angular/router';
import { Observable, firstValueFrom } from 'rxjs';
import { authGuard } from './auth.guard';

describe('authGuard', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    http = TestBed.inject(HttpTestingController);
  });

  function activate(): Promise<unknown> {
    const result = TestBed.runInInjectionContext(() =>
      authGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)
    );
    return firstValueFrom(result as Observable<unknown>);
  }

  it('activates the route when the MFA has a session, without reading a cookie', async () => {
    const activated = activate();

    http.expectOne({ method: 'GET', url: '/auth/session' }).flush(null);

    expect(await activated).toBe(true);
  });

  it('does not activate the route when the MFA has no session', async () => {
    const activated = activate();

    http.expectOne('/auth/session').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(await activated).toBe(false);
  });
});
