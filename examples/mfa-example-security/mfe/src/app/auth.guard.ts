import { HttpClient } from '@angular/common/http';
import { inject } from '@angular/core';
import { CanActivateFn } from '@angular/router';
import { of } from 'rxjs';
import { catchError, map } from 'rxjs/operators';

/**
 * Route guard that checks for a valid MFA session before allowing navigation.
 *
 * <p>The session cookie is HttpOnly, so JavaScript can't see it: the guard asks the
 * MFA with {@code GET /auth/session}, which answers 200 with a valid session and 401
 * without one.  On 401 the {@link apiKeyInterceptor} sends the browser to the login
 * endpoint of the MFA ({@code /auth/login}), as it does for every request.
 *
 * <p>The guard is a convenience for the user, not a protection: the MFA checks the
 * session on every request for data.
 *
 * <p>Apply this guard to any route that requires authentication:
 * <pre>
 * { path: 'persons', canActivate: [authGuard], loadChildren: … }
 * </pre>
 */
export const authGuard: CanActivateFn = () =>
  inject(HttpClient).get('/auth/session').pipe(
    map(() => true),
    catchError(() => of(false))
  );
