import { inject } from '@angular/core';
import { HttpInterceptorFn, HttpRequest, HttpHandlerFn, HttpEvent } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { RuntimeConfig } from './runtime-config';

/**
 * HTTP interceptor that sends the MFE's API key with every outbound request
 * and redirects to the login page on 401 Unauthorized responses.
 *
 * <p>The API gateway checks the key and tells the MFA the result in the headers
 * X-API-Key-Validated and X-API-Key-Scope. Only the gateway may set those.
 *
 * <p>The key comes from the runtime configuration, /config.json, so that a rejected key can be
 * replaced without a rebuild. It is public, because the browser gets it, but treated as
 * confidential: it identifies this application, not the user, and is no substitute for the session.
 * Without a key the request goes out without one, and the gateway answers 403.
 */
export const apiKeyInterceptor: HttpInterceptorFn = (
  req: HttpRequest<unknown>,
  next: HttpHandlerFn
): Observable<HttpEvent<unknown>> => {
  const apiKey = inject(RuntimeConfig).apiKey;
  const modifiedReq = apiKey ? req.clone({ setHeaders: { 'X-API-Key': apiKey } }) : req;

  return next(modifiedReq).pipe(
    catchError(error => {
      if (error.status === 401) {
        window.location.href = '/auth/login';
      }
      return throwError(() => error);
    })
  );
};
